export function validExtent([w, s, e, n]) {
  return e > w && n > s && e - w <= 0.35 && n - s <= 0.35
}

const candidatePercent = new Intl.NumberFormat('zh-CN', { style: 'percent', maximumFractionDigits: 1 })

export function formatCandidateProbability(probability) {
  return candidatePercent.format(probability)
}

export function downloadableExtent(bounds) {
  const [w, s, e, n] = bounds
  return validExtent(bounds) && w >= -180 && e <= 180 && s >= -85.05112878 && n <= 85.05112878
    && e - w <= 0.08000001 && n - s <= 0.08000001
}

export function downloadProgress({ phase, bytes, total, roads }) {
  if (phase === 'writing') return { label: '正在写入 ' + roads + ' 条道路' }
  if (phase === 'validating') return { label: '正在校验道路与节点' }
  if (phase !== 'receiving') return { label: '正在等待 Overpass 响应' }
  const size = n => n < 1024 ? n + ' B' : n < 1048576 ? (n / 1024).toFixed(1) + ' KiB' : (n / 1048576).toFixed(2) + ' MiB'
  const label = '已接收 ' + size(bytes)
  if (total <= 0) return { label }
  const percent = Math.floor(100 * bytes / total)
  return { label: label + ' / ' + size(total) + ' · ' + percent + '%', percent }
}
