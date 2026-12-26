import { onScopeDispose, reactive } from 'vue'
import { latestRequest } from '../api/http.js'
import { planRoute } from '../api/roads.js'

export function useRoutePlan() {
  const route = reactive({
    start: null, end: null, picking: 'start', error: '', busy: false,
    algorithm: 'DIJKSTRA', maxRoutes: 3, strategy: 'PENALTY', options: [], selected: 0,
    get result() { return this.options.length ? this.options[this.selected] : null },
  })
  const request = latestRequest()

  function invalidate() {
    request.cancel()
    route.busy = false
    route.options = []
    route.selected = 0
    route.error = ''
  }

  function pick(point) {
    if (!route.picking) return
    invalidate()
    route[route.picking] = point
    route.picking = !route.start ? 'start' : !route.end ? 'end' : null
  }

  function swap() {
    invalidate()
    const start = route.start
    route.start = route.end
    route.end = start
    route.picking = null
  }

  function clear() {
    invalidate()
    route.start = null
    route.end = null
    route.picking = 'start'
  }

  async function plan() {
    if (!route.start || !route.end || route.busy) return
    invalidate()
    const signal = request.start()
    route.busy = true
    route.picking = null
    try {
      const { alternatives, ...best } = await planRoute(route, signal)
      if (!signal.aborted) route.options = [best, ...alternatives.map(option => ({ ...best, ...option }))]
    } catch (error) {
      if (!signal.aborted) route.error = error.message
    } finally {
      if (!signal.aborted) route.busy = false
    }
  }

  onScopeDispose(request.cancel)
  return { route, pick, swap, clear, plan, invalidate }
}
