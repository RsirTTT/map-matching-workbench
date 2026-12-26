<template>
  <section class="map-shell" aria-label="道路与轨迹地图" @keydown.esc="closeRoad">
    <div class="map-top">
      <div class="map-layers" aria-label="地图图层">
        <label class="basemap-picker"><span>底图</span>
          <select v-model="basemapKind" class="map-tool-select" aria-label="底图" :disabled="keyBusy">
            <option value="street">OSM 街道</option>
            <option value="imagery">Sentinel‑2 影像</option>
            <option v-for="(name, kind) in providers" :key="kind" :value="kind">{{ name }}</option>
            <option value="none">关闭底图</option>
          </select>
        </label>
        <button v-if="providers[basemapKind]" class="button secondary map-icon" type="button"
          :disabled="keyBusy" aria-haspopup="dialog" aria-label="底图密钥设置" title="底图密钥设置与断开连接"
          @click="keyDialog.showModal()">
          <svg aria-hidden="true" width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linejoin="round">
            <path d="M10 2h4l.5 2.5 1.1.5 2.1-1.4 2.7 2.7L19 8.4l.5 1.1L22 10v4l-2.5.5-.5 1.1 1.4 2.1-2.7 2.7L15.6 19l-1.1.5L14 22h-4l-.5-2.5-1.1-.5-2.1 1.4-2.7-2.7L5 15.6l-.5-1.1L2 14v-4l2.5-.5.5-1.1-1.4-2.1 2.7-2.7L8.4 5l1.1-.5Z" />
            <circle cx="12" cy="12" r="3.5" />
          </svg>
        </button>
        <label v-if="basemapKind === 'amap' || basemapKind === 'baidu'" class="basemap-picker"><span>模式</span>
          <select v-model="providerMode" aria-label="底图模式" :disabled="providerStatus !== 'ready'">
            <option value="street">街道</option>
            <option value="satellite">卫星</option>
            <option value="hybrid">混合</option>
          </select>
        </label>
        <div class="layer-switches">
          <button type="button" class="button secondary" popovertarget="map-layer-menu" @click="positionLayers">
            <svg aria-hidden="true" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linejoin="round">
              <path d="M2 7l10-5 10 5-10 5zM2 12l10 5 10-5M2 17l10 5 10-5" />
            </svg>
            图层
          </button>
          <button class="button secondary map-icon download-trigger" type="button"
            aria-label="下载 OSM 地图数据" aria-controls="road-download-slot"
            v-on="hintEvents" @keydown.esc.stop="hideMapHint"
            :aria-expanded="downloadOpen && !downloadPanel?.collapsed" @click="toggleDownload">
            <svg aria-hidden="true" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
              <path d="M12 2v13m-5-5 5 5 5-5M2 15v7h20v-7" />
            </svg>
          </button>
          <div id="map-layer-menu" ref="layerMenu" popover="auto" role="group" aria-label="图层显示">
            <label v-if="!route"><input :disabled="annotating" v-model="showTrack" type="checkbox" /> 原始轨迹与匹配结果</label>
            <small v-if="annotating">标注时保持路网和轨迹可见</small>
            <small v-else-if="localHybrid()">混合模式需要显示路网</small>
            <MapCategories v-model="displayed" v-model:styles="layerStyles" :locked-roads="annotating || localHybrid()" :warnings="overlayWarnings" />
          </div>
        </div>
      </div>
      <button class="button secondary map-icon" type="button" aria-label="返回默认视图"
        v-on="hintEvents" @keydown.esc.stop="hideMapHint" @click="reset">
        <svg aria-hidden="true" width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M3 11l9-8 9 8M5 10v11h5v-7h4v7h5V10" /></svg>
      </button>
      <dialog ref="keyDialog" class="key-dialog" aria-labelledby="key-title"
        @keydown.esc.stop @cancel.prevent="cancelKey">
        <form v-if="providers[basemapKind]" @submit.prevent="updateKey('PUT')">
          <header>
            <h2 id="key-title">{{ providers[basemapKind] }} · {{ saved ? '修改密钥' : '配置密钥' }}</h2>
            <a :href="keyHelp[basemapKind]" target="_blank" rel="noopener noreferrer">申请密钥 ↗</a>
          </header>
          <label>{{ basemapKind === 'amap' ? 'Web 端 JS API Key' : basemapKind === 'baidu' ? '浏览器端 AK' : basemapKind === 'esri' ? 'ArcGIS API Key' : 'Map Tiles API Key' }}
            <input v-model="providerKey" type="password" :placeholder="saved ? '输入新密钥以替换已存配置' : '粘贴浏览器密钥'"
              autocomplete="off" spellcheck="false" autocapitalize="off" required autofocus :disabled="keyBusy" />
          </label>
          <label v-if="basemapKind === 'amap'">高德安全密钥
            <input v-model="securityCode" type="password" placeholder="securityJsCode" autocomplete="off" required :disabled="keyBusy" />
          </label>
          <small>密钥加密保存到数据库，能访问该服务的用户可调用。刷新可自动连接，向厂商发送视口信息，可能计费。
            <template v-if="basemapKind === 'amap'">安全密钥在浏览器中可见，仅供开发调试。</template>
          </small>
          <small v-if="keyError" class="tile-warning" role="alert">{{ keyError }}</small>
          <button v-if="providerStatus === 'error' || (!saved && keyError)" type="button" class="link-button"
            :disabled="keyBusy" @click="updateKey('GET')">{{ saved ? '使用已存密钥重试' : '重新读取' }}</button>
          <div v-if="saved" class="key-actions">
            <button type="button" class="link-button" :disabled="keyBusy" @click="disconnect">断开并保留密钥</button>
            <button type="button" class="link-button" :disabled="keyBusy" @click="updateKey('DELETE')">删除密钥</button>
          </div>
          <footer>
            <button type="button" class="button secondary" :disabled="keyBusy" @click="cancelKey">取消</button>
            <button class="button primary" type="submit"
              :disabled="keyBusy || !providerKey.trim() || (basemapKind === 'amap' && !securityCode.trim())">
              {{ saved ? '覆盖并启用' : '保存并启用' }}
            </button>
          </footer>
        </form>
      </dialog>
      <Teleport v-if="mapHint" to="body">
        <span class="map-hint" :style="mapHint.style" aria-hidden="true">{{ mapHint.text }}</span>
      </Teleport>
      <Teleport v-if="downloadOpen" to="#road-download-slot">
        <RoadDownload ref="downloadPanel" :map="map" @close="downloadOpen = false"
          @imported="imported" />
      </Teleport>
    </div>
    <div ref="mapFrame" class="map-frame" :class="{ 'provider-active': providerStatus === 'ready' && ['amap', 'baidu'].includes(basemapKind) }">
      <div ref="target" class="map" :class="{ picking: route?.picking }" tabindex="0" aria-label="二维轨迹地图，可用方向键平移，按住 Shift 点击可查看重叠要素" />
      <section v-if="roadInfo" class="road-info" :class="{ left: roadInfo.left }" aria-label="地图要素详情" aria-live="polite">
        <button type="button" aria-label="关闭要素详情" @click="closeRoad">×</button>
        <select v-if="choices.length > 1" aria-label="选择重叠要素" :value="roadInfo.index"
          @change="inspectChoice(Number($event.target.value))">
          <option v-for="(item, i) in choices" :key="item.key" :value="i">{{ item.label }}</option>
        </select>
        <p v-if="roadInfo.error" role="alert">{{ roadInfo.error }}</p>
        <template v-else-if="roadInfo.rows">
          <h3>{{ roadInfo.title }}</h3>
          <dl><template v-for="([label, value], i) in roadInfo.rows" :key="i">
            <dt>{{ label }}</dt><dd>{{ value }}</dd>
          </template></dl>
        </template>
        <template v-else-if="roadInfo.detail">
          <h3>{{ roadInfo.detail.name || '未命名道路' }}</h3>
          <dl>
            <dt>OSM 编号</dt><dd>{{ roadInfo.detail.id }}</dd>
            <dt>道路类型</dt><dd>{{ roadTypes[roadInfo.detail.highway] || roadInfo.detail.highway }}</dd>
            <dt>通行方向</dt><dd>{{ directions[roadInfo.detail.oneway] || '未标注' }}</dd>
            <dt>路段全长</dt><dd>{{ roadInfo.detail.lengthMeters.toFixed(1) }} 米</dd>
            <dt>快照日期</dt><dd>{{ roadInfo.detail.snapshotAt.slice(0, 10) }}</dd>
            <dt>几何节点</dt><dd>{{ roadInfo.detail.nodeCount }} 个</dd>
          </dl>
          <small v-if="!roadInfo.tags">旧样本缺少完整标签，可下载此区域补充。</small>
        </template>
        <p v-else>正在读取道路…</p>
        <details v-if="roadInfo.tags" :key="choices[roadInfo.index].key">
          <summary>全部 OSM 标签（{{ Object.keys(roadInfo.tags).length }}）</summary>
          <dl><template v-for="(value, key) in roadInfo.tags" :key="key">
            <dt>{{ key }}</dt><dd>{{ value }}</dd>
          </template></dl>
        </details>
      </section>
    </div>
    <div class="map-footer">
      <div v-if="route" class="map-legend">
        <span v-if="route.picking">点击地图设置{{ route.picking === 'start' ? '起点' : '终点' }}，按住 Shift 可查看要素</span>
        <span v-else>点击地图要素查看详情</span>
        <span v-if="route.result">蓝线为当前路线，<template v-if="route.options.length > 1">灰线为备选，</template>虚线为吸附偏移</span>
      </div>
      <div v-else class="map-legend">
        <span v-if="annotating">蓝色为人工选择 · 点击路段添加或移除</span>
        <span v-else title="与轨迹重叠时，按住 Shift 点击"><i class="road-dot"></i>点击地图要素查看详情</span>
        <span><i class="track-dot"></i>原始 GPS 点及连线</span>
        <span><i class="playback-dot"></i>回放位置</span>
        <span v-if="!annotating"><i class="match-dot"></i>选中道路</span>
        <span v-if="!annotating"><i class="candidate-dot"></i>其他候选</span>
        <span v-if="!annotating"><i class="search-ring-symbol"></i>候选搜索范围</span>
      </div>
      <small v-if="providerStatus === 'loading'" role="status">正在连接底图…</small>
      <small v-else-if="providerStatus === 'error'" class="tile-warning" role="alert">连接失败，请点击齿轮重试或检查授权。</small>
      <small v-else-if="providerStatus === 'ready'">{{ basemapKind === 'google' ? 'Google Maps' : basemapKind === 'esri' ? 'Esri World Imagery' : providers[basemapKind] + ' · 视口近似对齐' }} · 路网来自 OpenStreetMap</small>
      <p v-if="tileFailed && basemapKind !== 'none'" class="tile-warning" role="status">部分底图瓦片加载失败。</p>
    </div>
  </section>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useBasemap } from '../composables/useBasemap.js'
