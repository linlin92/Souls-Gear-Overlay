import { describe, expect, it } from 'vitest'
import { exportJson, importJson, makeGear, matchingSlots, newData, uid } from './model'

describe('JSON export/import', () => {
  it('round-trips profiles, gear and presets', () => {
    const d = newData()
    const p = d.profiles[0]
    p.gear['STR-Top'] = { 1: makeGear('Helmet', [{ code: 'ATK', value: 12, percent: true }, { code: 'CD', value: 8, percent: true }], 'mine') }
    const id = uid()
    p.presets.push({ id, name: 'Boss', members: { 'STR-Top': [1] } })
    p.activePresetId = id
    const back = importJson(exportJson(d))
    expect(back).toEqual(d)
    expect(matchingSlots(back.profiles[0].presets[0], back.profiles[0], 'STR-Top')).toEqual([1])
  })
  it('rejects garbage', () => {
    expect(() => importJson('nope')).toThrow()
    expect(() => importJson('{"version":2}')).toThrow()
  })
  it('drops out-of-range slots', () => {
    const d = newData()
    d.profiles[0].gear['AGI-Bot'] = { 99: makeGear(null, []) as any }
    expect(importJson(exportJson(d)).profiles[0].gear['AGI-Bot']).toEqual({})
  })
  it('ignores prototype keys, unknown boards/stats and malformed presets', () => {
    const evil = '{"version":1,"activeProfileId":"a","profiles":[{"id":"a","name":"n",' +
      '"gear":{"__proto__":{"1":{"substats":[]}},"STR-Top":{"1":{"type":"Helmet","substats":[{"code":"__proto__","value":1},{"code":"ATK","value":2}]},"2":null}},' +
      '"presets":[{"id":"p","name":"x","members":{"STR-Top":"oops","AGI-Top":[1,1,99,"a"],"__proto__":[1]}}]}]}'
    const p = importJson(evil).profiles[0]
    expect(Object.getPrototypeOf(p.gear)).toBe(Object.prototype)
    expect(Object.keys(p.gear)).toEqual(['STR-Top'])
    expect(p.gear['STR-Top']![1].substats).toEqual([{ code: 'ATK', value: 2, percent: false }])
    expect(p.presets[0].members).toEqual({ 'AGI-Top': [1] })
  })
})
