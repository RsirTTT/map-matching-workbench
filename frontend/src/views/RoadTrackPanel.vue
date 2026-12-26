<template>
  <header class="app-title">
    <svg aria-hidden="true" width="23" height="23" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linejoin="round">
      <path d="M2 5 9 2l6 3 7-3v17l-7 3-6-3-7 3zM9 2v17m6-14v17" />
    </svg>
    <h1>MapLab</h1>
    <nav aria-label="工作模式">
      <button type="button" :aria-pressed="!planning" @click="planning = false">地图匹配</button>
      <button type="button" :aria-pressed="planning" :disabled="annotating || fileBusy || historyBusy || !!progress"
        :title="annotating ? '请先退出人工标注' : undefined" @click="enterPlanning">路线规划</button>
    </nav>
  </header>
  <div v-if="fileBusy || historyError || fileError || badRowCount || roadError" class="notices" role="status">
    <span v-if="fileBusy">读取中 · {{ fileName }} · {{ pointCount }} 点</span>
    <span v-if="historyError">{{ historyError }}</span>
    <span v-if="fileError">{{ fileError }}</span>
    <span v-if="badRowCount">跳过 {{ badRowCount }} 行，涉及行号 {{ badRows.join('、') }}{{ badRowCount > badRows.length ? '等' : '' }}。</span>
    <span v-if="roadError">{{ roadError }} <button class="link-button" type="button" @click="loadRoads">重试</button></span>
  </div>
  <main class="track-grid">
    <CivicMap ref="map" :route="planning ? planner.route : null" @route-point="planner.pick" @rules-imported="planner.invalidate" :evaluation-errors="report?.errors" @inspect-error="pauseAndSeek" :annotating="annotating" :marked-roads="markedRoads" :marked-range="markedRange"
      @mark-road="panel?.toggleRoad($event)" :roads="roadCollection" @extent="viewportChanged($event, playing && followTrack)" @roads-imported="roadsImported" @track-select="startPlayback" />
    <aside class="card side" :aria-label="planning ? '路线规划' : '匹配调优与候选结果'">
      <div id="road-download-slot"></div>
      <RoutePanel v-if="planning" :planner="planner" @download="map.openDownload()" />
      <AnnotationPanel v-else-if="annotating" ref="panel" :track-id="selectedTrack" :point-no="currentPoint + 1"
        :total="pointCount" :samples="trackSamples" @range="showMarkedRange" @selection="markedRoads = $event" @lock="locked = $event"
        @move="inspectPoint" @exit="exitAnnotation" />
      <template v-else>
        <form class="matching-settings" aria-labelledby="matching-settings-heading" @submit.prevent="applyMatchingSettings">
          <div class="playback-heading">
            <h2 id="matching-settings-heading"><svg aria-hidden="true" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M3 7h4m4 0h10M3 17h10m4 0h4M7 4h4v6H7zM13 14h4v6h-4z" /></svg>匹配调优</h2>
            <span>已应用 {{ matchingSettings.radiusMeters }} 米 · 最多 {{ matchingSettings.windowSize }} 点<br />
              σ {{ matchingSettings.sigmaMeters }} 米 · β {{ matchingSettings.betaMeters }} 米</span>
            <button type="button" class="link-button" :aria-expanded="settingsOpen" aria-controls="settings-fields"
              @click="settingsOpen = !settingsOpen">{{ settingsOpen ? '收起' : '展开' }}</button>
          </div>
          <div id="settings-fields" v-show="settingsOpen">
            <div class="matching-fields">
              <label>搜索半径（米）
                <input v-model.number="draft.radiusMeters" type="number" min="10" max="150" step="1" required />
              </label>
              <label>连续点数上限
                <input v-model.number="draft.windowSize" type="number" min="1" max="8" step="1" required />
              </label>
              <label>观测尺度 σ（米）
                <input v-model.number="draft.sigmaMeters" type="number" min="0.01" max="500" step="any" required />
                <small>越小越偏向近路</small>
              </label>
              <label>转移尺度 β（米）
                <input v-model.number="draft.betaMeters" type="number" min="0.01" max="500" step="any" required />
                <small>越大越容忍绕行</small>
              </label>
            </div>
            <button type="submit" class="button primary"><svg aria-hidden="true" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M20 10a8 8 0 1 0-2 8M20 4v6h-6" /></svg>应用并重算</button>
          </div>
        </form>
        <EvaluationPanel v-if="canPlay && selectedTrack > 0" :report="report" :progress="progress"
          :error="evaluationError" :point-no="currentPoint + 1" @clear="clearEvaluation" @run="runEvaluation" @jump="pauseAndSeek" />
        <p class="muted" v-if="matching" role="status">正在匹配当前点…</p>
        <p class="error" v-else-if="matchError" role="alert">{{ matchError }}</p>
        <p v-else-if="match?.roadId" class="match-result">
          {{ match.roadName || '未命名道路' }} · 偏移 {{ Math.round(match.offsetMeters) }} 米
        </p>
        <p v-else-if="match" class="muted">当前点未匹配到道路。</p>
        <div v-if="match?.candidates.length" class="match-candidates" :aria-busy="matching">
          <h3>候选道路 · {{ match.candidates.length }} <small>{{ matching ? '正在更新' : `依据最近 ${match.pointsUsed} 个点` }}</small></h3>
          <ul aria-label="候选道路及相对概率">
            <li v-for="candidate in match.candidates" :key="candidate.roadId"
              :class="{ 'candidate-selected': candidate.roadId === match.roadId }">
              <div class="candidate-line">
                <strong>{{ candidate.roadName || '未命名道路' }}</strong>
                <span>{{ formatCandidateProbability(candidate.probability) }}</span>
              </div>
              <progress max="1" :value="candidate.probability" :aria-label="`道路 ${candidate.roadId} 的相对概率`" />
              <small>
                #{{ candidate.roadId }} · 偏移 {{ Math.round(candidate.offsetMeters) }} 米 ·
                {{ candidate.roadId === match.roadId ? '选中' : candidate.reachable ? '候选' : '当前窗口无可达转移' }}
              </small>
            </li>
          </ul>
          <p class="muted">百分比为当前窗口内的相对权重。</p>
        </div>
        <p v-else-if="!historyBusy && !historyError && !history.length && !fileBusy && !canPlay" class="muted">
          从底部导入 TXT，或按 README 运行示例 SQL 后刷新。匹配前请用地图工具栏的下载按钮获取轨迹附近的路网。
        </p>
        <p v-else-if="!match && !matching && !matchError" class="muted">点击地图轨迹或拖动底部进度条，查看当前点的候选道路。</p>
      </template>
    </aside>
  </main>
  <footer v-if="planning" class="console route-bar" aria-live="polite">
    <template v-if="planner.route.result">
      <strong>{{ (planner.route.result.meters / 1000).toFixed(3) }} 公里</strong>
      <span>{{ planner.route.result.legs.length }} 个路段</span>
      <button type="button" class="button secondary" @click="map.fitRoute()">查看全程</button>
    </template>
    <span v-else>{{ planner.route.busy ? '正在计算路线…' : 'OSM 路网 · 依次选择起点和终点，按距离规划' }}</span>
  </footer>
  <footer v-else class="console" aria-label="轨迹与回放">
    <div class="track-toolbar">
      <div class="track-picker">
        <label for="history">GPS 轨迹</label>
        <select id="history" class="map-tool-select" aria-label="GPS 轨迹" v-model="selectedTrack" :disabled="annotating || fileBusy || historyBusy"
          @change="selectHistory(selectedTrack)">
          <option v-if="selectedTrack === -1" disabled :value="-1">{{ fileName }}</option>
          <option v-if="!history.length && selectedTrack === null" disabled :value="null">
            {{ historyBusy ? '读取轨迹中…' : historyError ? '读取失败' : '暂无轨迹，请导入轨迹' }}
          </option>
          <option v-for="item in history" :key="item.id" :value="item.id">
            {{ item.name }} · {{ item.pointCount }} 点 · {{ new Date(item.importedAt).toLocaleString('zh-CN') }}
          </option>
        </select>
        <button v-if="hasMore || historyError" class="link-button" type="button" :disabled="historyBusy" @click="loadHistory">
          {{ historyError ? '重试' : '更早' }}
        </button>
      </div>
      <div class="file-tools">
        <button class="button secondary" type="button" :disabled="!canPlay" @click="map.fitTrack()"><svg aria-hidden="true" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M12 2v4m0 12v4M2 12h4m12 0h4M5 12a7 7 0 1 0 14 0 7 7 0 1 0-14 0M12 11v2" /></svg>定位轨迹</button>
        <button v-if="!annotating" class="button secondary" type="button" :disabled="!canPlay || !(selectedTrack > 0)"
          @click="enterAnnotation">人工标注</button>
        <button v-else class="button secondary" type="button" @click="panel.exit()">退出标注</button>
        <details v-if="!annotating" class="track-import" ref="importMenu" @keydown.esc="importMenu.open = false">
          <summary class="button secondary"><svg aria-hidden="true" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M12 16V3m-5 5 5-5 5 5M4 15v5h16v-5" /></svg>导入 TXT</summary>
          <div class="import-body card">
            <label>选择 TXT 文件 · 自动保存到数据库
              <input type="file" :disabled="annotating || fileBusy || historyBusy" accept=".txt,text/plain" @change="chooseFile" />
            </label>
            <p class="muted">UTF-8 · WGS84 · 每行填写经度、纬度，可附时间，用英文逗号分隔。保存文件名、有效坐标、时间和分段信息。</p>
          </div>
        </details>
      </div>
    </div>
    <div class="playback-bar" aria-label="轨迹回放">
      <div class="track-actions">
        <button class="button secondary" type="button" :disabled="annotating || !canPlay" @click="startPlayback(0)">
          <svg aria-hidden="true" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
            <path d="M3 4v6h6M3.5 10a9 9 0 1 1 1.2 7" />
          </svg>重新开始
        </button>
        <button class="button primary" type="button" :disabled="annotating || !canPlay" @click="togglePlayback">
          <svg aria-hidden="true" width="14" height="14" viewBox="0 0 16 16" fill="currentColor">
          <path :d="playing ? 'M3 2h4v12H3zM9 2h4v12H9z' : 'M3 1l11 7-11 7z'" />
        </svg>
        {{ playing ? '暂停' : '播放' }}
        </button>
        <button class="button secondary" type="button" :disabled="locked || !canPlay || currentPoint === 0"
          @click="moveTo(currentPoint - 1)"><svg aria-hidden="true" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M5 5v14M18 5 8 12l10 7z" /></svg>上一个点</button>
        <button class="button secondary" type="button" :disabled="locked || !canPlay || currentPoint === pointCount - 1"
          @click="moveTo(currentPoint + 1)">下一个点<svg aria-hidden="true" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M19 5v14M6 5l10 7-10 7z" /></svg></button>
      </div>
      <label class="playback-progress">回放进度
        <input type="range" min="0" :max="Math.max(0, pointCount - 1)" :value="currentPoint"
          :disabled="locked || !canPlay" @input="moveTo($event.target.valueAsNumber)" />
      </label>
      <span class="point-count">{{ pointCount ? currentPoint + 1 : 0 }} / {{ pointCount }} 点</span>
      <label class="playback-follow">
        <input v-model="followTrack" type="checkbox" />跟随轨迹
      </label>
      <label class="playback-speed">
        <span>回放速度</span>
        <input :disabled="annotating" v-model.number="playbackRate" type="range" min="0.5" max="2" step="0.05"
          aria-label="回放速度" :aria-valuetext="`${playbackRate.toFixed(2)}倍速`" />
        <span class="playback-rate">{{ playbackRate.toFixed(2) }}×</span>
      </label>
    </div>
  </footer>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import RoutePanel from '../components/RoutePanel.vue'