import { createTrackLayers } from '../map/createTrackLayers.js'
import { createOverlay, defaultStyle, featureInfo, groups, layerStroke, overlayStyle, overlays, restriction } from '../map/osmFeatures.js'
import MapCategories from './MapCategories.vue'
import RoadDownload from './RoadDownload.vue'
import Map from 'ol/Map.js'
import View from 'ol/View.js'
import Feature from 'ol/Feature.js'
import GeoJSON from 'ol/format/GeoJSON.js'
import VectorLayer from 'ol/layer/Vector.js'
import { ATTRIBUTION as OSM_ATTRIBUTION } from 'ol/source/OSM.js'
import VectorSource from 'ol/source/Vector.js'
import { createRouteLayer } from '../map/routeLayer.js'
import { fromLonLat, toLonLat, transformExtent } from 'ol/proj.js'
import { defaults as defaultControls } from 'ol/control/defaults.js'
import ScaleLine from 'ol/control/ScaleLine.js'
import { Circle, Fill, Stroke, Style, Text } from 'ol/style.js'
import { latestRequest } from '../api/http.js'
import { getRoad } from '../api/roads.js'
import { defaultView } from '../map/defaultView.js'

const { center, zoom } = defaultView(import.meta.env)
const props = defineProps({
  route: Object,
  annotating: Boolean,
  markedRange: Array,
  evaluationErrors: Array,
  markedRoads: { type: Array, required: true },
  roads: { type: Object, default: null },
})
const emit = defineEmits(["rules-imported", "route-point", "extent", "mark-road", "track-select", "inspect-error", "roads-imported"])
const target = ref(null)
const downloadOpen = ref(false)
const downloadPanel = ref(null)
const mapHint = ref(null)
function showMapHint(event) {
  if (event.pointerType === 'touch') return
  const { left, width, bottom } = event.currentTarget.getBoundingClientRect()
  mapHint.value = {
    text: event.currentTarget.getAttribute('aria-label'),
    style: { left: Math.max(80, Math.min(window.innerWidth - 80, left + width / 2)) + 'px', top: (bottom + 6) + 'px' },
  }
}

