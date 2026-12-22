// 点号从 1 开始。新段首点的 breakBefore 不影响本段的选择。
export function lastContinuousPoint(samples, start) {
  const limit = Math.min(samples.length, start + 499)
  let end = start
  while (end < limit && !samples[end].breakBefore) end++
  return end
}
