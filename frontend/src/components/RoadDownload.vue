<template>
  <section ref="panel" class="road-download" aria-label="下载 OSM 地图数据">
    <header>
      <h2>下载地图数据</h2>
      <button class="link-button" type="button" @click="toggle">{{ collapsed ? '展开' : busy ? '收起' : '关闭' }}</button>
    </header>
    <div v-if="!collapsed" class="download-controls">
      <label>数据源
        <select v-model="server" :disabled="busy" @change="clearResults()">
          <option value="asia">亚洲镜像</option>
          <option value="global">全球主站</option>
        </select>
      </label>
      <fieldset :disabled="busy">
        <legend>下载内容 · 可多选</legend>
        <MapCategories v-model="selected" />
      </fieldset>
      <button type="button" class="button secondary" :disabled="busy" @click="viewport">取当前视口</button>
      <button type="button" class="button secondary" :disabled="busy" :aria-pressed="choosing" @click="draw">框选范围</button>
      <button class="button primary" title="下载 OSM 地图数据并写入本机数据库" type="button" :disabled="choosing || busy || !allowed || !selected.length" @click="download">
        {{ busy ? '正在下载…' : '下载并入库' }}
      </button>
    </div>
    <div class="download-status">
      <span v-if="!collapsed && choosing">在地图上拖出矩形，或取当前视口取消</span>
      <span v-else-if="!collapsed">已选 {{ area.toFixed(2) }} km² {{ allowed ? '' : '· 请缩小范围，经纬跨度各限 0.08°' }}</span>
      <div v-if="busy" class="road-progress">
        <div role="status">{{ current }} · {{ progress.label }}</div>
        <div class="road-meter" role="progressbar" aria-label="当前类别下载进度" :aria-valuenow="progress.percent"
          :class="{ streaming: progress.percent === undefined }">
          <i v-if="progress.percent !== undefined" :style="{ width: progress.percent + '%' }"></i>
        </div>
      </div>
      <div v-else-if="results.length && results.every(row => !row.error)" class="road-progress complete">
        入库完成
        <div class="road-meter"><i style="width:100%"></i></div>
      </div>
      <div v-for="row in results" :key="row.id" class="result" role="status">
        <b>{{ row.name }}</b>
        <span v-if="row.error" role="alert">{{ row.error }}</span>
        <template v-else>
          <span>新增 {{ row.inserted }} · 更新 {{ row.updated }} · 无变化 {{ row.unchanged }}</span>
          <span v-if="row.skipped">跳过 {{ row.skipped }} 条不完整或无效的要素</span>
          <a v-if="row.file" :href="row.file" :download="'osm-' + row.id + '.geojson'">导出 GeoJSON</a>
        </template>
      </div>
      <small v-if="!busy && !results.length">仅向 Overpass 发送范围和类别。平移后请重新取范围。</small>
      <small v-if="!busy && results.length">下载不改变显示状态，请在地图上方「图层」中勾选查看。</small>
      <a v-if="!collapsed" href="https://www.openstreetmap.org/copyright" target="_blank" rel="noopener">© OpenStreetMap 贡献者</a>
    </div>
  </section>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import DragBox from 'ol/interaction/DragBox.js'
import VectorLayer from 'ol/layer/Vector.js'
import VectorSource from 'ol/source/Vector.js'
import Feature from 'ol/Feature.js'
import { fromExtent } from 'ol/geom/Polygon.js'
import { transformExtent } from 'ol/proj.js'
import { getArea } from 'ol/sphere.js'
import MapCategories from './MapCategories.vue'
import { overlays } from '../map/osmFeatures.js'
import { downloadRoads, getDownloadProgress } from '../api/roads.js'
import { downloadableExtent, downloadProgress } from '../utils/model.js'

const { map } = defineProps({ map: { type: Object, required: true } })
const emit = defineEmits(['close', 'imported'])
const box = new DragBox({ className: 'road-box' })
const source = new VectorSource({ wrapX: false })
const selection = new VectorLayer({ source, zIndex: 99 })
const server = ref('asia')
const bounds = ref(null)
const area = ref(0)
const choosing = ref(false)
const busy = ref(false)
const collapsed = ref(false)
const panel = ref(null)

function reveal() {
  panel.value.closest('.side').scrollTop = 0
}

function toggle() {
  if (!collapsed.value && !busy.value) {
    emit('close')
    return
  }
  collapsed.value = !collapsed.value
  selection.setVisible(!collapsed.value)
  if (!collapsed.value) reveal()
}
defineExpose({ toggle, collapsed })
const categories = [{ id: 'roads', name: '道路与属性' }, ...overlays]
const selected = ref(['roads'])
const results = ref([])
const current = ref('')
const allowed = computed(() => bounds.value && downloadableExtent(bounds.value))