function hideMapHint() {
  mapHint.value = null
}
const hintEvents = {
  pointerenter: showMapHint, pointerleave: hideMapHint,
  focus: showMapHint, blur: hideMapHint, click: hideMapHint,
}

function toggleDownload() {
  closeRoad()
  if (downloadOpen.value) downloadPanel.value.toggle()
  else downloadOpen.value = true
}
const layerMenu = ref(null)
function positionLayers(event) {
  const { left, bottom } = event.currentTarget.getBoundingClientRect()
  const style = layerMenu.value.style
  style.left = Math.max(8, Math.min(left, window.innerWidth - 278)) + 'px'
  style.top = bottom + 6 + 'px'
  style.maxHeight = 'calc(100dvh - ' + (bottom + 14) + 'px)'
}

const showRoads = ref(true)
const showTrack = ref(true)
const reader = new GeoJSON({ dataProjection: 'EPSG:4326', featureProjection: 'EPSG:3857' })
const visibleOverlays = ref([])
const overlayWarnings = ref({})
const layerStyles = ref(Object.fromEntries([...groups.flatMap(group => group.items), restriction]
  .map(item => [item.id, defaultStyle(item)])))
const extraLayers = overlays.map(item => createOverlay(item, reader, message => {
  overlayWarnings.value[item.id] = message
}))
for (const { id, layer } of extraLayers) {
  const { name } = overlays.find(item => item.id === id)
  watch(layerStyles.value[id], settings => layer.setStyle(overlayStyle(name, settings)))
}
let viewBounds
const displayed = computed({
  get: () => showRoads.value || localHybrid() ? ['roads', ...visibleOverlays.value] : visibleOverlays.value,
  set(ids) {
    if (!props.annotating && !localHybrid()) showRoads.value = ids.includes('roads')
    for (const item of extraLayers) {
      const visible = ids.includes(item.id)
      if (visible !== visibleOverlays.value.includes(item.id)) item.update(viewBounds, visible, true)
    }
    visibleOverlays.value = ids.filter(id => id !== 'roads')
  },
})

