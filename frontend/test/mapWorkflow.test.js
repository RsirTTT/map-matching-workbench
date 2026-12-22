import assert from 'node:assert/strict'
import test from 'node:test'
import { effectScope, ref } from 'vue'
import GeoJSON from 'ol/format/GeoJSON.js'
import { fromLonLat } from 'ol/proj.js'
import { createTrackLayers } from '../src/map/createTrackLayers.js'
import { usePlayback } from '../src/composables/usePlayback.js'
import { useTrackLibrary } from '../src/composables/useTrackLibrary.js'
import { useRoadViewport } from '../src/composables/useRoadViewport.js'

const samples = [
  { lon: 121.45, lat: 31.22, breakBefore: true },
  { lon: 121.46, lat: 31.22, breakBefore: false },
  { lon: 121.47, lat: 31.23, breakBefore: true },
]

function setup(t, create) {
  const scope = effectScope()
  t.after(() => scope.stop())
  return scope.run(create)
}

test('轨迹分段独立绘制，清空后不残留点和搜索圈', () => {
  const layers = createTrackLayers(new GeoJSON())
  layers.appendTrack(samples.flatMap(({ lon, lat, breakBefore }) => [
    ...(breakBefore ? [{ point: null }] : []), { point: { coordinate: [lon, lat] } },
  ]))
  const features = layers.trackLayer.getSource().getFeatures()
  assert.equal(features.filter(f => f.getGeometry().getType() === 'LineString').length, 2)
  assert.equal(layers.nearestIndex(fromLonLat([121.47, 31.23])), 2)
  layers.showRoadMatch({ searchArea: { center: samples[0], radiusMeters: 60 }, candidates: [] })
  assert.equal(layers.matchLayer.getSource().getFeatures().length, 1)
  layers.clearFeatures()
  assert.ok(layers.trackLayer.getSource().isEmpty())
  assert.ok(layers.matchLayer.getSource().isEmpty())
})

test('切换轨迹取消旧匹配，晚到的响应不再绘制', async t => {
  let finish
  let request
  t.mock.method(globalThis, 'fetch', (_, options) => {
    request = options
    return new Promise(resolve => { finish = resolve })
  })
  const results = []
  const map = ref({ showTrackPosition() {}, showRoadMatch: result => results.push(result) })
  const playback = setup(t, () => usePlayback({
    map, trackSamples: samples, pointCount: ref(3), canPlay: ref(true),
  }))
  const pending = playback.seek(2)
  assert.equal(JSON.parse(request.body).points.length, 1)
  playback.resetPlayback()
  assert.ok(request.signal.aborted)
  finish(Response.json({ roadId: 12 }))
  await pending
  assert.deepEqual(results, [])
  assert.equal(playback.currentPoint.value, 0)
  assert.equal(playback.match.value, null)
})

test('轨迹库按编号读取样例与导入记录，保留断点', async t => {
  const items = [{ id: 9, name: 'sample', simulationKey: 'demo' }, { id: 8, name: 'test.txt', simulationKey: null }]
  const urls = []
  t.mock.method(globalThis, 'fetch', async url => {
    urls.push(url)
    return Response.json(url === '/api/tracks' ? items : samples)
  })
  globalThis.requestAnimationFrame = callback => setImmediate(callback)
  t.after(() => { delete globalThis.requestAnimationFrame })
  const trackSamples = []
  const map = ref({ clearTrack() {}, appendTrack() {}, fitTrack() {} })
  const library = setup(t, () => useTrackLibrary({
    map, trackSamples, pointCount: ref(0), fileBusy: ref(false), resetPlayback() {},
  }))
  await library.loadHistory()
  await library.selectHistory(8)
  assert.deepEqual(urls, ['/api/tracks', '/api/tracks/9', '/api/tracks/8'])
  assert.deepEqual(trackSamples.map(p => p.breakBefore), [true, false, true])
  assert.equal(library.selectedTrack.value, 8)
  assert.equal(library.fileError.value, '')
})

