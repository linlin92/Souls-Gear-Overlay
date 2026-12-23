import type { GearType, StatCode, Substat } from './types'

/** Normalized (lowercase letters + single spaces) OCR names -> stat code. Matched exactly. */
const ALIASES: Record<StatCode, string[]> = {
  ATK: ['atk', 'attack'],
  HP: ['hp', 'health'],
  DEF: ['def', 'defense', 'defence'],
  CR: ['cr', 'crit', 'crit rate', 'critical rate', 'crit chance', 'critical hit rate'],
  CD: ['cd', 'crit dmg', 'crit damage', 'critical dmg', 'critical damage'],
  PEN: ['pen', 'penetration'],
  PR: ['pr', 'phys resist', 'physical resist', 'physical resistance'],
  MR: ['mr', 'magic resist', 'magic resistance'],
  DO: ['do', 'dodge', 'dodge rate'],
  ACC: ['acc', 'accuracy'],
  CC: ['cc', 'cc resist', 'cc resistance', 'crowd control resist', 'crowd control resistance'],
  CRes: ['cres', 'crit resist', 'crit resistance', 'critical resist', 'critical resistance'],
}

/** Full stat names for UI labels (matches the Android app). */
export const STAT_LABELS: Record<StatCode, string> = {
  ATK: 'Attack', HP: 'HP', DEF: 'Defense', CR: 'Crit Rate', CD: 'Crit DMG', PEN: 'Penetration',
  PR: 'Phys Resist', MR: 'Magic Resist', DO: 'Dodge', ACC: 'Accuracy',
  CC: 'CC Resistance', CRes: 'Crit Resistance',
}

const LOOKUP = new Map<string, StatCode>()
for (const [code, names] of Object.entries(ALIASES)) for (const n of names) LOOKUP.set(n, code as StatCode)

const normalize = (raw: string) =>
  raw.toLowerCase().replace(/[^a-z ]/g, ' ').replace(/\s+/g, ' ').trim()

export const statFromName = (raw: string): StatCode | null => LOOKUP.get(normalize(raw)) ?? null

const LINE = /^\s*([A-Za-z][A-Za-z ._']*?)\s*[:+\-]?\s*(?:[xX×]\s*)?\+?\s*(\d+(?:[.,]\d+)?)\s*(%)?\s*$/
const NUMBER_ONLY = /^\s*\+?\s*(\d+(?:[.,]\d+)?)\s*(%)?\s*$/

/** Parses only the lines under "Refinement Options"; "Equipment Stat" lines are ignored. */
export function parseSubstats(text: string): Substat[] {
  const all = text.split(/\r?\n/).map((l) => l.trim()).filter(Boolean)
  let header = -1
  all.forEach((l, i) => { if (/refinement/i.test(l)) header = i })
  let lines: string[]
  if (header >= 0) lines = all.slice(header + 1)
  else if (all.some((l) => /equipment\s*stat/i.test(l))) return [] // only base stats present
  else lines = all

  const out = new Map<StatCode, Substat>()
  for (let i = 0; i < lines.length; i++) {
    let cand = lines[i]
    // Name and value split over two OCR lines: "Crit DMG" / "24%".
    if (!LINE.test(cand) && statFromName(cand) && i + 1 < lines.length && NUMBER_ONLY.test(lines[i + 1])) {
      cand = `${cand} ${lines[i + 1]}`
      i++
    }
    const m = LINE.exec(cand)
    if (!m) continue
    const code = statFromName(m[1])
    const value = parseFloat(m[2].replace(',', '.'))
    if (code && !Number.isNaN(value) && !out.has(code)) out.set(code, { code, value, percent: !!m[3] })
  }
  return [...out.values()]
}

/** Tie-break rank: ATK, then CD, then PEN, then everything else. */
const rank = (c: StatCode) => (c === 'ATK' ? 0 : c === 'CD' ? 1 : c === 'PEN' ? 2 : 3)

/** Auto tag: codes of the two highest-value distinct substats, e.g. `ATK-CD`. */
export function autoTag(substats: Substat[]): string {
  const seen = new Set<StatCode>()
  return substats
    .filter((s) => !seen.has(s.code) && !!seen.add(s.code))
    .sort((a, b) => b.value - a.value || rank(a.code) - rank(b.code))
    .slice(0, 2)
    .map((s) => s.code)
    .join('-')
}

/** Gear type from a popup subtitle such as "Strength Helmet" or "Agility Boots". */
export function parseGearType(text: string): GearType | null {
  const words = new Set(text.toLowerCase().split(/[^a-z]+/).filter(Boolean))
  if (words.has('weapon')) return 'Weapon'
  if (words.has('helmet') || words.has('hat')) return 'Helmet'
  if (words.has('armor') || words.has('armour') || words.has('robe')) return 'Armor'
  if (words.has('boots') || words.has('boot')) return 'Boots'
  return null
}

/** Class from a subtitle such as "Strength Helmet" (used to suggest the board). */
export function parseClass(text: string): 'STR' | 'AGI' | 'INT' | null {
  const t = text.toLowerCase()
  if (/strength/.test(t)) return 'STR'
  if (/agility/.test(t)) return 'AGI'
  if (/intelligence/.test(t)) return 'INT'
  return null
}

export const formatSubstat = (s: Substat) => `${s.code} ${s.value}${s.percent ? '%' : ''}`
