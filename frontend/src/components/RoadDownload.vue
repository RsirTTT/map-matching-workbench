<template>
  <section ref="panel" class="road-download" aria-label="下载 OSM 路网">
    <header>
      <h2>下载路网</h2>
      <button class="link-button" type="button" @click="toggle">{{ collapsed ? '展开' : busy ? '收起' : '关闭' }}</button>
    </header>
    <div v-if="!collapsed" class="download-controls">
      <label>数据源
        <select v-model="server" :disabled="busy" @change="clearFile(); message = ''">
          <option value="asia">亚洲镜像</option>
          <option value="global">全球主站</option>
        </select>
      </label>
      <button type="button" class="button secondary" :disabled="busy" @click="viewport">取当前视口</button>
      <button type="button" class="button secondary" :disabled="busy" :aria-pressed="choosing" @click="draw">框选范围</button>
      <button class="button primary" title="下载 OSM 路网数据并写入本机数据库" type="button" :disabled="choosing || busy || !allowed" @click="download">
        {{ busy ? '正在下载…' : '下载并入库' }}
      </button>
    </div>
    <div class="download-status">
      <span v-if="!collapsed && choosing">在地图上拖出矩形，或取当前视口取消</span>
      <span v-else-if="!collapsed">已选 {{ area.toFixed(2) }} km² {{ allowed ? '' : '· 请缩小范围，经纬跨度各限 0.08°' }}</span>
      <div v-if="busy || summary" class="road-progress" :class="{ complete: summary }">
        <div role="status">{{ progress.label }}</div>
        <div class="road-meter" role="progressbar" aria-label="路网下载进度" :aria-valuenow="progress.percent"
          :class="{ streaming: progress.percent === undefined }">
          <i v-if="progress.percent !== undefined" :style="{ width: progress.percent + '%' }"></i>
        </div>
        <dl v-if="summary" aria-label="入库统计">
          <div><dt>新增</dt><dd>{{ summary.inserted }}</dd></div>
          <div><dt>更新</dt><dd>{{ summary.updated }}</dd></div>
          <div><dt>无变化</dt><dd>{{ summary.unchanged }}</dd></div>
        </dl>
      </div>
      <small v-if="!busy && (!summary || message)" role="status">{{ message || '仅将所选边界发送至 Overpass。平移后需重新取范围。' }}</small>
      <a v-if="file" :href="file" download="osm-roads.geojson">导出 GeoJSON</a>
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
const summary = ref(null)
const message = ref('')
const file = ref(null)
const allowed = computed(() => bounds.value && downloadableExtent(bounds.value))

function select(extent) {
  box.setActive(false)
  choosing.value = false
  const polygon = fromExtent(extent)
  bounds.value = transformExtent(extent, 'EPSG:3857', 'EPSG:4326')
  area.value = getArea(polygon) / 1e6
  source.clear()
  source.addFeature(new Feature(polygon))
  message.value = ''
  clearFile()
}

function viewport() {
  map.updateSize()
  select(map.getView().calculateExtent(map.getSize()))
}

function draw() {
  choosing.value = true
  source.clear()
  box.setActive(true)
  message.value = ''
  clearFile()
}

function clearFile() {
  summary.value = null
  if (file.value) URL.revokeObjectURL(file.value)
  file.value = null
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
  const id = crypto.randomUUID()
  poll = new AbortController()
  progress.value = downloadProgress({ phase: 'waiting' })
  busy.value = true
  message.value = ''
  clearFile()
  try {
    const request = downloadRoads(id, server.value, bounds.value)
    monitor(id, poll.signal)
    const result = await request
    if (poll.signal.aborted) return
    const { received, inserted, updated, unchanged } = result
    summary.value = { received, inserted, updated, unchanged }
    progress.value = { label: '入库完成 · 共 ' + received + ' 条', percent: 100 }
    if (!received && server.value === 'asia') message.value = '亚洲镜像未找到道路，亚洲以外请选择全球主站'
    if (result.received) {
      file.value = URL.createObjectURL(new Blob([result.geojson], { type: 'application/geo+json' }))
      emit('imported')
    }
  } catch (error) {
    message.value = '下载失败。' + error.message
  } finally {
    poll.abort()
    busy.value = false
  }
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
  clearFile()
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
.download-controls label, .download-controls .primary { grid-column: 1 / -1; }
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
.road-progress dl {
  display: grid; grid-template-columns: repeat(3, 1fr); margin: 9px 0 4px; text-align: center; color: var(--muted);
}
.road-progress dl div + div { border-left: 1px solid var(--line); }
.road-progress dd { margin: 2px 0 0; font-size: 1rem; color: var(--ink); font-weight: 600; }
.download-status a:last-child { margin-left: auto; }
.road-download button[aria-pressed=true] { border-color: #1564cf; color: #1564cf; }
</style>
