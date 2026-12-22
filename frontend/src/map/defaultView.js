export function defaultView({ VITE_MAP_CENTER, VITE_MAP_ZOOM }) {
  const parts = VITE_MAP_CENTER?.split(',')
  if (parts?.length !== 2 || parts.some(part => !part.trim() || !Number.isFinite(Number(part)))) {
    throw new Error('VITE_MAP_CENTER 应为经度,纬度')
  }
  const [lon, lat] = parts.map(Number)
  // 底图使用 Web Mercator 瓦片，南北两极超出了瓦片覆盖范围。
  if (Math.abs(lon) > 180 || Math.abs(lat) > 85.05112878) {
    throw new Error('VITE_MAP_CENTER 超出 Web Mercator 范围')
  }
  const zoom = Number(VITE_MAP_ZOOM)
  if (!Number.isFinite(zoom) || zoom < 4 || zoom > 19) {
    throw new Error('VITE_MAP_ZOOM 应在 4 到 19 之间')
  }
  return { center: [lon, lat], zoom }
}
