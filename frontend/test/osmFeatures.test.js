import assert from 'node:assert/strict'
import test from 'node:test'
import GeoJSON from 'ol/format/GeoJSON.js'
import { createOverlay, overlays } from '../src/map/osmFeatures.js'
import { downloadRoads } from '../src/api/roads.js'

test('分类下载沿用范围，图层可独立关闭，旧响应不会恢复已关闭的图层', async t => {
  const bounds = [121,31,121.01,31.02]
  const calls = []
  let release
  t.mock.method(globalThis, 'fetch', async (path, options) => {
    const url = new URL(path, 'http://localhost')
    calls.push(url)
    if (options.method === 'POST') return Response.json({})
    if (url.searchParams.get('category') === 'traffic') await new Promise(resolve => { release = resolve })
    return Response.json({ type: 'FeatureCollection', truncated: false, features: [{
      type: 'Feature', id: 'node/1', properties: { tags: { amenity: 'fuel' } },
      geometry: { type: 'Point', coordinates: [121.004,31.01] },
    }] })
  })
  await downloadRoads('task','asia',bounds,'service')
  assert.equal(calls[0].searchParams.get('category'), 'service')
  assert.equal(calls[0].searchParams.get('bbox'), bounds.join(','))
  const reader = new GeoJSON({ featureProjection: 'EPSG:3857' })
  const [traffic, service] = overlays.map(item => createOverlay(item, reader, message => assert.equal(message, '')))
  const pending = traffic.update(bounds, true)
  await service.update(bounds, true)
  await traffic.update(bounds, false)
  release()
  await pending
  assert.equal(traffic.layer.getVisible(), false)
  assert.equal(traffic.layer.getSource().getFeatures().length, 0)
  const point = service.layer.getSource().getFeatures()[0]
  assert.ok(point.getGeometry().getCoordinates()[0] > 10000000)
  assert.equal(service.layer.getStyleFunction()(point, 1).getText().getText(), '加油站')
  await service.update(bounds, true)
  assert.equal(calls.length, 3)
  await traffic.refresh(bounds)
  assert.equal(calls.length, 3)
  assert.equal(traffic.layer.getVisible(), false)
  await service.refresh(bounds)
  assert.equal(calls.length, 4)
  assert.equal(service.layer.getVisible(), true)
})

test('图层详情展示代表点、实际几何量及转向关系', async () => {
  const { featureInfo } = await import('../src/map/osmFeatures.js')
  const reader = new GeoJSON({ featureProjection: 'EPSG:3857' })
  const info = (category, id, type, coordinates, tags, members) => featureInfo(reader.readFeature({
    type: 'Feature', id, geometry: { type, coordinates }, properties: { category, tags, members },
  }))
  const cafe = info('food', 'way/8', 'Point', [121,31], { amenity: 'cafe', 'name:zh': '咖啡店' })
  assert.equal(cafe.title, '咖啡店')
  assert.deepEqual(cafe.rows.at(-1), ['代表点', '121.000000, 31.000000'])
  assert.equal(info('rail','way/1','LineString',[[0,0],[.001,0]],{ railway: 'rail' }).rows.at(-1)[1], '111.2 米')
  const polygon = [[[0,0],[.001,0],[.001,.001],[0,.001],[0,0]]]
  assert.match(info('park','way/2','Polygon',polygon,{ leisure: 'park' }).rows.at(-1)[1], /^12364\.\d 平方米$/)
  const turn = info('restriction','relation/3','Point',[121,31],{ restriction: 'no_left_turn' },
    [{ role: 'via', type: 'node', ref: 19 }])
  assert.equal(turn.title, '禁止左转')
  assert.deepEqual(turn.rows.at(-1), ['途经','node/19'])
})
