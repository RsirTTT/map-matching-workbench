<template>
  <section class="annotation" aria-label="人工标注">
    <header>
      <h2>人工标注 · 第 {{ pointNo }} 点</h2>
      <button type="button" class="link-button" :disabled="saving" @click="exit">退出标注</button>
    </header>
    <AnnotationRange v-if="batch" ref="rangePanel" :track-id="trackId" :start="pointNo" :limit="limit"
      @selection="emit('selection', $event)" @range="emit('range', $event)"
      @saved="finishRange" @cancel="closeRange" />
    <template v-else>
      <p class="muted">点击地图上的路段选中，再点取消。路口可多选，最多 8 条。</p>
      <p v-if="loading" role="status">正在读取标注…</p>
      <p v-if="error" role="alert" class="error">{{ error }}</p>
      <button v-if="error" type="button" class="link-button" @click="reload">重新加载</button>
      <template v-if="record">
        <p class="state">{{ record.version ? '已标注 · ' + new Date(record.updatedAt).toLocaleString('zh-CN') : '未标注' }}
          <strong v-if="dirty"> · 未保存</strong>
        </p>
        <div class="quick-actions">
          <button class="button secondary" :disabled="dirty || saving || limit === pointNo" @click="startRange">区间标注</button>
          <button class="button secondary" :disabled="!canCopy" @click="copyPrevious"
            aria-keyshortcuts="C" title="复制上一点已确认的路段并自动前进">沿用上一点 · C</button>
        </div>
        <fieldset :disabled="saving">
          <legend>判断结果</legend>
          <div class="choices">
            <button v-for="(label, key) in labels" :key="key" type="button"
              class="button secondary" :aria-pressed="status === key" @click="choose(key)">{{ label }}</button>
          </div>
          <template v-if="status === 'confirmed'">
            <p v-if="!roads.length" class="muted">请在地图上选择实际经过的道路。</p>
            <button v-for="road in roads" :key="road.id" class="road" type="button" @click="toggleRoad(road)">
              <span>{{ road.name || '未命名道路' }} · #{{ road.id }}
                <small v-if="road.changed">路段几何已变化，请重新核对</small>
              </span>
              <span aria-hidden="true">×</span>
            </button>
            <p v-if="roads.length === 8" class="muted">已达上限，请先移除一条。</p>
          </template>
          <label>备注（可选）
            <textarea rows="3" maxlength="500" v-model="note" placeholder="例如：路口两段都可接受"></textarea>
          </label>
          <button type="button" class="button primary" :disabled="!valid" @click="save">
            {{ saving ? '保存中…' : pointNo === total ? '保存最后一点' : '保存并下一点' }}
          </button>
          <div class="links">
            <button type="button" class="link-button" :disabled="!dirty" @click="restore(record)">撤销修改</button>
            <button type="button" class="link-button" :disabled="dirty || !record.nextUnmarked"
              @click="emit('move', record.nextUnmarked - 1)">下一处未标注</button>
          </div>
        </fieldset>
        <p v-if="message" role="status">{{ message }}</p>
      </template>
    </template>
  </section>
</template>

<script setup>
import { computed, onMounted, onScopeDispose, ref, watch } from 'vue'
import AnnotationRange from './AnnotationRange.vue'
import { lastContinuousPoint } from '../utils/annotation.js'
import { latestRequest } from '../api/http.js'
import { getAnnotation, saveAnnotation } from '../api/annotations.js'

const props = defineProps({ trackId: Number, pointNo: Number, total: Number, samples: Array })
const emit = defineEmits(['move', 'exit', 'selection', 'lock', 'range'])
const labels = { confirmed: '确认路段', uncertain: '无法判断', missing: '路网缺失' }
const record = ref(null)
const roads = ref([])
const status = ref('confirmed')
const note = ref('')
const loading = ref(false)
const saving = ref(false)
const message = ref('')
const error = ref('')
const request = latestRequest()
const batch = ref(false)
const rangePanel = ref(null)
const limit = computed(() => lastContinuousPoint(props.samples, props.pointNo))
const valid = computed(() => status.value !== 'confirmed' || roads.value.length > 0)
const dirty = computed(() => {
  const saved = record.value
  if (!saved) return false
  return (saved.version ? saved.status : 'confirmed') !== status.value ||
    (saved.version ? saved.note : '') !== note.value ||
    saved.roads.length !== roads.value.length ||
    roads.value.some(road => !saved.roads.some(item => item.id === road.id))
})

watch(roads, value => emit('selection', value.map(road => road.id)))
watch(() => batch.value || saving.value || dirty.value, locked => emit('lock', locked))

function restore(value) {
  record.value = value
  status.value = value.version ? value.status : 'confirmed'
  note.value = value.version ? value.note : ''
  roads.value = value.roads
}

