import { onScopeDispose, ref, shallowRef, watch } from 'vue'
import { getReferences } from '../api/annotations.js'
import { latestRequest } from '../api/http.js'
import { matchRoads } from '../api/roads.js'
import { matchingWindow } from '../utils/track.js'

export function useEvaluation(selectedTrack, trackSamples, matchingSettings) {
  const request = latestRequest()
  const report = shallowRef(null)
  const progress = ref('')
  const error = ref('')

  function clear() {
    request.cancel()
    report.value = null
    progress.value = ''
    error.value = ''
  }

  watch([selectedTrack, matchingSettings], clear, { flush: 'sync' })
  onScopeDispose(clear)

  async function run() {
    clear()
    const signal = request.start()
    const { windowSize, ...settings } = matchingSettings.value
    progress.value = '正在读取标注…'
    try {
      const rows = await getReferences(selectedTrack.value, signal)
      if (signal.aborted) return
      const valid = rows.filter(row => row.roadId !== null)
      const errors = []
      let missed = 0
      // 与回放共用历史窗口和匹配接口。逐个请求，取消或失败时不发布部分统计。
      for (const [i, row] of valid.entries()) {
        progress.value = '正在评估 ' + (i + 1) + ' / ' + valid.length
        const points = matchingWindow(trackSamples, row.pointNo - 1, windowSize)
        const { roadId } = await matchRoads({ points, ...settings }, signal)
        if (signal.aborted) return
        if (roadId !== null && !Number.isSafeInteger(roadId)) throw new Error('匹配结果缺少有效路段编号')
        if (roadId === null) missed++
        if (row.roadId !== roadId) errors.push({ pointNo: row.pointNo, expected: row.roadId, actual: roadId })
      }
      report.value = {
        total: valid.length, correct: valid.length - errors.length, missed,
        review: rows.length - valid.length, errors,
      }
    } catch (e) {
      if (!signal.aborted) error.value = e.message
    } finally {
      if (!signal.aborted) progress.value = ''
    }
  }

  return { report, progress, error, clear, run }
}
