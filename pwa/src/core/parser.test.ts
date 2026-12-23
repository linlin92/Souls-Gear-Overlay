import { describe, expect, it } from 'vitest'
import { autoTag, parseGearType, parseSubstats } from './parser'

const popup = `Strength Helmet
Equipment Stat
HP 1200
DEF 90
Refinement Options
ATK 12.5%
Crit DMG 24%
CC Resistance 9,4%
Crit Resistance 3%`

describe('parseSubstats', () => {
  it('ignores Equipment Stat and reads only Refinement Options', () => {
    const s = parseSubstats(popup)
    expect(s.map((x) => x.code)).toEqual(['ATK', 'CD', 'CC', 'CRes'])
  })
  it('maps CC Resistance to CC (with comma decimals) and Crit Resistance to CRes', () => {
    const s = parseSubstats(popup)
    expect(s.find((x) => x.code === 'CC')).toEqual({ code: 'CC', value: 9.4, percent: true })
    expect(s.find((x) => x.code === 'CRes')).toEqual({ code: 'CRes', value: 3, percent: true })
  })
  it('does not recognise SPD', () => {
    expect(parseSubstats('Refinement Options\nSPD 5')).toEqual([])
  })
  it('joins name/value split across lines', () => {
    expect(parseSubstats('Refinement Options\nCrit DMG\n24%')).toEqual([{ code: 'CD', value: 24, percent: true }])
  })
  it('returns nothing when only Equipment Stat is present', () => {
    expect(parseSubstats('Equipment Stat\nATK 500')).toEqual([])
  })
  it('keeps the first occurrence of a repeated stat', () => {
    expect(parseSubstats('Refinement Options\nATK 5\nATK 9')).toHaveLength(1)
  })
})

describe('autoTag', () => {
  const s = (code: any, value: number) => ({ code, value, percent: false })
  it('takes the top two by value', () => {
    expect(autoTag([s('CR', 5), s('PR', 20), s('MR', 11)])).toBe('PR-MR')
  })
  it('prefers ATK, CD, PEN on ties', () => {
    expect(autoTag([s('CR', 10), s('PEN', 10), s('CD', 10), s('ATK', 10)])).toBe('ATK-CD')
    expect(autoTag([s('CR', 10), s('PEN', 10), s('MR', 10)])).toBe('PEN-CR')
  })
  it('works with fewer than two stats', () => {
    expect(autoTag([s('ACC', 3)])).toBe('ACC')
    expect(autoTag([s('CC', 9), s('CRes', 12), s('ACC', 1)])).toBe('CRes-CC')
    expect(autoTag([])).toBe('')
  })
})

describe('parseGearType', () => {
  it.each([
    ['Strength Helmet', 'Helmet'], ['Intelligence Weapon', 'Weapon'],
    ['Agility Boots', 'Boots'], ['Strength Armor', 'Armor'],
  ])('%s -> %s', (t, e) => expect(parseGearType(t)).toBe(e))
  it('returns null for unknown text', () => expect(parseGearType('Necklace')).toBeNull())
})