test('视口按游标拼接道路分页', async t => {
  const urls = []
  t.mock.method(globalThis, 'fetch', async url => {
    urls.push(url)
    const id = urls.length
    return Response.json({ features: [{ id }], nextCursor: id === 1 ? 1 : null })
  })
  const viewport = setup(t, useRoadViewport)
  viewport.viewportChanged([121.45, 31.22, 121.48, 31.24])
  await viewport.loadRoads()
  assert.match(urls[1], /after=1/)
  assert.deepEqual(viewport.roadCollection.value.features, [{ id: 1 }, { id: 2 }])
})

test('空库只查询列表，不加载或写入示例轨迹', async t => {
  const urls = []
  t.mock.method(globalThis, 'fetch', async url => {
    urls.push(url)
    return Response.json([])
  })
  const library = setup(t, () => useTrackLibrary({
    map: ref(null), trackSamples: [], pointCount: ref(0), fileBusy: ref(false), resetPlayback() {},
  }))
  await library.loadHistory()
  assert.deepEqual(urls, ['/api/tracks'])
  assert.equal(library.selectedTrack.value, null)
  assert.equal(library.historyError.value, '')
})

test('标注时取消未完成的匹配，保留 GPS 游标，不显示算法推荐', async t => {
  let resolve
  t.mock.method(globalThis, 'fetch', () => new Promise(done => { resolve = done }))
  const results = []
  const positions = []
  const playback = setup(t, () => usePlayback({
    map: ref({ showRoadMatch: v => results.push(v), showTrackPosition: i => positions.push(i) }),
    trackSamples: samples, pointCount: ref(3), canPlay: ref(true),
  }))
  const pending = playback.seek(1)
  playback.inspectPoint(2)
  resolve(Response.json({ roadId: 99 }))
  await pending
  assert.equal(playback.currentPoint.value, 2)
  assert.equal(playback.playing.value, false)
  assert.deepEqual(positions, [1, 2])
  assert.deepEqual(results, [null])
})

test('区间两端可调，支持从段尾向前选，移动不越过断点或改变长度', async () => {
  const { continuousBounds, dragRange } = await import('../src/utils/annotation.js')
  assert.deepEqual(continuousBounds(samples, 2), { min: 1, max: 2 })
  assert.deepEqual(continuousBounds(samples, 3), { min: 3, max: 3 })
  const bounds = { min: 5, max: 610 }
  assert.deepEqual(dragRange(10, 20, 'start', -10, bounds), [5, 20])
  assert.deepEqual(dragRange(10, 20, 'end', -50, bounds), [10, 10])
  assert.deepEqual(dragRange(10, 20, 'end', 600, bounds), [10, 509])
  assert.deepEqual(dragRange(590, 610, 'start', -600, bounds), [111, 610])
  assert.deepEqual(dragRange(10, 20, 'band', -30, bounds), [5, 15])
  assert.deepEqual(dragRange(10, 20, 'band', 600, bounds), [600, 610])
})

test('地图高亮含两个端点，清除后不留标记', () => {
  const layers = createTrackLayers(new GeoJSON())
  layers.appendTrack(samples.map(({ lon, lat }) => ({ point: { coordinate: [lon, lat] } })))
  layers.showRange([1, 2])
  const source = layers.rangeLayer.getSource()
  assert.equal(source.getFeatures().length, 2)
  layers.showRange(null)
  assert.ok(source.isEmpty())
})

test('单点路段可替换、取消，旧多选必须明确选定且不可沿用', async () => {
  const { toggleAnnotationRoad, canReuseAnnotation } = await import('../src/utils/annotation.js')
  const a = { id: 1, changed: false }
  const b = { id: 2, changed: false }
  assert.deepEqual(toggleAnnotationRoad([], a), [a])
  assert.deepEqual(toggleAnnotationRoad([a], b), [b])
  assert.deepEqual(toggleAnnotationRoad([b], { ...b }), [])
  assert.deepEqual(toggleAnnotationRoad([a, b], a), [a])
  const confirmed = { status: 'confirmed', roads: [a] }
  assert.equal(canReuseAnnotation(confirmed), true)
  assert.equal(canReuseAnnotation({ ...confirmed, roads: [a, b] }), false)
  assert.equal(canReuseAnnotation({ ...confirmed, roads: [{ ...a, changed: true }] }), false)
  assert.equal(canReuseAnnotation({ status: 'uncertain', roads: [] }), false)
})
