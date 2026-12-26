import test from 'node:test'
import assert from 'node:assert/strict'
import { effectScope } from 'vue'
import { useRoutePlan } from '../src/composables/useRoutePlan.js'
import { createRouteLayer } from '../src/map/routeLayer.js'

const start = { lon: 121.47, lat: 31.22 }
const end = { lon: 121.48, lat: 31.23 }

test('改选或交换起终点后，旧的规划响应不能覆盖新位置', async t => {
  const scope = effectScope()
  t.after(() => scope.stop())
  const planner = scope.run(useRoutePlan)
  const { route } = planner
  let finish
  t.mock.method(globalThis, 'fetch', (url, options) => {
    assert.equal(url, '/api/routes')
    assert.deepEqual(JSON.parse(options.body), { start, end, algorithm: 'DIJKSTRA', maxRoutes: 3, strategy: 'PENALTY' })
    return new Promise(resolve => { finish = resolve })
  })
  planner.pick(start)
  assert.equal(route.picking, 'end')
  planner.pick(end)
  assert.equal(route.picking, null)
  const pending = planner.plan()
  planner.swap()
  finish(Response.json({ meters: 10 }))
  await pending
  assert.equal(route.result, null)
  assert.equal(route.busy, false)
  assert.deepEqual(route.start, end)
  assert.deepEqual(route.end, start)
  planner.clear()
  assert.equal(route.start, null)
  assert.equal(route.end, null)
  assert.equal(route.picking, 'start')
})

test('规划图层区分原始点、吸附点和路径，退出规划清空图形', () => {
  const route = createRouteLayer()
  const source = route.layer.getSource()
  route.draw({ start, end, options: [] })
  assert.equal(source.getFeatures().length, 2)
  const snapped = { lon: 121.471, lat: 31.221 }
  route.draw({ start, end, options: [], result: { start: { coordinate: snapped }, end: { coordinate: end }, path: [snapped, end] } })
  assert.equal(source.getFeatures().filter(f => f.getGeometry().getType() === 'LineString').length, 3)
  route.draw(null)
  assert.equal(source.isEmpty(), true)
})

test('A* 按需请求备选，切换结果同步显示里程和路线，清空保留算法', async t => {
  const scope = effectScope()
  t.after(() => scope.stop())
  const planner = scope.run(useRoutePlan)
  const { route } = planner
  const best = { start: { coordinate: start }, end: { coordinate: end }, path: [start,end], meters: 10 }
  const other = { path: [start,{ lon:121.47, lat:31.23 },end], meters: 16 }
  t.mock.method(globalThis, 'fetch', async (url, options) => {
    assert.deepEqual(JSON.parse(options.body), { start, end, algorithm: 'ASTAR', maxRoutes: 2, strategy: 'YEN' })
    return Response.json({ ...best, alternatives: [other] })
  })
  planner.pick(start)
  planner.pick(end)
  route.algorithm = 'ASTAR'
  route.maxRoutes = 2
  route.strategy = 'YEN'
  await planner.plan()
  assert.equal(route.result.meters, 10)
  route.selected = 1
  assert.equal(route.result.meters, 16)
  const layer = createRouteLayer()
  layer.draw(route)
  assert.equal(layer.layer.getSource().getFeatures().length, 8)
  planner.clear()
  assert.equal(route.result, null)
  assert.equal(route.algorithm, 'ASTAR')
})
