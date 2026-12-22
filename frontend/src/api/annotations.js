import { api } from './http.js'

// 接口与回放栏均从第 1 点开始计数。
export function getAnnotation(trackId, pointNo, signal) {
  return api('/tracks/' + trackId + '/annotations/' + pointNo, { signal })
}

export function saveAnnotation(trackId, pointNo, body) {
  return api('/tracks/' + trackId + '/annotations/' + pointNo, { method: 'PUT', body })
}

export function previewRange(trackId, start, end, signal) {
  return api('/tracks/' + trackId + '/annotations/' + start + '/range/' + end, { signal })
}

export function saveRange(trackId, start, end, roadId, note) {
  return api('/tracks/' + trackId + '/annotations/' + start + '/range/' + end, {
    method: 'PUT', body: { roadId, note },
  })
}

export function getReferences(trackId, signal) {
  return api('/tracks/' + trackId + '/annotations/references', { signal })
}
