import test from 'node:test'
import assert from 'node:assert/strict'
import { basemapKey } from '../src/api/basemaps.js'

test('底图密钥随请求体写入，重新读取与删除不携带密钥', async t => {
  const sample = { key: 'test-only', securityCode: 'mock-code' }
  let stored = null
  t.mock.method(globalThis, 'fetch', async (path, options) => {
    assert.equal(path, '/api/basemap-keys/amap')
    assert.equal(options.cache, 'no-store')
    assert.equal(options.redirect, 'error')
    assert.equal(options.headers['X-Map-Client'], 'local')
    if (options.method === 'PUT') stored = JSON.parse(options.body)
    else assert.equal(options.body, undefined)
    if (options.method === 'DELETE') stored = null
    if (options.method === 'GET' && stored) return Response.json(stored)
    return new Response(null, { status: 204 })
  })
  assert.equal(await basemapKey('amap'), null)
  await basemapKey('amap', 'PUT', sample)
  assert.deepEqual(await basemapKey('amap'), sample)
  await basemapKey('amap', 'DELETE')
  assert.equal(await basemapKey('amap'), null)
})
