import XYZ from 'ol/source/XYZ.js'
import { checkEsriTile } from '../api/basemaps.js'

export class EsriImagery extends XYZ {
  constructor(key) {
    super({
      url: 'https://ibasemaps-api.arcgis.com/arcgis/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}?token=' + encodeURIComponent(key),
      wrapX: false,
      maxZoom: 23,
      attributions: '<a href="https://www.esri.com/" target="_blank" rel="noopener noreferrer">Powered by Esri</a> · Esri, Maxar, Earthstar Geographics, and the GIS User Community',
    })
    this.setState('loading')
    this.controller = new AbortController()
    const signal = AbortSignal.any([this.controller.signal, AbortSignal.timeout(15000)])
    checkEsriTile(this.getTileUrlFunction()([0, 0, 0]), signal)
      .catch(() => false)
      .then(ok => {
        if (!this.disposed) this.setState(ok ? 'ready' : 'error')
      })
  }

  disposeInternal() {
    this.controller.abort()
    super.disposeInternal()
  }
}