function imported(id) {
  if (id === 'restriction') emit('rules-imported')
  if (id !== 'roads') {
    extraLayers.find(item => item.id === id).refresh(viewBounds)
    return
  }
  closeRoad()
  emit('roads-imported')
}

const roadSource = new VectorSource({ wrapX: false, attributions: OSM_ATTRIBUTION })
const {
  errorLayer, showErrors, trackLayer, rangeLayer, showRange, cursorLayer, matchLayer, matchLabels, clearFeatures, appendTrack,
  moveCursor, showRoadMatch, fit, nearestIndex,
} = createTrackLayers(reader)

const roadStyle = new Style({ stroke: new Stroke({ color: '#244f62bb', width: 2 }) })
const imageryRoadStyle = [
  new Style({ stroke: new Stroke({ color: '#fcfcf1cc', width: 4 }) }),
  roadStyle,
]
const roadNames = new VectorLayer({
  source: roadSource, visible: false, declutter: true,
  style: feature => {
    const name = feature.get('name')
    if (!name) return
    return new Style({ text: new Text({
      text: name, placement: 'line', font: '12px sans-serif',
      fill: new Fill({ color: '#fff' }), stroke: new Stroke({ color: '#233343', width: 3 }),
    }) })
  },
})
const roadLayer = new VectorLayer({ source: roadSource, style: roadStyle })
// 底图切换会复用同一条道路样式，影像上的白色衬线随线宽同步调整。
watch(layerStyles.value.roads, settings => {
  roadStyle.setStroke(layerStroke({ ...settings, color: settings.color + 'bb' }))
  imageryRoadStyle[0].setStroke(layerStroke({ ...settings, size: settings.size + 2, color: '#fcfcf1cc' }))
  roadLayer.changed()
})
const roadInfo = ref(null)
const roadRequest = latestRequest()
const pickedSource = new VectorSource({ wrapX: false })
const pickedLayer = new VectorLayer({
  source: pickedSource,
  style: [
    new Style({ stroke: new Stroke({ color: '#fff', width: 9 }) }),
    new Style({
      stroke: new Stroke({ color: '#1564cf', width: 6 }),
      fill: new Fill({ color: '#1564cf24' }),
      image: new Circle({ radius: 9, stroke: new Stroke({ color: '#1564cf', width: 3 }), fill: new Fill({ color: '#ffffff40' }) }),
    }),
  ],
})
const roadTypes = {
  trunk: '快速干道', primary: '主要道路', secondary: '次要道路', tertiary: '三级道路',
  residential: '居住区道路', service: '服务道路', unclassified: '普通道路', living_street: '生活街道',
  trunk_link: '快速干道连接线', primary_link: '主要道路连接线', secondary_link: '次要道路连接线',
  tertiary_link: '三级道路连接线',
}
const directions = { yes: '正向单行', '1': '正向单行', true: '正向单行', '-1': '反向单行', no: '双向' }

