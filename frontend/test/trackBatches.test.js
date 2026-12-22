import test from 'node:test'
import assert from 'node:assert/strict'
import { trackBatches } from '../src/utils/track.js'

for (const expected of [2200, 2500, 2800]) {
  test('分批读取合成轨迹，逐秒保持顺序 ' + expected, async () => {
    const rows = Array.from({ length: expected }, (_, i) =>
      [121 + i / 100000, 31, new Date(i * 1000).toISOString()].join(','))
    const file = new Blob([rows.join('\n')])
    let last
    let count = 0
    for await (const batch of trackBatches(file, new AbortController().signal)) {
      for (const { point } of batch) {
        assert.ok(point)
        const time = Date.parse(point.timestamp)
        if (count) assert.equal(time - last, 1000)
        last = time
        count++
      }
    }
    assert.equal(count, expected)
  })
}
