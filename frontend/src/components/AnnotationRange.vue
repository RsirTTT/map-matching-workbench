<template>
  <fieldset :disabled="saving">
    <legend>从第 {{ start }} 点开始</legend>
    <div class="end">
      <label for="range-end">终点</label>
      <input type="range" :min="start" :max="limit" v-model.number="end" aria-label="拖动调整终点" />
      <input id="range-end" type="number" :min="start" :max="limit" v-model.number="end" />
    </div>
    <p class="muted">青色点为选中区间，最远到第 {{ limit }} 点。点击地图选择一条共同路段。</p>
    <p v-if="!valid" class="error">请输入 {{ start }} 至 {{ limit }} 之间的整数。</p>
    <p v-else-if="preview" class="summary">共 {{ preview.total }} 点 · 新增 {{ count }} · 跳过已标 {{ preview.skipped }}</p>
    <p v-else-if="!error" class="muted">正在核对已有标注…</p>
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

const props = defineProps({ trackId: Number, start: Number, limit: Number })
const emit = defineEmits(['selection', 'range', 'saved', 'cancel'])
const end = ref(Math.min(props.start + 9, props.limit))
const road = ref(null)
const note = ref('')
const preview = ref(null)
const saving = ref(false)
const error = ref('')
const request = latestRequest()
const valid = computed(() => Number.isInteger(end.value) && end.value >= props.start && end.value <= props.limit)
const count = computed(() => preview.value && preview.value.total - preview.value.skipped)
let timer

function refresh() {
  clearTimeout(timer)
  const signal = request.start()
  preview.value = null
  error.value = ''
  emit('range', valid.value ? [props.start, end.value] : null)
  if (!valid.value) return
  timer = setTimeout(async () => {
    try {
      const result = await previewRange(props.trackId, props.start, end.value, signal)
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
  if (!road.value || !count.value || saving.value) return
  saving.value = true
  error.value = ''
  try {
    const result = await saveRange(props.trackId, props.start, end.value, road.value.id, note.value)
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

watch(end, refresh, { immediate: true, flush: 'sync' })
onScopeDispose(() => {
  clearTimeout(timer)
  request.cancel()
})
defineExpose({ select, canDiscard })
</script>

<style scoped>
fieldset { display: grid; gap: 12px; min-width: 0; margin: 0; padding: 0; border: 0; }
legend { margin-bottom: 10px; font-weight: 600; }
.end { display: grid; grid-template-columns: auto minmax(0, 1fr) 80px; align-items: center; gap: 8px; }
input { min-width: 0; width: 100%; }
.summary { font-weight: 600; color: #00685f; }
textarea { font: inherit; padding: 8px; resize: vertical; border: 1px solid var(--line); }
</style>