import { useRoutePlan } from '../composables/useRoutePlan.js'
import EvaluationPanel from '../components/EvaluationPanel.vue'
import { useEvaluation } from '../composables/useEvaluation.js'
import AnnotationPanel from '../components/AnnotationPanel.vue'
import CivicMap from '../components/CivicMap.vue'
import { formatCandidateProbability } from '../utils/model.js'
import { usePlayback } from '../composables/usePlayback.js'
import { useRoadViewport } from '../composables/useRoadViewport.js'
import { useTrackLibrary } from '../composables/useTrackLibrary.js'

const map = ref(null)
const planning = ref(false)
const planner = useRoutePlan()
const panel = ref(null)
const annotating = ref(false)
const locked = ref(false)
const markedRoads = ref([])
const markedRange = ref(null)
const trackSamples = []
const pointCount = ref(0)
const fileBusy = ref(false)
const canPlay = computed(() => !fileBusy.value && pointCount.value > 0)

const {
  roadCollection, roadError, viewportChanged, loadRoads, refreshRoads
} = useRoadViewport()

const {
  currentPoint, playing, followTrack, playbackRate, match, matching, matchError, matchingSettings, draft,
  inspectPoint, seek, pauseAndSeek, togglePlayback, startPlayback, applyMatchingSettings, resetPlayback,
} = usePlayback({ map, trackSamples, pointCount, canPlay })

