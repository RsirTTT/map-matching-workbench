import { getArea, getLength } from 'ol/sphere.js'
import { toLonLat } from 'ol/proj.js'
import VectorLayer from 'ol/layer/Vector.js'
import VectorSource from 'ol/source/Vector.js'
import { ATTRIBUTION } from 'ol/source/OSM.js'
import { Circle, Fill, Stroke, Style, Text } from 'ol/style.js'
import { latestRequest } from '../api/http.js'
import { listMapFeatures } from '../api/roads.js'
import { validExtent } from '../utils/model.js'

const points = [
  { id: 'traffic', name: '交通设施', color: '#b76a00' },
  { id: 'service', name: '驾车服务', color: '#007b83' },
  { id: 'food', name: '餐饮', color: '#be4929' },
  { id: 'shopping', name: '购物', color: '#b03484' },
  { id: 'health', name: '医疗', color: '#c22537' },
  { id: 'education', name: '教育', color: '#574ab5' },
  { id: 'transit', name: '公共交通', color: '#1564cf' },
  { id: 'lodging', name: '住宿', color: '#7934ab' },
  { id: 'leisure', name: '休闲景点', color: '#2d803c' },
  { id: 'public', name: '公共服务', color: '#53657b' },
]
const lines = [
  { id: 'roads', name: '道路与属性', color: '#244f62' },
  { id: 'rail', name: '铁路与轨道', color: '#664f7c' },
  { id: 'river', name: '河道与水渠', color: '#137ab9' },
]
const areas = [
  { id: 'building', name: '建筑轮廓', color: '#977761' },
  { id: 'water', name: '水域', color: '#188fc5' },
  { id: 'park', name: '公园绿地', color: '#469652' },
]
export const groups = [
  { title: '点 · POI 兴趣点', items: points },
  { title: '线 · 道路、轨道与水系', items: lines },
  { title: '面 · 区域轮廓', items: areas },
]
export const restriction = { id: 'restriction', name: '道路规则 · 转向限制', color: '#a13266' }
export const overlays = [...points, ...lines.slice(1), ...areas, restriction]

const labels = {
  restaurant: '餐馆', cafe: '咖啡馆', fast_food: '快餐', supermarket: '超市', convenience: '便利店',
  hospital: '医院', pharmacy: '药店', school: '学校', university: '大学', bus_stop: '公交站',
  station: '车站', subway_entrance: '地铁口', hotel: '酒店', park: '公园', toilets: '公共卫生间',
  traffic_signals: '信号灯', stop: '停车让行', give_way: '减速让行', crossing: '人行横道',
  fuel: '加油站', charging_station: '充电站', parking: '停车场', services: '服务区', rest_area: '休息区',
  no_left_turn: '禁止左转', no_right_turn: '禁止右转', no_u_turn: '禁止掉头',
  only_straight_on: '仅可直行', no_straight_on: '禁止直行', only_left_turn: '仅可左转', only_right_turn: '仅可右转',
}

function featureKind(tags) {
  const kind = tags.restriction || tags.amenity || tags.highway || tags.shop || tags.tourism || tags.leisure || tags.healthcare || tags.railway || tags.public_transport || tags.traffic_calming || tags.traffic_sign || tags.waterway || tags.natural || tags.building
  return labels[kind] || kind
}

