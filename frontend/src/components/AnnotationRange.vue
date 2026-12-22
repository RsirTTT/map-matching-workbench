<template>
  <fieldset :disabled="saving">
    <legend>区间标注 · 第 {{ bounds.min }}–{{ bounds.max }} 点可选</legend>
    <div class="points">
      <label>起点<input id="range-start" type="number" :min="bounds.min" :max="bounds.max" v-model.number="start" /></label>
      <span>{{ valid ? '共 ' + (end - start + 1) + ' 点' : '—' }}</span>
      <label>终点<input id="range-end" type="number" :min="bounds.min" :max="bounds.max" v-model.number="end" /></label>
    </div>
    <div v-if="valid && bounds.min < bounds.max" class="slider" @pointermove="move" @lostpointercapture="drag = null">
      <div ref="scale" class="scale">
        <div class="selection" :style="{ left: position(start), right: 'calc(100% - ' + position(end) + ')' }">
          <button type="button" class="handle left" aria-label="调整起点" @pointerdown="begin($event, 'start')"
            @keydown="step($event, 'start')"></button>
          <button type="button" class="band" aria-label="平移选中区间" @pointerdown="begin($event, 'band')"
            @keydown="step($event, 'band')"></button>
          <button type="button" class="handle right" aria-label="调整终点" @pointerdown="begin($event, 'end')"
            @keydown="step($event, 'end')"></button>
        </div>
      </div>
    </div>
    <p v-if="!valid" class="error">请输入段内整数，起点不能晚于终点，最多 {{ MAX_RANGE }} 点。</p>
    <template v-else>
      <small>拖动两端调整范围，拖动中间平移。请在地图上选择一条共同路段。</small>
      <p v-if="preview" class="summary">新增 {{ count }} 点 · 跳过已标 {{ preview.skipped }} 点</p>
      <p v-else-if="!error" class="muted">正在核对已有标注…</p>
    </template>
    <button v-if="road" type="button" class="button secondary" @click="select(road)">
      {{ road.name || '未命名道路' }} · #{{ road.id }} ×
    </button>
    <label>区间备注（可选）<textarea v-model="note" rows="2" maxlength="500"></textarea></label>
    <p v-if="error" role="alert" class="error">{{ error }}</p>
    <button v-if="error && valid" type="button" class="link-button" @click="refresh">重试预览</button>
    <button type="button" class="button primary" :disabled="!road || !count || saving" @click="submit">
      {{ saving ? '保存中…' : count ? '批量保存 ' + count + ' 点' : '批量保存' }}
    </button>
    <button type="button" class="link-button" @click="cancel">返回单点标注</button>
  </fieldset>
</template>

<script setup>
import { computed, onScopeDispose, ref, watch } from 'vue'
import { previewRange, saveRange } from '../api/annotations.js'
import { latestRequest } from '../api/http.js'
import { dragRange, MAX_RANGE } from '../utils/annotation.js'

const props = defineProps({ trackId: Number, initial: Number, bounds: Object })
const emit = defineEmits(['selection', 'range', 'saved', 'cancel'])
const start = ref(props.initial)
const end = ref(Math.min(props.initial + 9, props.bounds.max))
const road = ref(null)
const note = ref('')
const preview = ref(null)
const saving = ref(false)
const error = ref('')
const request = latestRequest()
const valid = computed(() => Number.isInteger(start.value) && Number.isInteger(end.value) &&
  start.value >= props.bounds.min && end.value <= props.bounds.max &&
  start.value <= end.value && end.value - start.value < MAX_RANGE)
const scale = ref(null)
let drag = null

function position(point) {
  const { min, max } = props.bounds
  return (point - min) / (max - min) * 100 + '%'
}

function begin(event, part) {
  if (saving.value || event.button !== 0 || !event.isPrimary) return
  event.currentTarget.setPointerCapture(event.pointerId)
  drag = { id: event.pointerId, x: event.clientX, part, start: start.value, end: end.value }
}

