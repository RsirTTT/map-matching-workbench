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

  function viewportChanged(value) {
    extent.value = value
    roadsRequest.cancel()
    clearTimeout(debounce)
    roads.value = []
    roadError.value = ''
    if (validExtent(value)) debounce = setTimeout(loadRoads, 160)
  }

  async function loadRoads() {
    const signal = roadsRequest.start()
    roadError.value = ''
    const bbox = extent.value.join(',')
    const features = []
    let after = null
    try {
      do {
        const page = await listRoads(bbox, after, signal)
        if (signal.aborted) return
        features.push(...page.features)
        after = page.nextCursor
      } while (after !== null && features.length < roadDisplayLimit)
      roads.value = features
    } catch (error) {
      if (!signal.aborted) roadError.value = error.message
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
