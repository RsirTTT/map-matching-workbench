<template>
  <section class="evaluation" aria-label="匹配评估">
    <div v-if="progress" class="line">
      <span role="status">{{ progress }}</span>
      <button class="link-button" @click="$emit('clear')">取消评估</button>
    </div>
    <div v-else class="line">
      <strong v-if="report?.total" role="status">准确率 {{ (100 * report.correct / report.total).toFixed(1) }}%</strong>
      <button :class="report ? 'link-button' : 'button secondary'" @click="$emit('run')">{{ report ? '重新评估' : '评估匹配准确率' }}</button>
      <button v-if="report" class="link-button" @click="$emit('clear')">清除结果</button>
      <span v-else class="muted">使用已应用参数</span>
    </div>
    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <template v-if="report">
      <p v-if="!report.total" role="status">暂无有效标注，请先为轨迹点确认路段。</p>
      <template v-else>
        <div class="line counts">
          <span>正确 {{ report.correct }} / {{ report.total }}</span>
          <span><b class="wrong">×</b> 错配 {{ report.errors.length - report.missed }}</span>
          <span><b class="missed">?</b> 未匹配 {{ report.missed }}</span>
        </div>
        <div v-if="report.errors.length" class="line">
          <button class="link-button" @click="jump(-1)">上一处错误</button>
          <button class="link-button" @click="jump(1)">下一处错误</button>
        </div>
        <p v-if="current">第 {{ current.pointNo }} 点 · 人工 #{{ current.expected }} · 算法 {{ current.actual === null ? '未匹配' : '#' + current.actual }}</p>
      </template>
      <details>
        <summary>统计说明 · 待复核 {{ report.review }} 点</summary>
        <small>仅统计确认单条路段且几何未变的点，未匹配计错。</small>
      </details>
    </template>
  </section>
</template>

<script setup>
import { computed } from 'vue'

const props = defineProps({ report: Object, progress: String, error: String, pointNo: Number })
const emit = defineEmits(['clear', 'run', 'jump'])
const current = computed(() => props.report.errors.find(item => item.pointNo === props.pointNo))

function jump(direction) {
  const errors = props.report.errors
  const item = direction > 0
    ? errors.find(e => e.pointNo > props.pointNo) ?? errors[0]
    : errors.findLast(e => e.pointNo < props.pointNo) ?? errors.at(-1)
  emit('jump', item.pointNo - 1)
}
</script>

<style scoped>
.evaluation { flex: none; display: grid; gap: 5px; padding: 8px 0; border-bottom: 1px solid var(--line); font-size: .86rem; font-variant-numeric: tabular-nums; }
.line { display: flex; align-items: center; justify-content: space-between; gap: 6px; flex-wrap: wrap; }
.counts { background: #f2f6fa; padding: 6px; font-size: .81rem; }
.link-button { padding: 4px 0; font-size: .82rem; }
summary { cursor: pointer; font-size: .77rem; color: var(--muted); }
p { margin: 0; overflow-wrap: anywhere; }
strong { color: var(--accent); font-size: 1rem; }
small { color: var(--muted); }
b { display: inline-grid; place-items: center; width: 18px; height: 18px; border-radius: 50%; color: white; }
.wrong { background: #c21433; }
.missed { background: #995000; }
</style>
