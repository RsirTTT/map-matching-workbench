import { onScopeDispose, ref, watch } from 'vue'
import { latestRequest } from '../api/http.js'
import { matchRoads } from '../api/roads.js'
import { matchingWindow } from '../utils/track.js'

export function usePlayback({ map, trackSamples, pointCount, canPlay }) {
  const currentPoint = ref(0)
  const playing = ref(false)
  const followTrack = ref(true)
  const playbackRate = ref(0.5)
  const match = ref(null)
  const matching = ref(false)
  const matchError = ref('')
  const matchRequest = latestRequest()
  const matchingSettings = ref({ radiusMeters: 60, windowSize: 4, sigmaMeters: 12, betaMeters: 15 })
  const draft = ref({ ...matchingSettings.value })
  let playbackRun = 0
  let playbackTimer
  let pendingStep

  function pausePlayback({  }) {
    clearTimeout(playbackTimer)
    pendingStep = null
    playbackRun += 1
    playing.value = false
  }

  async function seek(index) {
    currentPoint.value = index
    const mode = followTrack.value ? 'center' : 'fixed'
    map.value.showTrackPosition(index, playing.value ? mode : 'reveal')
    const signal = matchRequest.start()
    matching.value = true
    matchError.value = ''
    try {
      const { windowSize, radiusMeters, sigmaMeters, betaMeters } = matchingSettings.value
      const points = matchingWindow(trackSamples, index, windowSize)
      const result = await matchRoads({ points, radiusMeters, sigmaMeters, betaMeters }, signal)
      if (signal.aborted) return
      match.value = result
      map.value.showRoadMatch(result)
    } catch (error) {
      if (!signal.aborted) {
        matchError.value = error.message
        match.value = null
        map.value.showRoadMatch(null)
      }
    } finally {
      if (!signal.aborted) matching.value = false
    }
  }

  function schedulePlaybackStep() {
    clearTimeout(playbackTimer)
    if (!pendingStep) return
    const { index, run, since } = pendingStep
    const delay = Math.max(0, 300 / playbackRate.value - (performance.now() - since))
    playbackTimer = setTimeout(() => {
      pendingStep = null
      playbackStep(index, run)
    }, delay)
  }

  watch(playbackRate, schedulePlaybackStep)
  watch(followTrack, enabled => {
    if (enabled && playing.value) map.value.showTrackPosition(currentPoint.value, 'center')
  })

  async function playbackStep(index, run) {
    await seek(index)
    if (run !== playbackRun) return
    if (index === pointCount.value - 1) {
      pausePlayback({  })
      return
    }
    pendingStep = { index: index + 1, run, since: performance.now() }
    schedulePlaybackStep()
  }

  function startPlayback(index = currentPoint.value) {
    if (!canPlay.value) return
    pausePlayback({  })
    playing.value = true
    playbackStep(index, playbackRun)
  }

  function togglePlayback() {
    if (playing.value) pausePlayback({  })
    else startPlayback(currentPoint.value === pointCount.value - 1 ? 0 : currentPoint.value)
  }

  function applyMatchingSettings() {
    matchingSettings.value = { ...draft.value }
    if (canPlay.value) pauseAndSeek(currentPoint.value)
  }

  function pauseAndSeek(index) {
    pausePlayback({  })
    seek(index)
  }

  // 标注时只移动原始 GPS 游标，禁止迟到的匹配结果重新绘制推荐道路。
  function inspectPoint(index) {
    pausePlayback({})
    matchRequest.cancel()
    matching.value = false
    match.value = null
    matchError.value = ''
    currentPoint.value = index
    map.value.showRoadMatch(null)
    map.value.showTrackPosition(index)
  }

  function resetPlayback() {
    pausePlayback({  })
    matchRequest.cancel()
    matching.value = false
    match.value = null
    matchError.value = ''
    currentPoint.value = 0
  }

  onScopeDispose(resetPlayback)

  return {
    currentPoint, playing, followTrack, playbackRate, match, matching, matchError, matchingSettings, draft,
    inspectPoint, seek, pauseAndSeek, togglePlayback, startPlayback, applyMatchingSettings, resetPlayback,
  }
}
