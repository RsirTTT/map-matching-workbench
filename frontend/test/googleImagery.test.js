import { test } from 'node:test'
import assert from 'node:assert/strict'
import { GoogleImagery } from '../src/map/googleImagery.js'

function settled(source) {
  return new Promise(resolve => source.on('change', () => {
    if (source.getState() !== 'loading') resolve(source.getState())
  }))
}

test('satellite session and viewport attribution use mock Google responses', async (t) => {
  const mock = t.mock.method(globalThis, 'fetch', async () => Response.json({
    session: 'sample', tileWidth: 256, tileHeight: 256, expiry: String(Math.floor(Date.now()/1000) + 3600),
  }))
  const source = new GoogleImagery('test')
  t.after(() => source.dispose())
  assert.equal(await settled(source), 'ready')
  const [url, options] = mock.mock.calls[0].arguments
  assert.equal(new URL(url).hostname, 'tile.googleapis.com')
  assert.equal(JSON.parse(options.body).mapType, 'satellite')
  assert.match(source.getTileUrlFunction()([12, 1, 2]), /session=sample/)
  source.setAttributions(async () => 'Provider')
  assert.equal(await source.getAttributions()({}), 'Google Maps · Provider')
})

test('unavailable session is reported without echoing credentials', async (t) => {
  t.mock.method(globalThis, 'fetch', async () => { throw new Error('offline') })
  const source = new GoogleImagery('test')
  t.after(() => source.dispose())
  assert.equal(await settled(source), 'error')
  assert.doesNotMatch(source.getError().message, /test/)
})