// 保留命中的原始要素，切换重叠项时无需重新点图。
let choices = []
function closeRoad() {
  roadRequest.cancel()
  pickedSource.clear()
  roadInfo.value = null
  choices = []
}

function inspectFeatures(event) {
  closeRoad()
  const seen = new Set()
  map.forEachFeatureAtPixel(event.pixel, (feature, layer) => {
    const road = layer === roadLayer || layer === matchLayer
    const type = feature.getGeometry().getType()
    if (road && type !== 'LineString') return
    const key = (road ? 'roads' : feature.get('category')) + ':' + feature.getId()
    if (seen.has(key)) return
    seen.add(key)
    const name = road ? '道路' : overlays.find(item => item.id === feature.get('category')).name
    const priority = road && event.originalEvent.shiftKey ? -1 : ['Point', 'LineString', 'Polygon'].indexOf(type)
    choices.push({ feature, road, key, priority, label: name + ' · ' + feature.getId() })
  }, {
    layerFilter: layer => layer === roadLayer || layer === matchLayer || extraLayers.some(item => item.layer === layer),
    hitTolerance: 5,
  })
  if (!choices.length) return
  choices.sort((a, b) => a.priority - b.priority)
  inspectChoice(0, event.pixel[0] > map.getSize()[0] / 2)
}

async function inspectChoice(index, left = roadInfo.value.left) {
  const { feature, road } = choices[index]
  roadRequest.cancel()
  pickedSource.clear()
  pickedSource.addFeature(new Feature(feature.getGeometry()))
  if (!road) {
    roadInfo.value = { left, index, ...featureInfo(feature) }
    return
  }
  const signal = roadRequest.start()
  roadInfo.value = { left, index }
  try {
    const detail = await getRoad(feature.getId(), signal)
    if (!signal.aborted) roadInfo.value = { left, index, detail, tags: detail.tagsJson ? JSON.parse(detail.tagsJson) : null }
  } catch (error) {
    if (!signal.aborted) roadInfo.value = { left, index, error: error.message }
  }
}

