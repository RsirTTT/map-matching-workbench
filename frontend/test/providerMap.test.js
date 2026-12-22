import assert from 'node:assert/strict'
import test from 'node:test'
import { readFileSync } from 'node:fs'
import { runInNewContext } from 'node:vm'
import { fromLonLat } from 'ol/proj.js'
import { viewport } from '../src/map/providerMap.js'

const frame = readFileSync(new URL('../public/provider-map.js', import.meta.url), 'utf8')
const view = {
  getCenter: () => fromLonLat([121.47, 31.23]),
  getResolution: () => 4,
  getZoom: () => 15,
}
const flush = () => new Promise(resolve => setImmediate(resolve))

function connect(provider, sdk) {
  const replies = []
  const port = { postMessage: data => replies.push(data) }
  let script
  const document = { createElement: () => ({}), head: { append: item => { script = item } } }
  const window = {
    ...sdk, parent: {}, removeEventListener() {},
    addEventListener(type, fn) { this.connect = fn },
  }
  runInNewContext(frame, { document, window })
  window.connect({ source: window.parent, ports: [port], data: {
    provider, key: 'example', securityCode: 'mock', view: viewport(view, provider, 1),
  } })
  window.startProvider()
  return { window, script, replies, port }
}

test('AMap uses GPS conversion, ignores stale results and reports failures', async () => {
  const callbacks = []
  const centers = []
  const layers = []
  class TileLayer {}
  TileLayer.Satellite = class Satellite {}
  TileLayer.RoadNet = class RoadNet {}
  const { window, script, replies, port } = connect('amap', { AMap: {
    TileLayer,
    Map: class {
      setLayers(items) { layers.push(Array.from(items, item => item.constructor.name)) }
      on(event, ready) { ready() }
      setZoomAndCenter(zoom, center) { centers.push(center) }
    },
    convertFrom(points, kind, cb) {
      assert.equal(points.length, 1)
      assert.equal(kind, 'gps')
      callbacks.push(cb)
    },
  } })
  assert.equal(new URL(script.src).hostname, 'webapi.amap.com')
  assert.equal(window._AMapSecurityConfig.securityJsCode, 'mock')
  port.onmessage({ data: viewport(view, 'amap', 2) })
  callbacks[1]('complete', { locations: ['new'] })
  callbacks[0]('complete', { locations: ['old'] })
  await flush()
  assert.deepEqual(centers, ['new'])
  assert.equal(replies[0].ready, 2)
  for (const mode of ['satellite', 'hybrid', 'street']) port.onmessage({ data: { mode } })
  assert.deepEqual(layers, [['Satellite'], ['Satellite', 'RoadNet'], ['TileLayer']])
  assert.deepEqual(centers, ['new'])
  assert.equal(callbacks.length, 2)
  port.onmessage({ data: viewport(view, 'amap', 3) })
  callbacks[2]('error')
  await flush()
  assert.equal(replies[1], 'error')
})

test('Baidu uses two WGS84 points and adjusts native scale', async () => {
  const zooms = []
  const types = []
  const { script, replies, port } = connect('baidu', { BMAP_NORMAL_MAP: 1, BMAP_SATELLITE_MAP: 2, BMapGL: {
    Point: class { constructor(lon) { this.lon = lon } },
    Convertor: class {
      translate(points, from, to, callback) {
        assert.deepEqual([from, to], [1, 5])
        assert.ok(points[1].lon > points[0].lon)
        callback({ status: 0, points: [{ x: 0 }, { x: 128 }] })
      }
    },
    Map: class {
      setMapType(type) { types.push(type) }
      addEventListener(event, ready) { ready() }
      centerAndZoom(point, zoom) { zooms.push(zoom) }
      getZoom() { return 15 }
      pointToPixel(point) { return point }
    },
  } })
  await flush()
  assert.equal(new URL(script.src).hostname, 'api.map.baidu.com')
  for (const mode of ['satellite', 'hybrid', 'street']) port.onmessage({ data: { mode } })
  assert.deepEqual(types, [2, 2, 1])
  assert.deepEqual(zooms, [15, 16])
  assert.equal(replies[0].ready, 1)
  script.onerror()
  assert.equal(replies[1], 'error')
})
