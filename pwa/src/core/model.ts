import { autoTag, STAT_LABELS } from './parser'
import {
  type AppData, type BoardKey, type Gear, type Preset, type Profile, type Substat,
  CLASSES, GEAR_TYPES, PAGES, SLOT_COUNT, boardKey,
} from './types'

export const uid = () => Math.random().toString(36).slice(2, 10) + Date.now().toString(36)

export const newProfile = (name: string): Profile => ({ id: uid(), name, gear: {}, presets: [], activePresetId: null })
export const newData = (): AppData => {
  const p = newProfile('Main')
  return { version: 1, activeProfileId: p.id, profiles: [p] }
}

export const makeGear = (type: Gear['type'], substats: Substat[], customTag?: string): Gear => ({
  type, substats, tag: autoTag(substats), ...(customTag ? { customTag } : {}),
})
export const gearLabel = (g: Gear) => g.customTag?.trim() || g.tag

export const getGear = (p: Profile, b: BoardKey): Record<number, Gear> => p.gear[b] ?? {}
export const firstEmptySlot = (p: Profile, b: BoardKey, from = 1): number | null => {
  const g = getGear(p, b)
  for (let i = 0; i < SLOT_COUNT; i++) {
    const s = ((from - 1 + i) % SLOT_COUNT) + 1
    if (!g[s]) return s
  }
  return null
}

/** Mapped slots of the board that belong to the preset, ascending. */
export function matchingSlots(preset: Preset | null | undefined, p: Profile, b: BoardKey): number[] {
  if (!preset) return []
  const g = getGear(p, b)
  return (preset.members[b] ?? []).filter((s) => !!g[s]).sort((a, c) => a - c)
}

export const activePreset = (p: Profile) => p.presets.find((x) => x.id === p.activePresetId) ?? null

export function describeSlots(slots: number[], p: Profile, b: BoardKey): string {
  const g = getGear(p, b)
  return slots.map((s) => `#${s} ${gearLabel(g[s])}`).join(' · ')
}

// ---- JSON backup ----
export const exportJson = (d: AppData) => JSON.stringify(d, null, 2)

const BOARDS: BoardKey[] = CLASSES.flatMap((c) => PAGES.map((p) => boardKey(c, p)))
const MAX_TEXT = 200
const str = (v: unknown, max = MAX_TEXT) => (typeof v === 'string' ? v.slice(0, max) : null)
const isSlot = (n: unknown): n is number => Number.isInteger(n) && (n as number) >= 1 && (n as number) <= SLOT_COUNT

const isObj = (v: unknown): v is Record<string, any> => !!v && typeof v === 'object' && !Array.isArray(v)

/** Validates and sanitizes a backup; throws with a readable message on bad input. */
export function importJson(text: string): AppData {
  let raw: unknown
  try { raw = JSON.parse(text) } catch { throw new Error('Not valid JSON') }
  if (!isObj(raw) || raw.version !== 1 || !Array.isArray(raw.profiles) || raw.profiles.length === 0)
    throw new Error('Not a SOULS gear backup')
  const profiles: Profile[] = raw.profiles.map((rp: any): Profile => {
    if (!isObj(rp) || typeof rp.id !== 'string' || typeof rp.name !== 'string') throw new Error('Bad profile entry')
    const gear: Profile['gear'] = {}
    for (const bk of BOARDS) {
      const slots = isObj(rp.gear) && isObj(rp.gear[bk]) ? rp.gear[bk] : null
      if (!slots) continue
      const m: Record<number, Gear> = {}
      for (const [s, g] of Object.entries(slots)) {
        const n = Number(s)
        if (!isSlot(n) || !isObj(g)) continue
        const substats: Substat[] = (Array.isArray(g.substats) ? g.substats : []).slice(0, 10)
          .filter((x: any) => isObj(x) && typeof x.code === 'string' && Object.prototype.hasOwnProperty.call(STAT_LABELS, x.code) && Number.isFinite(x.value))
          .map((x: any) => ({ code: x.code, value: x.value, percent: !!x.percent }))
        const type = GEAR_TYPES.includes(g.type) ? g.type : null
        m[n] = makeGear(type, substats, str(g.customTag) ?? undefined)
      }
      gear[bk] = m
    }
    const presets: Preset[] = (Array.isArray(rp.presets) ? rp.presets : [])
      .filter((x: any) => isObj(x) && typeof x.id === 'string' && typeof x.name === 'string')
      .map((x: any): Preset => {
        const members: Preset['members'] = {}
        for (const bk of BOARDS) {
          const arr = isObj(x.members) ? x.members[bk] : null
          if (Array.isArray(arr)) members[bk] = [...new Set<number>(arr.filter(isSlot))]
        }
        return { id: x.id.slice(0, MAX_TEXT), name: x.name.slice(0, MAX_TEXT), members }
      })
    const active = presets.some((x) => x.id === rp.activePresetId) ? rp.activePresetId : null
    return { id: rp.id.slice(0, MAX_TEXT), name: rp.name.slice(0, MAX_TEXT), gear, presets, activePresetId: active }
  })
  const activeProfileId = profiles.some((p) => p.id === raw.activeProfileId) ? raw.activeProfileId : profiles[0].id
  return { version: 1, activeProfileId, profiles }
}

const KEY = 'souls-gear-pwa-v1'
export function loadData(): AppData {
  try {
    const t = localStorage.getItem(KEY)
    if (t) return importJson(t)
  } catch { /* fall through to fresh data */ }
  return newData()
}
export const saveData = (d: AppData) => {
  try { localStorage.setItem(KEY, exportJson(d)) } catch { /* storage full/blocked */ }
}
