import { ApiError } from './http.js'

export async function basemapKey(provider, method = 'GET', credentials) {
  const headers = { 'X-Map-Client': 'local' }
  if (method === 'PUT') headers['Content-Type'] = 'application/json'
  const response = await fetch('/api/basemap-keys/' + provider, {
    method, headers, cache: 'no-store', redirect: 'error',
    body: method === 'PUT' ? JSON.stringify(credentials) : undefined,
  })
  if (!response.ok) throw new ApiError(response.status, '底图密钥操作失败')
  if (method === 'GET' && response.status !== 204) return response.json()
  return null
}

export function requestGoogleSession(url, config) {
  return fetch(url, { ...config, signal: AbortSignal.timeout(15000) })
}
