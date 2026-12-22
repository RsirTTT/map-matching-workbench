// Runs inside the isolated basemap frame. Mode changes leave the camera untouched.
window.addEventListener('message', function connect(event) {
  if (event.source !== window.parent || !event.ports[0]) return
  window.removeEventListener('message', connect)
  const port = event.ports[0]
  const { provider, key, securityCode } = event.data
  const amap = provider === 'amap'
  let map
  let loaded
  let revision = 0
  const fail = () => port.postMessage('error')

  function convert(points) {
    return new Promise((resolve, reject) => {
      if (amap) {
        window.AMap.convertFrom(points, 'gps', (status, result) => {
          if (status === 'complete' && result?.locations?.length === points.length) resolve(result.locations)
          else reject(new Error('conversion'))
        })
      } else {
        const sdk = window.BMapGL
        const inputs = points.map(([lon, lat]) => new sdk.Point(lon, lat))
        new sdk.Convertor().translate(inputs, 1, 5, (result) => {
          if (result?.status === 0 && result.points?.length === points.length) resolve(result.points)
          else reject(new Error('conversion'))
        })
      }
    })
  }

  async function sync(view) {
    const current = ++revision
    try {
      const [center, east] = await convert(view.points)
      if (current !== revision) return
      if (amap) {
        map.setZoomAndCenter(view.zoom, center, true)
      } else {
        // Measure the provider's native zoom scale instead of assuming XYZ zoom numbers.
        if (!map) {
          map = new window.BMapGL.Map('base', { enableMapClick: false })
          loaded = new Promise(resolve => map.addEventListener('tilesloaded', resolve))
          map.centerAndZoom(center, view.zoom)
        }
        await loaded
        if (current !== revision) return
        const pixels = Math.abs(map.pointToPixel(east).x - map.pointToPixel(center).x)
        if (!Number.isFinite(pixels) || pixels <= 0) throw new Error('scale')
        const zoom = map.getZoom() + Math.log2(view.span / pixels)
        map.centerAndZoom(center, zoom, { noAnimation: true })
      }
      if (amap) await loaded
      if (current !== revision) return
      port.postMessage({ ready: view.id })
    } catch {
      if (current === revision) fail()
    }
  }

  let street, satellite, roadNet
  function setMode(mode) {
    if (amap) {
      if (mode === 'street') {
        street ??= new window.AMap.TileLayer()
        map.setLayers([street])
      } else {
        satellite ??= new window.AMap.TileLayer.Satellite()
        if (mode === 'hybrid') roadNet ??= new window.AMap.TileLayer.RoadNet()
        map.setLayers(mode === 'hybrid' ? [satellite, roadNet] : [satellite])
      }
    } else {
      // The GL SDK has no native hybrid type. OpenLayers supplies the road overlay.
      map.setMapType(mode === 'street' ? window.BMAP_NORMAL_MAP : window.BMAP_SATELLITE_MAP)
    }
  }

  window.startProvider = () => {
    try {
      if (amap) {
        map = new window.AMap.Map('base', {
          viewMode: '2D', zoom: event.data.view.zoom, center: event.data.view.points[0],
          animateEnable: false, resizeEnable: true, showLabel: true,
        })
        loaded = new Promise(resolve => map.on('complete', resolve))
      }
      port.onmessage = ({ data }) => {
        if (!data.mode) return sync(data)
        try {
          setMode(data.mode)
        } catch {
          fail()
        }
      }
      sync(event.data.view)
    } catch {
      fail()
    }
  }
  if (amap) window._AMapSecurityConfig = { securityJsCode: securityCode }
  const script = document.createElement('script')
  script.onerror = fail
  script.src = amap
    ? 'https://webapi.amap.com/maps?v=2.0&callback=startProvider&key=' + encodeURIComponent(key)
    : 'https://api.map.baidu.com/api?v=1.0&type=webgl&callback=startProvider&ak=' + encodeURIComponent(key)
  document.head.append(script)
})
