import Feature from 'ol/Feature.js'
import LineString from 'ol/geom/LineString.js'
import Point from 'ol/geom/Point.js'
import VectorLayer from 'ol/layer/Vector.js'
import VectorSource from 'ol/source/Vector.js'
import { fromLonLat } from 'ol/proj.js'
import { Circle, Fill, Stroke, Style, Text } from 'ol/style.js'

const xy = point => fromLonLat([point.lon, point.lat])

export function createRouteLayer() {
  const source = new VectorSource({ wrapX: false })
  const layer = new VectorLayer({ source })
  function line(points, styles) {
    const feature = new Feature(new LineString(points.map(xy)))
    feature.setStyle(styles.map(options => new Style({ stroke: new Stroke(options) })))
    source.addFeature(feature)
  }

  function draw(route) {
    source.clear()
    if (!route) return
    for (const option of route.options) {
      if (option !== route.result) line(option.path, [{ color: '#fff', width: 7 }, { color: '#687b97', width: 4 }])
    }
    if (route.result) line(route.result.path, [
      { color: '#fff', width: 9 }, { color: '#1248b3', width: 6 }, { color: '#308afa', width: 3 },
    ])
    for (const key of ['start', 'end']) {
      const point = route[key]
      if (!point) continue
      const first = key === 'start'
      const color = first ? '#08765c' : '#b63732'
      if (route.result) {
        const snapped = route.result[key].coordinate
        line([point, snapped], [{ color, width: 2, lineDash: [4, 4] }])
        const dot = new Feature(new Point(xy(snapped)))
        dot.setStyle(new Style({ image: new Circle({ radius: 4, fill: new Fill({ color: '#fff' }),
          stroke: new Stroke({ color, width: 2 }) }) }))
        source.addFeature(dot)
      }
      const pin = new Feature(new Point(xy(point)))
      pin.setStyle(new Style({
        zIndex: 2,
        image: new Circle({ radius: 12, fill: new Fill({ color }), stroke: new Stroke({ color: '#fff', width: 2 }) }),
        text: new Text({ text: first ? '起' : '终', font: 'bold 13px sans-serif', fill: new Fill({ color: '#fff' }) }),
      }))
      source.addFeature(pin)
    }
  }

  function fit(map) {
    if (!source.isEmpty()) map.getView().fit(source.getExtent(), { padding: [50, 50, 50, 50], maxZoom: 18, duration: 220 })
  }
  return { layer, draw, fit }
}