function move(event) {
  if (!drag || drag.id !== event.pointerId || saving.value) return
  const delta = Math.round((event.clientX - drag.x) * (props.bounds.max - props.bounds.min) / scale.value.clientWidth)
  const next = dragRange(drag.start, drag.end, drag.part, delta, props.bounds)
  start.value = next[0]
  end.value = next[1]
}

function step(event, part) {
  if (event.key !== 'ArrowLeft' && event.key !== 'ArrowRight') return
  event.preventDefault()
  const delta = event.key === 'ArrowRight' ? 1 : -1
  const next = dragRange(start.value, end.value, part, delta, props.bounds)
  start.value = next[0]
  end.value = next[1]
}

const count = computed(() => preview.value && preview.value.total - preview.value.skipped)
let timer

function refresh() {
  clearTimeout(timer)
  const signal = request.start()
  preview.value = null
  error.value = ''
  emit('range', valid.value ? [start.value, end.value] : null)
  if (!valid.value) return
  timer = setTimeout(async () => {
    try {
      const result = await previewRange(props.trackId, start.value, end.value, signal)
      if (!signal.aborted) preview.value = result
    } catch (e) {
      if (!signal.aborted) error.value = e.message
    }
  }, 150)
}

function select(value) {
  if (saving.value) return
  road.value = road.value?.id === value.id ? null : value
  emit('selection', road.value ? [road.value.id] : [])
}

async function submit() {
  if (!valid.value || !road.value || !count.value || saving.value) return
  saving.value = true
  error.value = ''
  try {
    const result = await saveRange(props.trackId, start.value, end.value, road.value.id, note.value)
    emit('saved', end.value, result)
  } catch (e) {
    error.value = e.message
  } finally {
    saving.value = false
  }
}

function canDiscard() {
  return !saving.value && ((!road.value && !note.value) || window.confirm('放弃未保存的区间标注？'))
}
function cancel() {
  if (canDiscard()) emit('cancel')
}

watch([start, end], refresh, { immediate: true })
onScopeDispose(() => {
  clearTimeout(timer)
  request.cancel()
})
defineExpose({ select, canDiscard })
</script>

<style scoped>
fieldset { display: grid; gap: 12px; min-width: 0; margin: 0; padding: 0; border: 0; }
legend { margin-bottom: 10px; font-weight: 600; }
p { margin: 0; }
.points { display: grid; grid-template-columns: 1fr auto 1fr; gap: 10px; align-items: end; }
.points span { line-height: 34px; font-size: .85rem; white-space: nowrap; }
.slider { display: grid; align-items: center; height: 20px; background: linear-gradient(var(--line), var(--line)) center / 100% 3px no-repeat; }
.scale { position: relative; margin: 0 40px; }
/* 预留两端各 24px 和中间 32px，选区只有一个点时三个拖动位置也不重叠。 */
.selection { position: absolute; transform: translateY(-50%); display: flex; margin-inline: -40px; touch-action: none; user-select: none; }
.selection::before { content: ""; position: absolute; inset: 14.5px 12px; border-radius: 2px; background: var(--accent); pointer-events: none; }
.selection button { position: relative; height: 32px; border: none; padding: 0; background: transparent; touch-action: none; }
.handle { flex: 0 0 24px; cursor: ew-resize; }
.handle::before { content: ""; position: absolute; inset: 8px 7px; border: 2px solid var(--accent); border-radius: 4px; background: white; }
.handle:hover::before, .handle:active::before { background: var(--tint); }
.band { flex: 1; cursor: grab; }
.band:active { cursor: grabbing; }
.selection button:focus-visible { z-index: 1; }
input { min-width: 0; width: 100%; }
.summary { font-weight: 600; color: #00685f; }
textarea { font: inherit; padding: 8px; resize: vertical; border: 1px solid var(--line); }
</style>
