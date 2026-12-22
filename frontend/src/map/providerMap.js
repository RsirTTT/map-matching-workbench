import { toLonLat } from 'ol/proj.js'

export function viewport(view, provider, id) {
  const origin = view.getCenter()
  const points = [toLonLat(origin)]
  const span = 256
  if (provider === 'baidu') points.push(toLonLat([origin[0] + view.getResolution() * span, origin[1]]))
  return { points, zoom: view.getZoom(), span, id }
}

export function mountProvider(container, map, credentials, onStatus) {
  const frame = document.createElement('iframe')
  frame.title = '地图底图'
  frame.className = 'provider-frame'
  frame.tabIndex = -1
  frame.setAttribute('sandbox', 'allow-scripts')
  frame.srcdoc = '<!doctype html><meta charset="utf-8"><style>html,body,#base{height:100%;margin:0}</style><div id="base"></div><script src="/provider-map.js"></script>'
  const { port1, port2 } = new MessageChannel()
  const { provider } = credentials
  let id = 0
  let timer = setTimeout(() => onStatus('error'), 20000)
  let closed = false
  function view() {
    clearTimeout(timer)
    timer = setTimeout(() => onStatus('error'), 20000)
    const camera = map.getView()
    const [x, y] = camera.getCenter()
    pending = { x, y, resolution: camera.getResolution() }
    return viewport(camera, provider, ++id)
  }
  function sync() {
    const current = view()
    port1.postMessage(current)
  }
  // While dragging, follow the OL camera locally. Only convert again once movement stops.
  let anchor
  let pending
  function follow() {
    if (!anchor) return
    const camera = map.getView()
    const [x, y] = camera.getCenter()
    const resolution = camera.getResolution()
    const dx = (anchor.x - x) / resolution
    const dy = (y - anchor.y) / resolution
    frame.style.transform = `rotate(${camera.getRotation()}rad) translate(${dx}px,${dy}px) scale(${anchor.resolution / resolution})`
  }
  port1.onmessage = ({ data }) => {
    if (closed) return
    if (data === 'error') return onStatus('error')
    if (data?.ready !== id) return
    clearTimeout(timer)
    anchor = pending
    follow()
    frame.style.visibility = 'visible'
    onStatus('ready')
  }
  frame.onload = () => {
    frame.onload = null
    if (closed) return
    frame.contentWindow.postMessage({ ...credentials, view: view() }, '*', [port2])
    map.on('postrender', follow)
    map.on('moveend', sync)
  }
  frame.style.visibility = 'hidden'
  container.prepend(frame)
  function disconnect() {
    closed = true
    clearTimeout(timer)
    map.un('postrender', follow)
    map.un('moveend', sync)
    port1.close()
    frame.remove()
  }
  return { disconnect, setMode: mode => port1.postMessage({ mode }) }
}
