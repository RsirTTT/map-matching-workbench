const trackLimit = 20_000
const sizeLimit = 5 * 1024 * 1024
const decimal = /^[+-]?(?:\d+(?:\.\d*)?|\.\d+)$/
const isoTime = /^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(?:\.\d+)?(?:Z|[+-]\d{2}:\d{2})$/

function parsePoint(line) {
  const [lonText, latText, timestamp, ...extra] = line.split(',').map((value) => value.trim())
  if (!decimal.test(lonText) || !decimal.test(latText) || extra.length > 0) return null
  const lon = Number(lonText)
  const lat = Number(latText)
  if (Math.abs(lon) > 180 || Math.abs(lat) > 85.05112878) return null
  if (timestamp !== undefined && (!isoTime.test(timestamp) || Number.isNaN(Date.parse(timestamp)))) return null
  return { coordinate: [lon, lat], timestamp: timestamp ?? null }
}

export async function* trackBatches(file, signal, batchSize = 100) {
  if (file.size > sizeLimit) throw new Error('轨迹文件不能超过 5 MiB。')
  const reader = file.stream().pipeThrough(new TextDecoderStream('utf-8', { fatal: true })).getReader()
  let tail = ''
  let lineNumber = 0
  let inspectedHeader = false
  let pointCount = 0
  let batch = []

  function add(raw) {
    lineNumber += 1
    const line = raw.trim()
    if (line === '' || line.startsWith('#')) return
    if (!inspectedHeader) {
      inspectedHeader = true
      const header = line.replaceAll(' ', '').toLowerCase()
      if (header === 'lon,lat' || header === 'lon,lat,timestamp') return
    }
    const point = parsePoint(line)
    if (point && ++pointCount > trackLimit) throw new Error('单份轨迹最多读取 20,000 个有效点。')
    batch.push({ line: lineNumber, point })
  }

  try {
    while (!signal.aborted) {
      const { done, value } = await reader.read()
      if (done) break
      const lines = (tail + value).split('\n')
      tail = lines.pop()
      for (const line of lines) {
        if (signal.aborted) return
        add(line)
        if (batch.length >= batchSize) {
          yield batch
          batch = []
        }
      }
    }
    if (signal.aborted) return
    if (tail.length > 0) add(tail)
    if (batch.length > 0) yield batch
  } finally {
    await reader.cancel().catch(() => {})
    reader.releaseLock()
  }
}

export function matchingWindow(points, index, size = 4) {
  const window = []
  for (let i = index; i >= 0 && window.length < size; i--) {
    const { lon, lat, breakBefore } = points[i]
    window.unshift({ lon, lat })
    if (breakBefore) break
  }
  return window
}

export function* savedBatches(samples) {
  for (let start = 0; start < samples.length; start += 100) {
    const rows = []
    for (const sample of samples.slice(start, start + 100)) {
      if (sample.breakBefore) rows.push({ point: null })
      rows.push({ point: { coordinate: [sample.lon, sample.lat], timestamp: sample.timestamp } })
    }
    yield rows
  }
}
