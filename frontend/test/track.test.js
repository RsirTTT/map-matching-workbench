import test from 'node:test'
import assert from 'node:assert/strict'
import { trackBatches } from '../src/utils/track.js'

async function collect(blob, batchSize = 100) {
  const batches = []
  for await (const rows of trackBatches(blob, new AbortController().signal, batchSize)) batches.push(rows)
  return batches
}

test('GPS import preserves row order and physical error line numbers', async () => {
  const input = new Blob(['# test\r\nlon,lat,timestamp\r\n121.48,31.22,2026-12-20T02:00:00Z\r\n',
    '121.49,91\r\n121.50,31.23'])
  const batches = await collect(input, 2)
  assert.deepEqual(batches.map((batch) => batch.length), [2, 1])
  assert.deepEqual(batches.flat(), [
    { line: 3, point: { coordinate: [121.48, 31.22], timestamp: '2026-12-20T02:00:00Z' } },
    { line: 4, point: null },
    { line: 5, point: { coordinate: [121.50, 31.23], timestamp: null } },
  ])
})

test('GPS import handles a line spanning multiple input chunks', async () => {
  const encoder = new TextEncoder()
  const stream = () => new ReadableStream({
    start(controller) {
      controller.enqueue(encoder.encode('lon,lat\n121.'))
      controller.enqueue(encoder.encode('48,31.22\n'))
      controller.close()
    },
  })
  const [[row]] = await collect({ size: 22, stream })
  assert.deepEqual(row, { line: 2, point: { coordinate: [121.48, 31.22], timestamp: null } })
})

test('GPS import rejects oversized files before opening the stream', async () => {
  await assert.rejects(collect({ size: 5 * 1024 * 1024 + 1 }), /5 MiB/)
})

test('matching sends only the current point and up to three predecessors within the same segment', async () => {
  const { matchingWindow } = await import('../src/utils/track.js')
  const points = Array.from({ length: 7 }, (_, i) => ({ lon: i, lat: 31, breakBefore: i === 4 }))
  assert.deepEqual(matchingWindow(points, 0).map((p) => p.lon), [0])
  assert.deepEqual(matchingWindow(points, 3).map((p) => p.lon), [0, 1, 2, 3])
  assert.deepEqual(matchingWindow(points, 5).map((p) => p.lon), [4, 5])
  assert.deepEqual(matchingWindow(points.map((p) => ({ ...p, breakBefore: false })), 5).map((p) => p.lon), [2, 3, 4, 5])
  assert.deepEqual(matchingWindow(points, 3, 1).map((p) => p.lon), [3])
  assert.deepEqual(matchingWindow(points, 5, 8).map((p) => p.lon), [4, 5])
  assert.deepEqual(matchingWindow(points.map((p) => ({ ...p, breakBefore: false })), 5, 8).map((p) => p.lon),
    [0, 1, 2, 3, 4, 5])
})

test('history restores gaps at batch boundaries without reporting bad lines', async () => {
  const { savedBatches } = await import('../src/utils/track.js')
  const samples = Array.from({ length: 101 }, (_, i) =>
    ({ lon: i, lat: 31, breakBefore: i === 0 || i === 100, timestamp: null }))
  const batches = [...savedBatches(samples)]
  assert.equal(batches.length, 2)
  assert.deepEqual(batches[1], [{ point: null }, { point: { coordinate: [100, 31], timestamp: null } }])
})
