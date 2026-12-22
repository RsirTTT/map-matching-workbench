import Google from 'ol/source/Google.js'
import { requestGoogleSession } from '../api/basemaps.js'

export class GoogleImagery extends Google {
  constructor(key) {
    super({ key, mapType: 'satellite', language: 'zh-CN', region: 'CN', wrapX: false, attributionsCollapsible: false })
  }

  // OL 10.6 handles HTTP errors but a network rejection otherwise leaves the source loading.
  async fetchSessionToken(url, config) {
    try {
      const response = await requestGoogleSession(url, config)
      if (this.disposed || !response.ok) throw new Error()
      const data = await response.json()
      if (this.disposed || !data.session || !(data.expiry * 1000 > Date.now() + 60000)
          || !data.tileWidth || !data.tileHeight) throw new Error()
      return Response.json(data)
    } catch {
      return new Response(null, { status: 503 })
    }
  }

  setAttributions(viewportCredit) {
    super.setAttributions(async (frame) => {
      try {
        const credit = await viewportCredit(frame)
        if (credit) {
          const text = credit.replaceAll('&', '&amp;').replaceAll('<', '&lt;').replaceAll('>', '&gt;')
          return 'Google Maps · ' + text
        }
      } catch {
        this.setState('error')
      }
      return 'Google Maps'
    })
  }
}