let map
const {
  backdrop, basemapKind, providers, providerMode, providerStatus, localHybrid, mapFrame,
  keyDialog, keyBusy, keyError, keyHelp, saved, providerKey, securityCode, tileFailed,
  updateKey, cancelKey, disconnect, restoreBasemap,
} = useBasemap({ getMap: () => map, roadLayer, roadNames, roadStyle, imageryRoadStyle, showRoads })

function clearTrack() {
  closeRoad()
  clearFeatures()
}

function showTrackPosition(index, mode) {
  moveCursor(map, index, mode)
}

const planned = createRouteLayer()
watch(() => props.route, value => {
  closeRoad()
  planned.draw(value)
}, { deep: true })

function selectFeature(event) {
  if (props.route) {
    if (!props.route.picking || event.originalEvent.shiftKey) return inspectFeatures(event)
    const [lon, lat] = toLonLat(event.coordinate)
    emit('route-point', { lon, lat })
    return
  }
  if (props.annotating) {
    const road = map.forEachFeatureAtPixel(event.pixel, feature => feature, {
      layerFilter: layer => layer === roadLayer, hitTolerance: 6,
    })
    if (road) emit('mark-road', { id: road.getId(), name: road.get('name') })
    return
  }
  if (!event.originalEvent.shiftKey && props.evaluationErrors?.length) {
    const error = map.forEachFeatureAtPixel(event.pixel, feature => feature, {
      layerFilter: layer => layer === errorLayer, hitTolerance: 2,
    })
    if (error) {
      closeRoad()
      emit('inspect-error', error.get('index'))
      return
    }
  }
  const hit = map.hasFeatureAtPixel(event.pixel, { layerFilter: (layer) => layer === trackLayer, hitTolerance: 8 })
  if (!hit || event.originalEvent.shiftKey) return inspectFeatures(event)
  closeRoad()
  emit('track-select', nearestIndex(event.coordinate))
}

function fitTrack() {
  fit(map)
}

function syncExtent() {
  const size = map.getSize()
  if (!size?.[0] || !size[1]) return
  const [w, s, e, n] = transformExtent(map.getView().calculateExtent(size), 'EPSG:3857', 'EPSG:4326')
  viewBounds = [Math.max(-180, w), Math.max(-85.05112878, s), Math.min(180, e), Math.min(85.05112878, n)]
  emit('extent', viewBounds)
  for (const item of extraLayers) {
    if (visibleOverlays.value.includes(item.id)) item.update(viewBounds, true)
  }
}
function reset() {
  map.getView().animate({ center: fromLonLat(center), zoom: zoom, duration: 220 })
}
function highlightAnnotations() {
  pickedSource.clear()
  for (const id of props.markedRoads) {
    const road = roadSource.getFeatureById(id)
    if (road) pickedSource.addFeature(new Feature(road.getGeometry()))
  }
}

watch(() => props.annotating, active => {
  closeRoad()
  if (active) {
    showRoads.value = true
    showTrack.value = true
  }
})
watch(() => props.markedRoads, highlightAnnotations)
watch(() => props.markedRange, showRange)
watch(() => props.evaluationErrors, errors => {
  if (errors?.length) showTrack.value = true
  showErrors(errors)
})
watch([showRoads, showTrack, visibleOverlays], () => {
  if (roadInfo.value) closeRoad()
})
watch(showRoads, (value) => roadLayer.setVisible(value))
watch(() => showTrack.value && !props.route, value => {
  errorLayer.setVisible(value)
  trackLayer.setVisible(value)
  cursorLayer.setVisible(value)
  matchLayer.setVisible(value)
  matchLabels.setVisible(value)
})
watch(() => props.roads, (collection) => {
  roadSource.clear()
  if (collection) roadSource.addFeatures(reader.readFeatures(collection))
  if (props.annotating) highlightAnnotations()
}, { immediate: true })

