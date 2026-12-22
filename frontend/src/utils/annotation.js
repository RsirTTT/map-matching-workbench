// 点号从 1 开始。新段首点的 breakBefore 不影响本段的选择。
export function lastContinuousPoint(samples, start) {
  const limit = Math.min(samples.length, start + 499)
  let end = start
  while (end < limit && !samples[end].breakBefore) end++
  return end
}

// 旧记录可能有多条路段，必须由用户明确选定，不能默认取第一条。
export function toggleAnnotationRoad(roads, road) {
  return roads.length === 1 && roads[0].id === road.id ? [] : [road]
}

export function canReuseAnnotation(previous) {
  return previous.status === 'confirmed' && previous.roads.length === 1 && !previous.roads[0].changed
}
