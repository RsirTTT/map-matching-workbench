import assert from 'node:assert/strict'
import test from 'node:test'
import { effectScope, ref } from 'vue'
import { useEvaluation } from '../src/composables/useEvaluation.js'
import { createTrackLayers } from '../src/map/createTrackLayers.js'
import { fromLonLat } from 'ol/proj.js'

const samples = [1, 2, 3, 4].map(lon => ({ lon, lat: 31, breakBefore: lon === 3 }))
const settings = { windowSize: 3, radiusMeters: 55, sigmaMeters: 7, betaMeters: 13 }

function setup(t, fetch) {
  const scope = effectScope()
  t.after(() => scope.stop())
  t.mock.method(globalThis, 'fetch', fetch)
  const track = ref(1)
  const applied = ref(settings)
  const evaluation = scope.run(() => useEvaluation(track, samples, applied))
  return { track, applied, ...evaluation }
}

test('按已应用参数逐点评估，跳过待复核，断点截断历史，未匹配计错', async t => {
  const matches = [10, 21, null]
  const requests = []
  const { run, report, applied } = setup(t, async (url, options) => {
    if (url === '/api/tracks/1/annotations/references') {
      return Response.json([10, null, 20, 30].map((roadId, i) => ({ pointNo: i + 1, roadId })))
    }
    assert.equal(url, '/api/roads/match')
    requests.push(JSON.parse(options.body))
    return Response.json({ roadId: matches.shift() })
  })
  await run()
  assert.deepEqual(requests.map(r => r.points.map(p => p.lon)), [[1], [3], [3, 4]])
  assert.deepEqual(requests[0], { points: [{ lon: 1, lat: 31 }], radiusMeters: 55, sigmaMeters: 7, betaMeters: 13 })
  assert.deepEqual(report.value, { total: 3, correct: 1, review: 1, missed: 1, errors: [
    { pointNo: 3, expected: 20, actual: 21 }, { pointNo: 4, expected: 30, actual: null },
  ] })
  const layers = createTrackLayers()
  layers.appendTrack(samples.map(p => ({ point: { coordinate: [p.lon, p.lat] } })))
  layers.showErrors(report.value.errors)
  const features = layers.errorLayer.getSource().getFeatures()
  assert.equal(features.length, 2)
  assert.deepEqual(features.find(f => f.get('missed')).getGeometry().getCoordinates(), fromLonLat([4, 31]))
  assert.equal(features.find(f => !f.get('missed')).get('index'), 2)
  applied.value = { ...settings, windowSize: 1 }
  assert.equal(report.value, null)
  layers.clearFeatures()
  assert.ok(layers.errorLayer.getSource().isEmpty())
})

test('无标注不请求匹配，切换轨迹丢弃迟到响应', async t => {
  let finish
  const { run, report, track } = setup(t, () => new Promise(resolve => { finish = resolve }))
  const empty = run()
  finish(Response.json([]))
  await empty
  assert.equal(report.value.total, 0)
  const late = run()
  track.value = 2
  finish(Response.json([]))
  await late
  assert.equal(report.value, null)
})

test('匹配失败时不把部分结果作为准确率', async t => {
  const responses = [[{ pointNo: 1, roadId: 1 }, { pointNo: 2, roadId: 1 }], { roadId: 1 }]
  const { run, report, error } = setup(t, async () => {
    if (!responses.length) throw new Error('中断')
    return Response.json(responses.shift())
  })
  await run()
  assert.equal(error.value, '中断')
  assert.equal(report.value, null)
})