export function featureInfo(feature) {
  const category = feature.get('category')
  const layer = overlays.find(item => item.id === category)
  const tags = feature.get('tags')
  const geometry = feature.getGeometry()
  const kind = featureKind(tags)
  const rows = [['图层', layer.name], ['OSM 编号', feature.getId()]]
  if (kind) rows.push(['类型', kind])
  if (geometry.getType() === 'Point') {
    const location = toLonLat(geometry.getCoordinates()).map(value => value.toFixed(6)).join(', ')
    rows.push([feature.getId().startsWith('node/') ? '经纬度' : '代表点', location])
  } else if (geometry.getType() === 'LineString') {
    rows.push(['约长', getLength(geometry).toFixed(1) + ' 米'])
  } else {
    rows.push(['约占地', getArea(geometry).toFixed(1) + ' 平方米'])
  }
  for (const [key, title] of [['opening_hours', '营业时间'], ['operator', '运营方'], ['building:levels', '楼层']]) {
    if (tags[key]) rows.push([title, tags[key]])
  }
  if (category === 'restriction') {
    const roles = { from: '驶入', via: '途经', to: '驶出' }
    for (const member of feature.get('members')) {
      if (roles[member.role]) rows.push([roles[member.role], member.type + '/' + member.ref])
    }
  }
  return { title: tags['name:zh'] || tags.name || kind || layer.name, rows, tags }
}

export function defaultStyle(item) {
  const { id, color } = item
  if (lines.some(line => line.id === id)) return { kind: 'line', color, size: 2, dashed: id === 'rail' }
  if (areas.some(area => area.id === id)) return { kind: 'area', color, border: color, size: 1, transparency: 80 }
  return { kind: 'point', color, size: 5 }
}

export function layerStroke({ color, size, dashed }) {
  return new Stroke({ color, width: size, lineDash: dashed ? [size * 3, size * 1.5] : undefined })
}

export function overlayStyle(name, settings) {
  const { kind, size, color, border, transparency } = settings
  if (kind === 'line') return new Style({ stroke: layerStroke(settings) })
  if (kind === 'area') {
    const alpha = Math.round(255 * (100 - transparency) / 100).toString(16).padStart(2, '0')
    return new Style({ fill: new Fill({ color: color + alpha }), stroke: new Stroke({ color: border, width: size }) })
  }
  const image = new Circle({ radius: size, fill: new Fill({ color }), stroke: new Stroke({ color: '#fff', width: 1.6 }) })
  const dot = new Style({ image })
  return (feature, resolution) => {
    if (resolution > 2) return dot
    const tags = feature.get('tags')
    const text = tags['name:zh'] || tags.name || featureKind(tags) || name
    return new Style({ image, text: new Text({ text, offsetY: -9 - size, font: '12px sans-serif',
      fill: new Fill({ color }), stroke: new Stroke({ color: '#fff', width: 3 }) }) })
  }
}

export function createOverlay(item, reader, notify) {
  const { id, name } = item
  const source = new VectorSource({ wrapX: false, attributions: ATTRIBUTION })
  const layer = new VectorLayer({
    source, visible: false, declutter: id, style: overlayStyle(name, defaultStyle(item)),
  })
  const request = latestRequest()
  let coverage
  async function update(bounds, visible, force = false) {
    layer.setVisible(visible)
    if (!visible || !validExtent(bounds)) {
      request.cancel()
      coverage = null
      source.clear()
      notify(visible ? '请放大地图查看' : '')
      return
    }
    const [w, s, e, n] = bounds
    if (!force && coverage && w >= coverage[0] && s >= coverage[1] && e <= coverage[2] && n <= coverage[3]) return
    const signal = request.start()
    const dx = (e - w) * .15
    const dy = (n - s) * .15
    const padded = [w - dx, s - dy, e + dx, n + dy]
    coverage = validExtent(padded) && w - dx >= -180 && e + dx <= 180 && s - dy >= -85 && n + dy <= 85 ? padded : bounds
    try {
      const data = await listMapFeatures(id, coverage, signal)
      if (signal.aborted) return
      source.clear()
      source.addFeatures(reader.readFeatures(data))
      if (data.truncated) coverage = null
      notify(data.truncated ? '仅显示 2000 个，请放大' : '')
    } catch (error) {
      if (signal.aborted) return
      coverage = null
      source.clear()
      notify(error.message)
    }
  }
  function refresh(bounds) {
    if (layer.getVisible()) return update(bounds, true, true)
  }
  return { id, layer, area: areas.some(item => item.id === id), update, refresh, cancel: request.cancel }
}