async function load() {
  const signal = request.start()
  loading.value = true
  record.value = null
  roads.value = []
  error.value = ''
  try {
    const data = await getAnnotation(props.trackId, props.pointNo, signal)
    if (!signal.aborted) restore(data)
  } catch (e) {
    if (!signal.aborted) error.value = e.message
  } finally {
    if (!signal.aborted) loading.value = false
  }
}

function choose(key) {
  status.value = key
  if (key !== 'confirmed') roads.value = []
}

function startRange() {
  message.value = ''
  batch.value = true
  emit('selection', [])
}

function closeRange() {
  batch.value = false
  emit('range', null)
  emit('selection', roads.value.map(road => road.id))
}

function finishRange(end, result) {
  closeRange()
  message.value = '已新增 ' + result.inserted + ' 点，跳过 ' + result.skipped + ' 点'
  const next = Math.min(end, props.total - 1)
  if (next === props.pointNo - 1) load()
  else emit('move', next)
}

const canCopy = computed(() => !batch.value && !saving.value && !dirty.value && record.value?.version === 0 &&
  props.pointNo > 1 && !props.samples[props.pointNo - 1].breakBefore)

async function copyPrevious() {
  if (!canCopy.value) return
  saving.value = true
  error.value = ''
  try {
    const previous = await getAnnotation(props.trackId, props.pointNo - 1)
    if (previous.status !== 'confirmed' || previous.roads.some(road => road.changed)) {
      error.value = '上一点没有已确认的有效路段，请手动选择。'
      return
    }
    await persist('confirmed', '', previous.roads)
  } catch (e) {
    error.value = e.message
  } finally {
    saving.value = false
  }
}

function shortcut(event) {
  if (event.repeat || event.isComposing || event.ctrlKey || event.altKey || event.metaKey || event.shiftKey ||
      event.target.closest('input, textarea, select, [contenteditable], dialog') || document.querySelector('dialog[open]')) return
  if (event.code === 'KeyC' && canCopy.value) {
    event.preventDefault()
    copyPrevious()
  }
}
onMounted(() => window.addEventListener('keydown', shortcut))
onScopeDispose(() => window.removeEventListener('keydown', shortcut))

function toggleRoad(road) {
  if (batch.value) return rangePanel.value?.select(road)
  if (!record.value || saving.value) return
  const selected = roads.value.some(item => item.id === road.id)
  if (!selected && roads.value.length >= 8) return
  status.value = 'confirmed'
  roads.value = selected ? roads.value.filter(item => item.id !== road.id) : [...roads.value, road]
}

async function save() {
  if (saving.value || !valid.value) return
  saving.value = true
  error.value = ''
  message.value = ''
  try {
    await persist(status.value, note.value, roads.value)
  } catch (e) {
    error.value = e.message
  } finally {
    saving.value = false
  }
}

async function persist(status, note, selected) {
  const result = await saveAnnotation(props.trackId, props.pointNo, {
    status, note, version: record.value.version,
    roadIds: selected.map(road => road.id),
  })
  restore(result)
  message.value = '已保存第 ' + props.pointNo + ' 点'
  if (props.pointNo < props.total) emit('move', props.pointNo)
}

function discard() {
  return !dirty.value || window.confirm('放弃当前点未保存的标注？')
}
function exit() {
  if (batch.value && !rangePanel.value?.canDiscard()) return
  if (!saving.value && discard()) emit('exit')
}
function reload() {
  if (discard()) load()
}

watch(() => [props.trackId, props.pointNo], load, { immediate: true })
onScopeDispose(() => request.cancel())
defineExpose({ toggleRoad, exit })
</script>

<style scoped>
.annotation, fieldset { display: grid; gap: 12px; min-width: 0; }
header, .links, .road { display: flex; align-items: center; justify-content: space-between; gap: 6px; }
fieldset { padding: 0; margin: 0; border: 0; }
legend { margin-bottom: 8px; font-weight: 600; }
.choices { display: grid; grid-template-columns: repeat(3, 1fr); gap: 5px; }
.choices button { font-size: .85rem; padding-inline: 2px; }
.choices button[aria-pressed="true"], .road { background: #edf5ff; color: #1456a0; border: 1px solid #73a9db; }
.road { padding: 9px; text-align: left; overflow-wrap: anywhere; }
.road small { display: block; color: #984000; }
textarea { padding: 8px; resize: vertical; font: inherit; border: 1px solid var(--line); }
.quick-actions { display: grid; grid-template-columns: 1fr 1.2fr; gap: 6px; }
.quick-actions button { padding-inline: 3px; }
.state { font-size: .85rem; }
</style>
