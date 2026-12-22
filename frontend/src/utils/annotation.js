// 点号从 1 开始，断点属于下一段。可移动范围与单次保存长度分开计算。
export function continuousBounds(samples, pointNo) {
  let min = pointNo
  let max = pointNo
  while (min > 1 && !samples[min - 1].breakBefore) min--
  while (max < samples.length && !samples[max].breakBefore) max++
  return { min, max }
}

export const MAX_RANGE = 500

export function dragRange(start, end, part, delta, { min, max }) {
  const clamp = (n, low, high) => Math.max(low, Math.min(high, n))
  if (part === 'start') return [clamp(start + delta, Math.max(min, end - MAX_RANGE + 1), end), end]
  if (part === 'end') return [start, clamp(end + delta, start, Math.min(max, start + MAX_RANGE - 1))]
  const shift = clamp(delta, min - start, max - end)
  return [start + shift, end + shift]
}

// 旧记录可能有多条路段，必须由用户明确选定，不能默认取第一条。
export function toggleAnnotationRoad(roads, road) {
  return roads.length === 1 && roads[0].id === road.id ? [] : [road]
}

export function canReuseAnnotation(previous) {
  return previous.status === 'confirmed' && previous.roads.length === 1 && !previous.roads[0].changed
}
