<template>
  <button type="button" class="swatch" :aria-label="'修改' + item.name + '样式'" :aria-expanded="expanded"
    @click="$emit('toggle')">
    <i :class="style.kind" :style="{ color: style.color, borderStyle: style.dashed ? 'dashed' : 'solid' }"></i>
  </button>
  <section v-if="expanded" class="style-editor" :aria-label="item.name + '样式'">
    <label>{{ style.kind === 'area' ? '填充色' : '颜色' }}
      <input type="color" v-model="style.color" />
    </label>
    <template v-if="style.kind === 'area'">
      <label>透明度 <input type="range" v-model.number="style.transparency" min="0" max="100" />
        <output>{{ style.transparency }}%</output>
      </label>
      <label>边线色 <input type="color" v-model="style.border" /></label>
    </template>
    <label>{{ style.kind === 'point' ? '半径' : style.kind === 'area' ? '边宽' : '线宽' }}
      <input type="range" v-model.number="style.size" :min="style.kind === 'point' ? 2 : 1"
        :max="style.kind === 'point' ? 12 : 8" />
      <output>{{ style.size }} px</output>
    </label>
    <label v-if="style.kind === 'line'">线型
      <select v-model="style.dashed">
        <option :value="false">实线</option>
        <option :value="true">虚线</option>
      </select>
    </label>
    <button class="link-button" type="button" @click="Object.assign(style, defaultStyle(item))">恢复默认</button>
  </section>
</template>

<script setup>
import { defaultStyle } from '../map/osmFeatures.js'

const { item, expanded } = defineProps({ item: Object, expanded: Boolean })
const style = defineModel({ type: Object, required: true })
defineEmits(['toggle'])
</script>

<style scoped>
.swatch { display: grid; place-items: center; width: 32px; height: 28px; padding: 0; border: 0; border-radius: 3px; background: transparent; color: var(--accent); }
.swatch:hover, .swatch[aria-expanded=true] { background: var(--tint); }
.swatch i { width: 12px; height: 12px; border-width: 1px; }
.swatch .point { border-radius: 50%; background: currentColor; }
.swatch .line { width: 16px; height: 0; border-width: 2px 0 0; }
.swatch .area { background: color-mix(in srgb, currentColor 30%, transparent); }
.style-editor { grid-column: 1 / -1; padding: 8px 10px; border-radius: 4px; background: #f0f5fa; }
.style-editor label { display: flex; align-items: center; gap: 8px; font-size: .8rem; min-height: 32px; }
.style-editor input, .style-editor select { margin: 0 0 0 auto; min-height: 24px; height: 26px; padding: 1px; accent-color: var(--accent); }
.style-editor input[type=color] { width: 50px; cursor: pointer; }
.style-editor input[type=range] { flex: 1; }
.style-editor output { width: 38px; text-align: right; }
.style-editor select { width: 78px; }
.style-editor button { font-size: .76rem; }
</style>
