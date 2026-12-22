import assert from 'node:assert/strict'
import { test } from 'node:test'
import { defaultView } from '../src/map/defaultView.js'

test('map defaults support zero coordinates and fractional zoom', () => {
  assert.deepEqual(defaultView({ VITE_MAP_CENTER: '0, -30', VITE_MAP_ZOOM: '12.5' }),
    { center: [0, -30], zoom: 12.5 })
})

test('map defaults reject missing, malformed and out-of-range values', () => {
  for (const center of [undefined, '1,', 'abc,2', '181,2', '0,90', '1,2,3']) {
    assert.throws(() => defaultView({ VITE_MAP_CENTER: center, VITE_MAP_ZOOM: '15' }), /VITE_MAP_CENTER/)
  }
  for (const zoom of [undefined, 'abc', '3', '20']) {
    assert.throws(() => defaultView({ VITE_MAP_CENTER: '0,0', VITE_MAP_ZOOM: zoom }), /VITE_MAP_ZOOM/)
  }
})
