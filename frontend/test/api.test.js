import assert from 'node:assert/strict'
import test from 'node:test'
import { downloadRoads, getDownloadProgress, getRoad } from '../src/api/roads.js'
import { listTracks, saveTrackSamples } from '../src/api/tracks.js'

test('路网下载和进度使用同一任务编号，范围按西南东北顺序提交', async t => {
  const requests = []
  t.mock.method(globalThis, 'fetch', async (path, options) => {
    requests.push([new URL(path, 'http://localhost'), options])
    return Response.json({})
  })
  const { signal } = new AbortController()
  await downloadRoads('task', 'asia', [121, 31, 121.01, 31.02])
  await getDownloadProgress('task', signal)
  await getRoad(17, signal)
  const [[download, post], [progress, get], [road]] = requests
  assert.equal(download.pathname, '/api/roads/download')
  assert.equal(post.method, 'POST')
  assert.equal(download.searchParams.get('bbox'), '121,31,121.01,31.02')
  assert.equal(download.searchParams.get('source'), 'asia')
  assert.equal(progress.pathname, '/api/roads/download/progress')
  assert.equal(get.signal, signal)
  for (const [url, options] of requests.slice(0, 2)) {
    assert.equal(url.searchParams.get('id'), 'task')
    assert.equal(options.headers['X-Map-Client'], 'local')
  }
  assert.equal(road.pathname, '/api/roads/17')
})

test('轨迹列表使用统一游标，保存时保留断点', async t => {
  const requests = []
  t.mock.method(globalThis, 'fetch', async (path, options) => {
    requests.push({ path, ...options })
    return Response.json({})
  })
  const samples = [{ lon: 121, lat: 31, breakBefore: true, timestamp: null }]
  await listTracks(23)
  await saveTrackSamples('demo.txt', samples)
  assert.equal(requests[0].path, '/api/tracks?before=23')
  assert.equal(requests[1].method, 'POST')
  assert.equal(requests[1].path, '/api/tracks')
  assert.deepEqual(JSON.parse(requests[1].body), { name: 'demo.txt', samples })
})
