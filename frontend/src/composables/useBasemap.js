import { onBeforeUnmount, ref, watch } from 'vue'
import TileLayer from 'ol/layer/Tile.js'
import OSM from 'ol/source/OSM.js'
import XYZ from 'ol/source/XYZ.js'
import { basemapKey } from '../api/basemaps.js'
import { mountProvider } from '../map/providerMap.js'
import { EsriImagery } from '../map/esriImagery.js'
import { GoogleImagery } from '../map/googleImagery.js'

export function useBasemap({ getMap, roadLayer, roadNames, roadStyle, imageryRoadStyle, showRoads }) {
  const basemapKind = ref('street')
  const providers = { esri: 'Esri 世界影像', google: 'Google 卫星影像', amap: '高德地图', baidu: '百度地图' }
  const keyHelp = {
    esri: 'https://developers.arcgis.com/documentation/security-and-authentication/api-key-authentication/',
    google: 'https://developers.google.com/maps/documentation/tile/get-api-key',
    amap: 'https://lbs.amap.com/api/javascript-api-v2/prerequisites',
    baidu: 'https://lbs.baidu.com/apiconsole/key',
  }
  const mapFrame = ref(null)
  const providerKey = ref('')
  const securityCode = ref('')
  let providerMap
  const providerMode = ref('street')
  const localHybrid = () => basemapKind.value === 'baidu' && providerMode.value === 'hybrid'
  const providerStatus = ref('idle')
  let satelliteSource
  let previousKind = 'street'
  const tileFailed = ref(false)
  const streetSource = new OSM({ wrapX: false })
  const imagerySource = new XYZ({
    url: 'https://tiles.maps.eox.at/wmts/1.0.0/s2cloudless-2024_3857/default/GoogleMapsCompatible/{z}/{y}/{x}.jpg',
    projection: 'EPSG:3857',
    maxZoom: 16,
    wrapX: false,
    attributions: '<a href="https://cloudless.eox.at/">EOxCloudless</a> by EOX IT Services GmbH (Contains modified Copernicus Sentinel data 2024)',
  })

  streetSource.on('tileloaderror', () => {
    if (backdrop.getSource() === streetSource) tileFailed.value = true
  })
  imagerySource.on('tileloaderror', () => {
    if (backdrop.getSource() === imagerySource) tileFailed.value = true
  })

  const backdrop = new TileLayer({ source: streetSource, preload: 0 })
  function showBasemap(kind) {
    tileFailed.value = false
    backdrop.setSource(['google', 'esri'].includes(kind) ? satelliteSource : kind === 'imagery' ? imagerySource : streetSource)
    backdrop.setVisible(kind !== 'none')
    roadLayer.setStyle(['imagery', 'google', 'esri'].includes(kind) ? imageryRoadStyle : roadStyle)
  }

  function clearProvider() {
    providerMap?.disconnect()
    providerMap = undefined
    providerMode.value = 'street'
    roadNames.setVisible(false)
    roadLayer.setVisible(showRoads.value)
    securityCode.value = ''
    providerKey.value = ''
    providerStatus.value = 'idle'
    satelliteSource?.dispose()
    satelliteSource = undefined
  }

  function providerFailed() {
    showBasemap(previousKind)
    clearProvider()
    providerStatus.value = 'error'
  }

  const keyDialog = ref(null)
  const saved = ref(false)
  const keyBusy = ref(false)
  const keyError = ref('')
  let keyRevision = 0
  const preference = 'civic.basemap'

  function remember(kind) {
    try { localStorage.setItem(preference, kind) } catch { /* 禁用存储时仍可手动选择底图 */ }
  }

  function cancelKey() {
    if (keyBusy.value) return
    keyDialog.value.close()
    providerKey.value = ''
    securityCode.value = ''
    keyError.value = ''
    if (providerStatus.value === 'idle') basemapKind.value = previousKind
  }

  async function updateKey(method) {
    const provider = basemapKind.value
    let credentials
    if (method === 'PUT') {
      const valid = provider === 'esri' ? /^[A-Za-z0-9._-]{1,2048}$/ : /^[A-Za-z0-9_-]{1,256}$/
      credentials = { key: providerKey.value.trim() }
      if (provider === 'amap') credentials.securityCode = securityCode.value.trim()
      if (!Object.values(credentials).every(value => valid.test(value))) {
        keyError.value = provider === 'esri'
          ? '请从 ArcGIS 直接复制完整密钥，保留点号和下划线，不要加入空格或反斜杠。'
          : '请检查密钥格式。'
        return
      }
    }
    const revision = ++keyRevision
    keyBusy.value = true
    keyError.value = ''
    try {
      const result = await basemapKey(provider, method, credentials)
      if (revision !== keyRevision) return
      if (method === 'GET') credentials = result
      saved.value = Boolean(credentials)
    } catch {
      if (!keyDialog.value.open) keyDialog.value.showModal()
      keyError.value = '无法读写数据库中的密钥，请检查服务后重试。'
      return
    } finally {
      keyBusy.value = false
    }
    if (!credentials && method === 'GET') {
      if (!keyDialog.value.open) keyDialog.value.showModal()
      return
    }
    keyDialog.value.close()
    if (method === 'DELETE') {
      basemapKind.value = previousKind
    } else {
      showBasemap(previousKind)
      clearProvider()
      enableProvider(provider, credentials.key, credentials.securityCode)
    }
  }

  function enableProvider(provider, key, code) {
    providerStatus.value = 'loading'
    if (provider === 'amap' || provider === 'baidu') {
      const map = getMap()
      map.getView().setRotation(0)
      providerMap = mountProvider(mapFrame.value, map, { provider, key, securityCode: code }, status => {
        if (status === 'error') return providerFailed()
        if (providerStatus.value !== 'ready') showBasemap('none')
        providerStatus.value = 'ready'
      })
      return
    }
    const source = provider === 'esri' ? new EsriImagery(key) : new GoogleImagery(key)
    satelliteSource = source
    source.on('change', () => {
      if (source !== satelliteSource) return
      if (source.getState() === 'error') {
        providerFailed()
      } else if (source.getState() === 'ready' && providerStatus.value === 'loading') {
        providerStatus.value = 'ready'
        showBasemap(provider)
      }
    })
    source.on('tileloaderror', () => {
      if (source === satelliteSource) tileFailed.value = true
    })
  }

  watch(providerMode, mode => {
    if (!providerMap || providerStatus.value !== 'ready') return
    providerMap.setMode(mode)
    roadLayer.setStyle(mode === 'street' ? roadStyle : imageryRoadStyle)
    roadLayer.setVisible(showRoads.value || localHybrid())
    roadNames.setVisible(localHybrid())
  })

  watch(providerStatus, status => {
    if (status === 'ready') remember(basemapKind.value)
  })

  watch(basemapKind, (kind, previous) => {
    if (!providers[previous]) previousKind = previous
    showBasemap(providers[kind] ? previousKind : kind)
    clearProvider()
    saved.value = false
    keyError.value = ''
    if (providers[kind]) updateKey('GET')
    else remember(kind)
  })
  function disconnect() {
    keyDialog.value.close()
    basemapKind.value = previousKind
  }

  function restoreBasemap() {
    try {
      const last = localStorage.getItem(preference)
      if (Object.hasOwn(providers, last) || ['imagery', 'none'].includes(last)) basemapKind.value = last
    } catch { /* 浏览器禁用存储时使用默认街道底图 */ }
  }

  onBeforeUnmount(() => {
    keyRevision++
    clearProvider()
  })

  return {
    backdrop, basemapKind, providers, providerMode, providerStatus, localHybrid, mapFrame,
    keyDialog, keyBusy, keyError, keyHelp, saved, providerKey, securityCode, tileFailed,
    updateKey, cancelKey, disconnect, restoreBasemap,
  }
}