const {
  history, historyBusy, historyError, hasMore, selectedTrack, importMenu, fileName, fileError,
  badRowCount, badRows, loadHistory, selectHistory, chooseFile,
} = useTrackLibrary({ map, trackSamples, pointCount, fileBusy, resetPlayback })

const { report, progress, error: evaluationError, clear: clearEvaluation, run: runEvaluation } =
  useEvaluation(selectedTrack, trackSamples, matchingSettings)

const settingsOpen = ref(true)
watch(report, result => {
  if (result?.total) settingsOpen.value = false
})

function showMarkedRange(range) {
  markedRange.value = range
  map.value.showTrackPosition(range ? range[0] - 1 : currentPoint.value)
}

function enterAnnotation() {
  clearEvaluation()
  inspectPoint(currentPoint.value)
  annotating.value = true
}

function exitAnnotation() {
  annotating.value = false
  markedRoads.value = []
  markedRange.value = null
  locked.value = false
  pauseAndSeek(currentPoint.value)
}

function moveTo(index) {
  if (annotating.value) inspectPoint(index)
  else pauseAndSeek(index)
}

function enterPlanning() {
  if (playing.value) togglePlayback()
  planning.value = true
}

function roadsImported() {
  planner.invalidate()
  clearEvaluation()
  refreshRoads()
  if (!planning.value && !annotating.value && canPlay.value && !playing.value) seek(currentPoint.value)
}

