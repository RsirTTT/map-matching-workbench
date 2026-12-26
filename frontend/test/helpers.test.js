import assert from 'node:assert/strict'
import { test } from 'node:test'
import { api, latestRequest, query } from '../src/api/http.js'
import { downloadableExtent, downloadProgress, validExtent } from '../src/utils/model.js'

test('viewport rejects inverted, zero-area, and oversized extents', () => {
  assert.equal(validExtent([121.44, 31.20, 121.50, 31.24]), true)
  assert.equal(validExtent([121, 31, 122, 32]), false)
  assert.equal(validExtent([179, 31, -179, 31.1]), false)
  assert.equal(validExtent([121, 31, 121, 31.1]), false)
})


test('new viewport request aborts the previous one', () => {
  const request = latestRequest()
  const previous = request.start()
  const current = request.start()
  assert.equal(previous.aborted, true)
  assert.equal(current.aborted, false)
  request.cancel()
  assert.equal(current.aborted, true)
})

test('first road page omits the cursor', () => {
  assert.equal(query({ after: null, limit: 400 }), 'limit=400')
})

test('match errors expose the HTTP status and problem detail', async (context) => {
  context.mock.method(globalThis, 'fetch', () => Promise.resolve(
    new Response(JSON.stringify({ detail: '请检查字段：points' }), { status: 400 }),
  ))
  await assert.rejects(api('/roads/match', { method: 'POST', body: { points: [] } }),
    { status: 400, message: '请检查字段：points' })
})

test('下载范围限制同时适用于框选和当前视口', () => {
  assert.ok(downloadableExtent([121, 31, 121.08, 31.08]))
  assert.ok(!downloadableExtent([121, 31, 121.09, 31.08]))
  assert.ok(!downloadableExtent([179.99, 31, 180.01, 31.01]))
  assert.ok(!downloadableExtent([121, 31, 121, 31.01]))
})

test('下载进度仅在已知总字节数时显示百分比', () => {
  const state = { phase: 'receiving', bytes: 1024, total: 4096 }
  assert.equal(downloadProgress(state).percent, 25)
  assert.deepEqual(downloadProgress({ ...state, total: -1 }), { label: '已接收 1.0 KiB' })
  assert.equal(downloadProgress({ ...state, phase: 'writing', roads: 30 }).label, '正在写入 30 条要素')
})
