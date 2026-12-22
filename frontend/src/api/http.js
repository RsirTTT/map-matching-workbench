export class ApiError extends Error {
  constructor(status, message) {
    super(message)
    this.status = status
  }
}

export function query(params) {
  const search = new URLSearchParams()
  for (const [key, value] of Object.entries(params)) {
    if (value !== null && value !== undefined && value !== '') search.set(key, String(value))
  }
  return search.toString()
}

export async function api(path, { method = 'GET', body, signal, headers } = {}) {
  const response = await fetch('/api' + path, {
    method,
    signal,
    cache: 'no-store',
    headers: body === undefined ? headers : { ...headers, 'Content-Type': 'application/json' },
    body: body === undefined ? undefined : JSON.stringify(body),
  })
  if (!response.ok) {
    const error = await response.json().catch(() => null)
    throw new ApiError(response.status, error?.detail || `请求失败（${response.status}）`)
  }
  return response.json()
}

export function latestRequest() {
  let active
  return {
    start() {
      active?.abort()
      active = new AbortController()
      return active.signal
    },
    cancel() {
      active?.abort()
    },
  }
}
