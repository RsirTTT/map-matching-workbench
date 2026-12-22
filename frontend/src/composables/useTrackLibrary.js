import { onScopeDispose, ref } from 'vue'
import { latestRequest } from '../api/http.js'
import { listTracks, loadSamples, saveTrackSamples } from '../api/tracks.js'
import { savedBatches, trackBatches } from '../utils/track.js'

export function useTrackLibrary({ map, trackSamples, pointCount, fileBusy, resetPlayback }) {
  const history = ref([])
  const historyBusy = ref(false)
  const historyError = ref('')
  const hasMore = ref(false)
  const selectedTrack = ref(null)
  const importMenu = ref(null)
  const fileName = ref('')
  const fileError = ref('')
  const badRowCount = ref(0)
  const badRows = ref([])
  const trackRequest = latestRequest()

  async function loadHistory() {
    historyBusy.value = true
    historyError.value = ''
    try {
      const before = history.value.at(-1)?.id
      const page = await listTracks(before)
      history.value.push(...page)
      hasMore.value = page.length === 50
      if (selectedTrack.value === null && page.length) await selectHistory(page[0].id)
    } catch (error) {
      historyError.value = error.message
    } finally {
      historyBusy.value = false
    }
  }

  function selectHistory(id) {
    const track = history.value.find(item => item.id === id)
    return readTrack(track.name, (signal) => loadSamples(id, signal), 'history', id)
  }

  async function readTrack(name, source, mode, id = null) {
    const signal = trackRequest.start()
    resetPlayback()
    trackSamples.length = 0
    fileName.value = name
    selectedTrack.value = mode === 'import' ? -1 : id
    pointCount.value = 0
    badRowCount.value = 0
    badRows.value = []
    fileBusy.value = true
    fileError.value = ''
    map.value.clearTrack()
    try {
      const data = await source(signal)
      const batches = mode === 'history' ? savedBatches(data) : trackBatches(data, signal)
      await drawBatches(batches, signal)
      if (signal.aborted) return
      if (pointCount.value === 0) {
        fileError.value = '没有可绘制的 GPS 点。'
        return
      }
      map.value.fitTrack()
      if (mode === 'import') await saveTrack(name, signal)
    } catch (error) {
      if (!signal.aborted) fileError.value = error.message
    } finally {
      if (!signal.aborted) fileBusy.value = false
    }
  }

  async function drawBatches(batches, signal) {
    let breakBefore = true
    for await (const rows of batches) {
      if (signal.aborted) return
      map.value.appendTrack(rows)
      for (const { point } of rows) {
        if (point === null) {
          breakBefore = true
        } else {
          const [lon, lat] = point.coordinate
          trackSamples.push({ lon, lat, breakBefore, timestamp: point.timestamp })
          breakBefore = false
        }
      }
      const validCount = rows.filter(({ point }) => point !== null).length
      const invalid = rows.filter(({ point, line }) => point === null && line !== undefined)
      badRowCount.value += invalid.length
      badRows.value.push(...invalid.map(({ line }) => line).slice(0, 8 - badRows.value.length))
      pointCount.value += validCount
      if (pointCount.value === validCount) map.value.fitTrack()
      await new Promise(requestAnimationFrame)
    }
  }

  async function saveTrack(name, signal) {
    try {
      const saved = await saveTrackSamples(name, trackSamples, signal)
      if (signal.aborted) return
      history.value.unshift(saved)
      selectedTrack.value = saved.id
    } catch (error) {
      if (!signal.aborted) fileError.value = '轨迹可回放，但保存失败。' + error.message
    }
  }

  function chooseFile(event) {
    const input = event.target
    const file = input.files[0]
    if (!file) return
    importMenu.value.open = false
    input.value = ''
    readTrack(file.name, () => file, 'import')
  }

  onScopeDispose(() => trackRequest.cancel())

  return {
    history, historyBusy, historyError, hasMore, selectedTrack, importMenu, fileName, fileError,
    badRowCount, badRows, loadHistory, selectHistory, chooseFile,
  }
}
