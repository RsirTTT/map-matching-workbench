import { computed, onScopeDispose, ref } from 'vue'
import { latestRequest } from '../api/http.js'
import { listRoads } from '../api/roads.js'
import { validExtent } from '../utils/model.js'

export function useRoadViewport() {
  const extent = ref(null)
  const roads = ref([])
  const roadError = ref('')
  const roadsRequest = latestRequest()
  const roadDisplayLimit = 1600
  const roadCollection = computed(() => ({ type: 'FeatureCollection', features: roads.value }))
  let debounce

  // 跟随时预取视口四周的道路，连续小幅平移复用同一批请求。
  let coverage = null
  function viewportChanged(value, follow = false) {
    extent.value = value
    const [w, s, e, n] = value
    if (follow && coverage && w >= coverage[0] && s >= coverage[1] && e <= coverage[2] && n <= coverage[3]) return
    roadsRequest.cancel()
    clearTimeout(debounce)
    coverage = null
    roadError.value = ''
    if (!validExtent(value)) {
      roads.value = []
      return
    }
    if (follow) {
      const dx = (e - w) * 0.15
      const dy = (n - s) * 0.15
      const padded = [Math.max(-180, w - dx), Math.max(-85.05112878, s - dy),
        Math.min(180, e + dx), Math.min(85.05112878, n + dy)]
      coverage = validExtent(padded) ? padded : value
      loadRoads()
    } else {
      debounce = setTimeout(loadRoads, 160)
    }
  }

  async function loadRoads() {
    const signal = roadsRequest.start()
    roadError.value = ''
    const bbox = (coverage ?? extent.value).join(',')
    const features = []
    let after = null
    try {
      do {
        const page = await listRoads(bbox, after, signal)
        if (signal.aborted) return
        features.push(...page.features)
        after = page.nextCursor
      } while (after !== null && features.length < roadDisplayLimit)
      if (after !== null) coverage = null
      roads.value = features
    } catch (error) {
      if (!signal.aborted) {
        coverage = null
        roadError.value = error.message
      }
    }
  }

  onScopeDispose(() => {
    roadsRequest.cancel()
    clearTimeout(debounce)
  })

  return {
    roadCollection, roadError, viewportChanged, loadRoads, refreshRoads: () => viewportChanged(extent.value)
  }
}