onMounted(() => {
  map = new Map({
    target: target.value,
    layers: [backdrop, ...extraLayers.filter(item => item.area).map(item => item.layer),
      roadLayer, roadNames, ...extraLayers.filter(item => !item.area).map(item => item.layer),
      matchLayer, trackLayer, planned.layer, pickedLayer, rangeLayer, cursorLayer, matchLabels, errorLayer],
    view: new View({ center: fromLonLat(center), zoom: zoom, minZoom: 4, maxZoom: 19 }),
    controls: defaultControls({
      attributionOptions: { collapsible: false },
    }).extend([new ScaleLine()]),
  })
  map.on('moveend', syncExtent)
  map.on('singleclick', selectFeature)
  syncExtent()
  restoreBasemap()
})
onBeforeUnmount(() => {
  closeRoad()
  extraLayers.forEach(item => item.cancel())
  map?.setTarget(undefined)
})

function openDownload() {
  if (!downloadOpen.value || downloadPanel.value?.collapsed) toggleDownload()
}
defineExpose({ fitRoute: () => planned.fit(map), openDownload, appendTrack, clearTrack, fitTrack, showTrackPosition, showRoadMatch })
</script>

<style scoped>
.map-layers label { display: flex; align-items: center; gap: 7px; }
.map-legend i { display: inline-block; flex: 0 0 auto; width: 9px; height: 9px; border-radius: 50%; }
.map-shell {
  display: flex; flex-direction: column; min-width: 0; overflow: hidden; border-radius: var(--radius); border: 1px solid #b6c2cf;
  background: #edf2f6; isolation: isolate;
}
.map-frame { overflow: hidden; flex: 1; min-height: 0; position: relative; }
.map-frame :deep(.provider-frame) { position: absolute; inset: 0; width: 100%; height: 100%; border: 0; pointer-events: none; }
.map.picking { cursor: crosshair; }
.map { position: relative; height: 100%; }
.provider-active .map :deep(.ol-attribution) { top: 4px; bottom: auto; }
.provider-active .map :deep(.ol-scale-line) { bottom: 58px; }
.provider-active .map :deep(.ol-zoom) { bottom: 84px; }
.road-info {
  position: absolute; top: 10px; right: 10px; width: min(232px, calc(100% - 20px));
  max-height: calc(100% - 54px); overflow: auto; padding: 12px; background: var(--paper);
  border: 1px solid var(--line); border-top: 3px solid #1564cf; border-radius: 4px;
  box-shadow: 0 3px 14px #13294336; font-size: .83rem;
}
.road-info.left { left: 10px; right: auto; }
.road-info button { float: right; background: transparent; border: 0; color: var(--muted); font-size: 20px; line-height: 1; }
.road-info select { width: calc(100% - 32px); margin-bottom: 8px; font-size: .8rem; }
.road-info h3 { overflow-wrap: anywhere; }
.road-info dl { display: grid; grid-template-columns: auto 1fr; gap: 6px; margin: 10px 0 0; }
.road-info dt { color: var(--muted); }
.road-info dd { margin: 0; text-align: right; font-variant-numeric: tabular-nums; }
.map-top, .map-footer {
  display: flex; gap: 10px 16px; align-items: center; flex-wrap: wrap; padding: 8px 12px;
  background: #f9fafc;
}
.map-top {
  container-type: inline-size; display: grid; grid-template-columns: minmax(0, 1fr) 34px;
  gap: 8px; border-bottom: 1px solid var(--line);
}
.map-top .download-trigger[aria-expanded=true] { color: var(--accent); background: var(--tint); border-color: var(--accent); }
.map-top .map-icon { width: 34px; height: 34px; padding: 0; }
.map-layers {
  display: flex; align-items: center; gap: 8px; white-space: nowrap;
  overflow-x: auto; scrollbar-width: none; padding-block: 3px; margin-block: -3px;
}
.map-layers > * { flex: none; }
.map-layers .button { height: 34px; padding-block: 0; }
.map-hint {
  position: fixed; z-index: 20; pointer-events: none; transform: translateX(-50%);
  padding: 5px 9px; color: #fff; background: #263849; border-radius: 4px;
  font-size: .78rem; white-space: nowrap;
}
#map-layer-menu {
  position: fixed; inset: auto; margin: 0; box-sizing: border-box; width: min(270px, calc(100vw - 16px));
  padding: 6px; background: var(--paper); color: var(--ink); border: 1px solid var(--line);
  border-radius: 5px; box-shadow: 0 4px 16px #13294326; font-size: .85rem; white-space: normal; overflow: auto;
}
#map-layer-menu label { min-height: 34px; padding: 0 8px; cursor: pointer; border-radius: 3px; }
#map-layer-menu label:hover { background: var(--tint); }
#map-layer-menu small { display: block; color: var(--muted); padding: 0 8px 5px; }
.layer-switches:has(:popover-open) [popovertarget] { color: var(--accent); border-color: var(--accent); }
.layer-switches { display: flex; align-items: center; gap: 8px; }
@container (max-width: 690px) {
  .basemap-picker span { display: none; }
}
@container (max-width: 590px) {
  .map-layers, .layer-switches { gap: 5px; }
}