function select(extent) {
  box.setActive(false)
  choosing.value = false
  const polygon = fromExtent(extent)
  bounds.value = transformExtent(extent, 'EPSG:3857', 'EPSG:4326')
  area.value = getArea(polygon) / 1e6
  source.clear()
  source.addFeature(new Feature(polygon))
  clearResults()
}

function viewport() {
  map.updateSize()
  select(map.getView().calculateExtent(map.getSize()))
}

function draw() {
  choosing.value = true
  source.clear()
  box.setActive(true)
  clearResults()
}

function clearResults() {
  for (const row of results.value) if (row.file) URL.revokeObjectURL(row.file)
  results.value = []
}

const progress = ref(null)
let poll

async function monitor(id, signal) {
  try {
    const state = await getDownloadProgress(id, signal)
    if (!signal.aborted && state.phase !== 'idle') progress.value = downloadProgress(state)
  } catch {
    if (!signal.aborted) progress.value = { label: '进度暂不可用，正在等待下载结果' }
  }
  if (!signal.aborted) setTimeout(() => {
    if (!signal.aborted) monitor(id, signal)
  }, 500)
}

async function download() {
  clearResults()
  busy.value = true
  const queue = categories.filter(item => selected.value.includes(item.id))
  for (const item of queue) {
    current.value = (results.value.length + 1) + '/' + queue.length + ' ' + item.name
    const id = crypto.randomUUID()
    poll = new AbortController()
    progress.value = downloadProgress({ phase: 'waiting' })
    try {
      const request = downloadRoads(id, server.value, bounds.value, item.id)
      monitor(id, poll.signal)
      const result = await request
      if (poll.signal.aborted) return
      const { inserted, updated, unchanged, skipped } = result
      const file = inserted + updated + unchanged > 0 ? URL.createObjectURL(new Blob([result.geojson], { type: 'application/geo+json' })) : null
      results.value.push({ ...item, inserted, updated, unchanged, skipped, file })
      if (file) emit('imported', item.id)
    } catch (error) {
      if (poll.signal.aborted) return
      const errorText = error.status === 502 && error.message === '请求失败（502）'
        ? '网关未返回详情，请确认本机后端已启动后重试' : error.message
      results.value.push({ ...item, error: errorText })
    } finally {
      poll.abort()
    }
  }
  busy.value = false
}

box.setActive(false)
box.on('boxend', () => select(box.getGeometry().getExtent()))
map.addInteraction(box)
map.addLayer(selection)
onMounted(() => {
  viewport()
  reveal()
})
onBeforeUnmount(() => {
  poll?.abort()
  clearResults()
  map.removeInteraction(box)
  map.removeLayer(selection)
})
</script>

<style scoped>
:global(.road-box) { border: 2px solid #1564cf; background: #1564cf22; }
.road-download {
  margin-bottom: 14px; padding-bottom: 12px; border-bottom: 1px solid var(--line);
}
.road-download header { display: flex; align-items: center; justify-content: space-between; font-size: .85rem; }
.download-controls {
  display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 8px; margin-top: 8px;
}
.download-controls label { display: flex; align-items: center; gap: 8px; white-space: nowrap; }
.download-controls select, .download-controls .button { height: 34px; padding-block: 0; font-size: .85rem; }
.download-controls > label, .download-controls .primary { grid-column: 1 / -1; }
.download-status {
  display: flex; align-items: center; flex-wrap: wrap; gap: 5px 12px; margin-top: 8px;
  font-size: .76rem; color: var(--muted); font-variant-numeric: tabular-nums;
}
.download-status small { width: 100%; font-size: inherit; }
.road-progress { width: 100%; color: var(--accent); }
.road-meter { height: 6px; margin: 6px 0; border-radius: 3px; background: #dce5ed; overflow: hidden; }
.road-meter i { display: block; height: 100%; background: currentColor; transition: width .25s ease-out; }
.road-meter.streaming {
  background: repeating-linear-gradient(115deg, #83b7e6 0 7px, #cee3f7 7px 14px);
  background-size: 31px 100%; animation: road-stream .85s linear infinite;
}
@keyframes road-stream { to { background-position: 31px 0; } }
@media (prefers-reduced-motion: reduce) {
  .road-meter.streaming { animation: none; }
  .road-meter i { transition: none; }
}
.road-progress.complete { color: #087657; }
fieldset {
  min-width: 0; width: 100%; grid-column: 1 / -1;
  border: 1px solid var(--line); margin: 0; padding: 8px; gap: 8px; font-size: .8rem;
}
legend { color: var(--muted); padding: 0 4px; }
.result { display: flex; flex-wrap: wrap; width: 100%; align-items: center; gap: 4px 10px; }
.result b { color: var(--ink); }
.result [role=alert] { color: #aa3023; }
.download-status a:last-child { margin-left: auto; }
.road-download button[aria-pressed=true] { border-color: #1564cf; color: #1564cf; }
</style>
