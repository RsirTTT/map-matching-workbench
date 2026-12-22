import { api, query } from './http.js'

const headers = { 'X-Map-Client': 'local' }

export function listRoads(bbox, after, signal) {
  return api('/roads?' + query({ bbox, after }), { signal })
}

export function getRoad(id, signal) {
  return api('/roads/' + id, { signal })
}

export function matchRoads(body, signal) {
  return api('/roads/match', { method: 'POST', body, signal })
}

export function downloadRoads(id, source, bounds) {
  const params = query({ id, source, bbox: bounds.join(',') })
  return api('/roads/download?' + params, { method: 'POST', headers })
}

export function getDownloadProgress(id, signal) {
  return api('/roads/download/progress?' + query({ id }), { headers, signal })
}