.map-footer { border-top: 1px solid var(--line); }
.map-legend { display: flex; align-items: center; gap: 8px 12px; flex-wrap: wrap; }
.map-top button { padding-inline: 8px; }
.map-layers .basemap-picker select { width: auto; height: 34px; padding: 3px 6px; }
.key-dialog {
  width: clamp(304px, 29%, 390px); max-width: calc(100vw - 24px); max-height: calc(100dvh - 24px);
  margin: auto; padding: 18px; border: 1px solid var(--line); border-radius: var(--radius);
  color: var(--ink); background: var(--paper); box-shadow: 0 8px 32px #13294333;
}
.key-dialog::backdrop { background: #14273d30; }
.key-dialog form { display: grid; gap: 14px; font-size: .85rem; }
.key-dialog header, .key-dialog footer { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.key-dialog header { justify-content: space-between; }
.key-dialog header a { color: var(--accent); }
.key-dialog small { line-height: 1.6; }
.key-dialog footer { justify-content: end; border-top: 1px solid var(--line); padding-top: 12px; }
.key-actions { display: flex; justify-content: space-between; gap: 8px; }
.key-actions button:last-child { color: #a13526; }
@media (max-width: 760px), (max-height: 490px) {
  .key-dialog { width: 370px; }
}
.map-legend { font-size: .75rem; }
.map-legend span { display: flex; gap: 5px; align-items: center; }
.map-legend .road-dot { background: #244f62; }
.map-legend .track-dot { background: #bf3b8b; }
.tile-warning { margin: 0; font-size: .75rem; }
.tile-warning { color: #6a481b; }
.map :deep(.ol-zoom) {
  top: auto; bottom: 72px; left: 12px; background: #f7f9fcb8;
}
.map :deep(.ol-zoom button) { width: 28px; height: 28px; background: #fffffff0; color: var(--accent); }
.map :deep(.ol-scale-line) {
  top: auto; bottom: 46px; left: 12px; background: #f4f8fbc9;
}
.map :deep(.ol-scale-line-inner) { border-color: #586f85; color: #243e56; }
.map :deep(.ol-attribution) { max-width: calc(100% - 16px); white-space: normal; }
.map :deep(.ol-attribution ul) { overflow-wrap: anywhere; }
.map-legend .road-dot, .map-legend .candidate-dot, .map-legend .match-dot {
  width: 16px; height: 4px; border-radius: 1px; border: none;
}
.map-legend .playback-dot { background: #f5ad30; }
.map-legend .candidate-dot { background: #ef475f; border: 1px solid #751a2b; }
.map-legend .search-ring-symbol { width: 11px; height: 11px; border: 2px dashed #1855a4; }
.map-legend .match-dot { background: #76f5b2; border: 1px solid #123933; }
.road-info details { margin-top: 10px; overflow-wrap: anywhere; }
.road-info summary { cursor: pointer; color: #1564cf; }
@media (max-width: 760px), (max-height: 490px) {
  .map-frame { flex: none; height: clamp(215px, calc(100dvh - 460px), 480px); }
}
@media (max-width: 440px) {
  .map-top, .map-footer { gap: 5px; padding: 7px; }
  .map-top > .button { min-height: 30px; font-size: .78rem; }
  .map-legend { gap: 5px 9px; }
}
.map-top button { display: flex; align-items: center; justify-content: center; gap: 6px; }
.map-top svg { flex: none; }
</style>
