<template>
  <div class="categories">
    <details v-for="group in groups" :key="group.title" :open="group.title.startsWith('线')">
      <summary>{{ group.title }}<span>{{ count(group) }} / {{ group.items.length }}</span></summary>
      <div class="choices">
        <label class="all">
          <input type="checkbox" :checked="count(group) === group.items.length"
            :indeterminate="count(group) > 0 && count(group) < group.items.length"
            @change="selectGroup(group, $event.target.checked)" />全选
        </label>
        <div v-for="item in group.items" :key="item.id">
          <label>
            <input type="checkbox" v-model="selected" :value="item.id" :disabled="lockedRoads && item.id === 'roads'" />
            {{ item.name }}<i :style="{ background: item.color }"></i>
          </label>
          <small v-if="warnings?.[item.id]" role="status">{{ warnings[item.id] }}</small>
        </div>
      </div>
    </details>
    <label>
      <input type="checkbox" v-model="selected" :value="restriction.id" />
      {{ restriction.name }}<i :style="{ background: restriction.color }"></i>
    </label>
    <small v-if="warnings?.restriction" role="status">{{ warnings.restriction }}</small>
  </div>
</template>

<script setup>
import { groups, restriction } from '../map/osmFeatures.js'

const selected = defineModel({ type: Array, required: true })
const { lockedRoads, warnings } = defineProps({ lockedRoads: Boolean, warnings: Object })

function count(group) {
  return group.items.filter(item => selected.value.includes(item.id)).length
}

function selectGroup(group, checked) {
  const ids = group.items.map(item => item.id).filter(id => !lockedRoads || id !== 'roads')
  const other = selected.value.filter(id => !ids.includes(id))
  selected.value = checked ? [...other, ...ids] : other
}
</script>

<style scoped>
.categories { width: 100%; min-width: 0; font-size: .83rem; }
summary, label { cursor: pointer; padding: 6px; border-radius: 3px; }
summary { color: var(--ink); font-weight: 600; }
summary span { float: right; font-size: .75rem; font-weight: 400; color: var(--muted); }
summary:hover, label:hover { background: var(--tint); }
.choices { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(120px, 100%), 1fr)); padding-left: 8px; }
.all { grid-column: 1 / -1; color: var(--accent); }
label { display: flex; align-items: center; gap: 6px; white-space: nowrap; }
label input { margin: 0; }
i { width: 8px; height: 8px; border-radius: 50%; margin-left: auto; }
small { display: block; white-space: normal; color: var(--muted); padding: 2px 6px; }
</style>
