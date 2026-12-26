import Feature from 'ol/Feature.js'
import Point from 'ol/geom/Point.js'
import LineString from 'ol/geom/LineString.js'
import { circular } from 'ol/geom/Polygon.js'
import VectorLayer from 'ol/layer/Vector.js'
import VectorSource from 'ol/source/Vector.js'
import { fromLonLat } from 'ol/proj.js'
import { Circle, Fill, RegularShape, Stroke, Style, Text } from 'ol/style.js'
import { formatCandidateProbability } from '../utils/model.js'

export function createTrackLayers(reader) {
  const trackSource = new VectorSource({ wrapX: false })
  const cursorSource = new VectorSource({ wrapX: false })
  const cursorLayer = new VectorLayer({
    source: cursorSource,
    style: new Style({
      image: new Circle({ radius: 8, fill: new Fill({ color: '#f5ad30' }), stroke: new Stroke({ color: '#fff', width: 3 }) }),
    }),
  })
  const matchSource = new VectorSource({ wrapX: false })
  const matchedRoadStyle = [
    new Style({ stroke: new Stroke({ color: '#123933', width: 11 }), zIndex: 2 }),
    new Style({ stroke: new Stroke({ color: '#76f5b2', width: 8 }), zIndex: 3 }),
  ]
  const alternativeRoadStyle = [
    new Style({ stroke: new Stroke({ color: '#751a2b', width: 8 }), zIndex: 0 }),
    new Style({ stroke: new Stroke({ color: '#ef475f', width: 5 }), zIndex: 1 }),
  ]
  const candidateSearchStyle = [
    new Style({ stroke: new Stroke({ color: '#fff', width: 4, lineDash: [8, 5] }), zIndex: 4 }),
    new Style({ stroke: new Stroke({ color: '#1855a4', width: 2, lineDash: [8, 5] }), zIndex: 5 }),
  ]
  const matchLayer = new VectorLayer({
    source: matchSource,
    style: (feature) => {
      const type = feature.getGeometry().getType()
      if (type === 'Polygon') return candidateSearchStyle
      if (type !== 'LineString') return
      return feature.get('selected') ? matchedRoadStyle : alternativeRoadStyle
    },
  })
  const matchLabels = new VectorLayer({
    source: matchSource,
    declutter: true,
    style: (feature) => feature.get('labelStyle'),
  })
  const rangeSource = new VectorSource({ wrapX: false })
  const rangeLayer = new VectorLayer({
    source: rangeSource,
    style: new Style({ image: new Circle({
      radius: 5, fill: new Fill({ color: '#14d9cf' }), stroke: new Stroke({ color: '#07504f', width: 1.5 }),
    }) }),
  })
  const trackCoordinates = []
  const errorSource = new VectorSource({ wrapX: false })
  // 圆和叉共用 GPS 点作为中心，避免文字基线导致偏移。
  const wrong = [
    new Style({ image: new Circle({
      radius: 6, fill: new Fill({ color: '#c21433' }), stroke: new Stroke({ color: '#fff', width: 2 }),
    }) }),
    new Style({ image: new RegularShape({
      points: 4, radius: 4, radius2: 0, angle: Math.PI / 4,
      stroke: new Stroke({ color: '#fff', width: 1.6, lineJoin: 'round' }),
    }), zIndex: 1 }),
  ]
  const missed = new Style({
    image: new Circle({ radius: 9, fill: new Fill({ color: '#995000' }), stroke: new Stroke({ color: '#fff', width: 2 }) }),
    text: new Text({ text: '?', font: 'bold 15px sans-serif', fill: new Fill({ color: '#fff' }), offsetY: 1 }),
  })
  const errorLayer = new VectorLayer({
    source: errorSource,
    style: feature => feature.get('missed') ? missed : wrong,
  })
  function showErrors(errors) {
    errorSource.clear()
    if (!errors) return
    errorSource.addFeatures(errors.map(({ pointNo, actual }) => new Feature({
      geometry: new Point(trackCoordinates[pointNo - 1]), index: pointNo - 1, missed: actual === null,
    })))
  }

  function showRange(range) {
    rangeSource.clear()
    if (!range) return
    const [start, end] = range
    rangeSource.addFeatures(trackCoordinates.slice(start - 1, end).map(xy => new Feature(new Point(xy))))
  }
  const playbackCursor = new Feature()
  const trackStyles = {
    LineString: new Style({ stroke: new Stroke({ color: '#a12c78', width: 4 }), zIndex: 1 }),
    Point: new Style({
      image: new Circle({ radius: 4, fill: new Fill({ color: '#bf3b8b' }), stroke: new Stroke({ color: '#fff', width: 1 }) }),
      zIndex: 2,
    }),
  }
  const trackLayer = new VectorLayer({
    source: trackSource,
    style: (feature) => trackStyles[feature.getGeometry().getType()],
  })
  let currentTrackLine

  function clearFeatures() {
    errorSource.clear()
    rangeSource.clear()
    trackSource.clear()
    cursorSource.clear()
    matchSource.clear()
    trackCoordinates.length = 0
    currentTrackLine = null
  }
  function appendTrack(rows) {
    const markers = []
    for (const { point } of rows) {
      if (point === null) {
        currentTrackLine = null
        continue
      }
      const coordinate = fromLonLat(point.coordinate)
      trackCoordinates.push(coordinate)
      if (currentTrackLine) {
        currentTrackLine.appendCoordinate(coordinate)
      } else {
        currentTrackLine = new LineString([coordinate])
        trackSource.addFeature(new Feature(currentTrackLine))
      }
      markers.push(new Feature(new Point(coordinate)))
    }
    trackSource.addFeatures(markers)
  }
  function moveCursor(map, index, mode = 'reveal') {
    const coordinate = trackCoordinates[index]
    playbackCursor.setGeometry(new Point(coordinate))
    if (!cursorSource.hasFeature(playbackCursor)) cursorSource.addFeature(playbackCursor)
    if (mode === 'fixed') return
    if (mode === 'center') {
      const view = map.getView()
      // 防止刚载入轨迹时的缩放动画把中心拉回全轨迹范围。
      if (view.getAnimating()) view.cancelAnimations()
      view.setCenter(coordinate)
      return
    }
    const pixel = map.getPixelFromCoordinate(coordinate)
    const size = map.getSize()
    if (pixel && size && (pixel[0] < 24 || pixel[1] < 24 || pixel[0] > size[0] - 24 || pixel[1] > size[1] - 24)) {
      map.getView().setCenter(coordinate)
    }
  }

  function showRoadMatch(result) {
    matchSource.clear()
    if (!result) return
    const { center, radiusMeters } = result.searchArea
    const outline = circular([center.lon, center.lat], radiusMeters, 64).transform('EPSG:4326', 'EPSG:3857')
    matchSource.addFeature(new Feature(outline))
    const features = result.candidates.flatMap((candidate) => {
      const selected = candidate.roadId === result.roadId
      const color = selected ? '#0b684d' : '#a61a35'
      const line = new Feature({ geometry: reader.readGeometry(candidate.geometry), selected })
      line.setId(candidate.roadId)
      const labelStyle = new Style({
        zIndex: selected ? 2 : 1,
        image: new Circle({ radius: 5, fill: new Fill({ color }), stroke: new Stroke({ color: '#fff', width: 2 }) }),
        text: new Text({
          text: formatCandidateProbability(candidate.probability), offsetY: -14, padding: [2, 4, 2, 4],
          font: 'bold 12px system-ui', fill: new Fill({ color: '#fff' }), backgroundFill: new Fill({ color }),
        }),
      })
      const point = new Feature({
        geometry: new Point(fromLonLat([candidate.snapped.lon, candidate.snapped.lat])), labelStyle,
      })
      return [line, point]
    })
    matchSource.addFeatures(features)
  }

  function fit(map) {
    if (trackSource.isEmpty()) return
    map.getView().fit(trackSource.getExtent(), { padding: [36, 36, 36, 36], maxZoom: 17, duration: 240 })
  }

  function nearestIndex(coordinate) {
    let nearest = 0
    let minDistance = Infinity
    trackCoordinates.forEach(([x, y], index) => {
      const distance = (x - coordinate[0]) ** 2 + (y - coordinate[1]) ** 2
      if (distance < minDistance) {
        minDistance = distance
        nearest = index
      }
    })
    return nearest
  }

  return {
    errorLayer, showErrors, trackLayer, rangeLayer, showRange, cursorLayer, matchLayer, matchLabels, clearFeatures, appendTrack,
    moveCursor, showRoadMatch, fit, nearestIndex,
  }
}