onMounted(loadHistory)
</script>

<style scoped>
.track-toolbar, .playback-bar {
  display: flex; gap: 18px; align-items: center; padding: 12px 18px; background: var(--paper);
}
.app-title {
  display: flex; align-items: center; gap: 9px; padding: 10px 16px;
  font-size: 1.1rem; letter-spacing: .04em; background: var(--paper); border-bottom: 1px solid var(--line);
}
.app-title svg { color: var(--accent); }
.app-title h1 { font: inherit; font-weight: 650; }
.app-title nav { display: flex; margin-left: 10px; background: #edf2f7; border-radius: 5px; padding: 3px; }
.app-title nav button { font-size: .85rem; color: var(--muted); background: transparent; border: 0; border-radius: 3px; padding: 5px 12px; }
.app-title nav [aria-pressed=true] { background: var(--accent); color: white; }
.route-bar { display: flex; align-items: center; gap: 12px; font-size: .85rem; padding: 10px 16px; min-height: 56px; }
.route-bar strong { color: var(--accent); font-size: 1rem; }
.route-bar button { margin-left: auto; }
@media (max-width: 480px) {
  .app-title { padding: 8px; gap: 4px; font-size: .94rem; flex-wrap: wrap; }
  .app-title nav { margin-left: auto; }
  .app-title nav button { padding: 5px 7px; }
}
.console { background: var(--paper); border-top: 1px solid var(--line); z-index: 2; }
.track-toolbar { padding-block: 9px; background: #f8fafc; }
.track-picker, .file-tools { display: flex; align-items: center; gap: 10px; white-space: nowrap; }
.track-picker { min-width: 0; flex: 1; max-width: 720px; margin-right: auto; }
.track-picker select { text-overflow: ellipsis; }
.track-import { position: relative; }
.track-import summary { display: flex; align-items: center; cursor: pointer; list-style: none; }
.track-import summary::-webkit-details-marker { display: none; }
.track-import[open] summary { background: var(--tint); }
.import-body.card {
  position: absolute; z-index: 5; bottom: calc(100% + 8px); right: 0; width: min(320px, 90vw);
  white-space: normal; box-shadow: 0 10px 32px #14281f25;
}
.import-body p { margin-bottom: 0; }
.notices { background: #fff6df; padding: 6px 18px; font-size: .84rem; overflow-wrap: anywhere; }
.track-grid {
  flex: 1; min-height: 0; display: grid; grid-template-columns: minmax(0, 1fr) clamp(304px, 29%, 390px);
  grid-template-rows: minmax(0, 1fr); gap: 8px; padding: 8px;
}
.side { display: flex; flex-direction: column; overflow-y: auto; }
.side > p { margin: 10px 0; }
.track-actions { display: flex; gap: 6px; white-space: nowrap; }
.track-actions .primary { order: 1; min-width: 76px; }
.track-actions .button:last-child { order: 2; }
.playback-heading { display: flex; align-items: center; justify-content: space-between; gap: 8px; }
.playback-heading span { font-size: .82rem; color: var(--muted); font-variant-numeric: tabular-nums; }
.playback-bar { background: #e8f0f8; border-top: 1px solid var(--line); padding-block: 11px; }
.playback-bar label { color: #344b63; }
.playback-bar .button, .matching-settings .button, .file-tools .button, .playback-heading h2 {
  display: flex; align-items: center; justify-content: center; gap: 6px;
}
.playback-bar svg, .file-tools svg, .matching-settings svg { flex: none; }
.playback-heading svg { color: var(--accent); }
.matching-fields input, .candidate-line span, .point-count, .playback-rate {
  font-family: ui-monospace, "SFMono-Regular", Consolas, monospace; font-variant-numeric: tabular-nums;
}
.track-picker label { font-weight: 600; }
.playback-progress, .playback-speed { display: flex; align-items: center; gap: 10px; white-space: nowrap; min-width: 0; }
.playback-follow { display: flex; align-items: center; gap: 5px; white-space: nowrap; cursor: pointer; }
.playback-progress { flex: 1; }
.playback-speed { width: clamp(190px, 21vw, 310px); }
.point-count { font-size: .86rem; font-variant-numeric: tabular-nums; white-space: nowrap; }
.playback-rate { text-align: right; font-variant-numeric: tabular-nums; }
.playback-progress input[type="range"], .playback-speed input[type="range"] { padding: 0; min-height: 28px; margin: 0; accent-color: var(--accent); background: transparent; border: 0; }
.matching-settings { border-bottom: 1px solid var(--line); padding-bottom: 8px; }
.matching-settings .link-button { font-size: .82rem; white-space: nowrap; }
.playback-heading h2 { white-space: nowrap; }
.matching-settings .button { width: 100%; }
.matching-settings .playback-heading span { text-align: right; font-size: .75rem; line-height: 1.5; }
.matching-fields { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px 12px; margin: 12px 0; }
.match-result { color: #076449; font-weight: 600; }
.match-candidates { flex: none; }
.match-candidates .muted { margin: 8px 0 0; font-size: .75rem; }
.match-candidates h3 { margin: 0 0 8px; }
.match-candidates h3 small { font-weight: normal; margin-inline-start: 6px; }
.match-candidates li { padding: 6px 9px; line-height: 1.35; border-bottom: 1px solid var(--line); }
.match-candidates .candidate-selected { background: #e8f5ef; border-left: 3px solid #10815e; padding-left: 6px; }
.candidate-line { display: flex; justify-content: space-between; gap: 8px; font-size: .88rem; }
.match-candidates progress { display: block; width: 100%; height: 4px; margin: 4px 0; appearance: none; border: 0; background: #dbe3e9; --bar: #ca4050; }
.candidate-selected progress { --bar: #0b805c; }
.match-candidates progress::-webkit-progress-bar { background: #dbe3e9; }
.match-candidates progress::-webkit-progress-value { background: var(--bar); }
.match-candidates progress::-moz-progress-bar { background: var(--bar); }
.match-candidates li small { display: block; color: var(--muted); font-size: .8rem; }
.candidate-line strong { overflow-wrap: anywhere; }
.candidate-line span { white-space: nowrap; }

@media (max-width: 1100px) {
  .playback-bar { gap: 10px; }
  .playback-bar svg, .playback-speed > span:first-child { display: none; }
  .playback-speed { width: 155px; }
}
@media (max-width: 940px) {
  .track-toolbar, .playback-bar { gap: 10px; padding: 10px 12px; }
  .track-picker label { display: none; }
  .track-grid { gap: 6px; padding: 6px; }
  .file-tools, .track-actions { gap: 5px; }
  .side { padding: 12px; }
  .playback-progress { font-size: 0; gap: 0; }
}
@media (max-width: 760px), (max-height: 490px) {
  .console { position: sticky; bottom: 0; }
  .track-toolbar { flex-wrap: wrap; gap: 4px; padding-block: 6px; }
  .track-picker { flex: 1 1 185px; max-width: none; }
  .file-tools { width: 100%; justify-content: space-between; }
  .track-grid { display: flex; flex-direction: column; }
  .side { overflow: visible; }
  .playback-bar {
    display: grid; grid-template-columns: minmax(0, 1fr) auto;
    gap: 5px 10px; padding-bottom: max(10px, env(safe-area-inset-bottom));
  }
  .track-actions { grid-column: 1 / -1; }
  .playback-follow { grid-area: 3 / 2; }
  .playback-progress { grid-area: 1 / 1; }
  .point-count { grid-area: 1 / 2; text-align: right; }
  .playback-speed { width: 100%; }
  .playback-speed > span:first-child { display: none; }
  .track-actions .primary { min-width: 52px; }
  .playback-bar svg, .file-tools .button svg { display: none; }
  .track-actions .button { padding-inline: 6px; font-size: .8rem; }
}
@media (max-width: 520px) {
  .track-actions .button { flex: 1; }
}
@media (max-width: 440px) {
  .track-picker { flex-basis: 100%; }
  .track-picker label { display: block; }
  .playback-speed { gap: 3px; }
  .point-count { font-size: .74rem; }
  .file-tools { flex-wrap: wrap; }
  .import-body.card { width: 84vw; }
}
#road-download-slot { flex: none; }
</style>
