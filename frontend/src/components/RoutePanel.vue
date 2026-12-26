<template>
  <section class="route-panel" aria-label="驾车路线规划">
    <header><h2>驾车 · 路线规划</h2><button type="button" class="link-button" @click="planner.clear">清空</button></header>
    <div class="endpoints">
      <button v-for="key in ['start', 'end']" :key="key" type="button" class="endpoint"
        :aria-pressed="route.picking === key" @click="route.picking = route.picking === key ? null : key">
        <strong>{{ key === 'start' ? '起点' : '终点' }}</strong>
        <span v-if="route[key]">{{ route[key].lon.toFixed(6) }}, {{ route[key].lat.toFixed(6) }}</span>
        <span v-else>{{ route.picking === key ? '请在地图上点击' : '选择位置' }}</span>
      </button>
      <button type="button" class="button secondary swap" :disabled="!ready" aria-label="交换起终点"
        title="交换起终点" @click="planner.swap">⇅</button>
    </div>
    <div class="settings">
      <label>规划算法
        <select v-model="route.algorithm" @change="planner.invalidate">
          <option value="DIJKSTRA">Dijkstra</option>
          <option value="ASTAR">A*（直线距离）</option>
          <option value="BI_DIJKSTRA">双向 Dijkstra</option>
          <option value="BI_ASTAR">双向 A*</option>
        </select>
      </label>
      <label>方案上限
        <select v-model="route.maxRoutes" @change="planner.invalidate">
          <option v-for="n in 3" :key="n" :value="n">最多 {{ n }} 条</option>
        </select>
      </label>
      <label v-if="route.maxRoutes > 1" class="strategy">备选策略
        <select v-model="route.strategy" @change="planner.invalidate">
          <option value="PENALTY">重复路段惩罚</option>
          <option value="YEN">Yen · 无环备选</option>
        </select>
      </label>
    </div>
    <button type="button" class="button primary plan" :disabled="!ready || route.busy" @click="planner.plan">
      {{ route.busy ? '规划中…' : '开始规划' }}
    </button>
    <p v-if="route.error" class="error" role="alert">{{ route.error }}</p>
    <button v-if="route.error" type="button" class="link-button" @click="$emit('download')">下载周边路网</button>
    <template v-if="route.result">
      <div class="choices" aria-label="路线方案" role="group">
        <button v-for="(option,index) in route.options" :key="index" class="button secondary"
          type="button" :aria-pressed="route.selected === index" @click="route.selected = index">
          {{ index === 0 ? '最短' : '方案 ' + (index + 1) }}
          <small>{{ (option.meters / 1000).toFixed(3) }} 公里</small>
        </button>
      </div>
      <div class="stats" aria-label="本次搜索统计">
        <span>搜索耗时<strong>{{ route.result.searchMillis.toFixed(2) }} ms</strong></span>
        <span>展开节点<strong>{{ route.result.expandedNodes }}</strong></span>
        <span>展开次数<strong>{{ route.result.expandedStates }}</strong></span>
      </div>
      <p v-if="route.result.truncated">备选搜索已达计算上限，仅展示已确认的路线。</p>
      <p v-if="route.options.length < route.maxRoutes">本次找到 {{ route.options.length }} 条不同路线。</p>
      <h3>途经道路 · {{ route.result.legs.length }} 段</h3>
      <p>吸附偏移　起点 {{ route.result.start.offsetMeters.toFixed(1) }} 米 · 终点 {{ route.result.end.offsetMeters.toFixed(1) }} 米</p>
      <ol>
        <li v-for="(leg,i) in route.result.legs" :key="i">
          <span>{{ leg.name || '未命名道路' }}<small>OSM {{ leg.roadId }}</small></span>
          <span>{{ leg.meters.toFixed(0) }} 米</span>
        </li>
      </ol>
      <p>搜索范围内读取 {{ route.result.appliedRules }} 条可用转向规则，跳过 {{ route.result.unsupportedRules }} 条复杂规则。</p>
    </template>
    <p v-else>依次点选起点、终点。选中上方位置框后可重新取点。请先下载覆盖起终点及周边的道路、转向限制。</p>
    <p class="note">基于已下载的 OSM 路网规划。支持单行与常见节点转向限制，未覆盖全部通行规则，仅供调试。</p>
  </section>
</template>

<script setup>
import { computed } from 'vue'

const { planner } = defineProps({ planner: { type: Object, required: true } })
defineEmits(['download'])
const route = planner.route
const ready = computed(() => route.start && route.end)
</script>

<style scoped>
.route-panel { font-size: .86rem; }
header, li { display: flex; align-items: center; justify-content: space-between; gap: 8px; }
.endpoints { display: grid; grid-template-columns: minmax(0,1fr) auto; gap: 8px; margin: 14px 0; }
.endpoint { display: flex; flex-wrap: wrap; align-items: center; gap: 6px; padding: 10px; font-size: .8rem; font-variant-numeric: tabular-nums; border: 1px solid var(--line); border-radius: 4px; background: white; color: var(--ink); }
.endpoint[aria-pressed=true] { border-color: var(--accent); background: var(--tint); }
.endpoint strong { color: #08765c; }
.endpoint:nth-child(2) strong { color: #b63732; }
.swap { grid-area: 1 / 2 / 3; align-self: center; font-size: 1.2rem; }
.settings { display: grid; grid-template-columns: 3fr 2fr; gap: 8px; margin-bottom: 12px; }
.strategy { grid-column: 1 / -1; }
.stats { display: grid; grid-template-columns: repeat(3, 1fr); gap: 4px; margin-top: 12px; text-align: center; color: var(--muted); font-size: .77rem; }
.stats strong { display: block; margin-top: 4px; color: var(--ink); font-variant-numeric: tabular-nums; }
.choices { display: flex; gap: 6px; margin-top: 12px; }
.choices button { flex: 1; padding: 8px 2px; font-variant-numeric: tabular-nums; }
.choices button[aria-pressed=true] { background: var(--tint); border-color: var(--accent); }
.plan { width: 100%; }
h3 { margin-top: 20px; }
p { color: var(--muted); }
p.error { color: #842d25; }
li { border-top: 1px solid var(--line); padding: 9px 0; }
li span:first-child { overflow-wrap: anywhere; }
li span:last-child { white-space: nowrap; }
small { display: block; margin-top: 3px; }
.note { padding: 10px; background: #f3f6fa; font-size: .78rem; }
</style>
