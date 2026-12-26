import { test } from 'node:test'
import assert from 'node:assert/strict'
import { EsriImagery } from '../src/map/esriImagery.js'

test('Esri 世界影像按层、行、列请求并保留署名', async t => {
  t.mock.method(globalThis, 'fetch', async () => new Response(null, { headers: { 'Content-Type': 'image/jpeg' } }))
  const source = new EsriImagery('example')
  t.after(() => source.dispose())
  await new Promise(resolve => source.once('change', resolve))
  assert.equal(source.getState(), 'ready')
  const tile = new URL(source.getTileUrlFunction()([12, 55, 42]))
  assert.equal(tile.host, 'ibasemaps-api.arcgis.com')
  assert.match(tile.pathname, /World_Imagery\/MapServer\/tile\/12\/42\/55$/)
  assert.equal(tile.searchParams.get('token'), 'example')
  assert.match(source.getAttributions()({}).join(), /Powered by Esri/)
})

test('Esri 的 JSON 错误响应不能启用影像', async t => {
  t.mock.method(globalThis, 'fetch', async () => Response.json({ error: { code: 498 } }))
  const source = new EsriImagery('invalid')
  t.after(() => source.dispose())
  await new Promise(resolve => source.once('change', resolve))
  assert.equal(source.getState(), 'error')
})
