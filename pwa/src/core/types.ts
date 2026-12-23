export type StatCode = 'CR' | 'CD' | 'ATK' | 'CC' | 'PR' | 'MR' | 'CRes' | 'ACC' | 'DO' | 'HP' | 'DEF' | 'PEN'
export type GearType = 'Weapon' | 'Helmet' | 'Armor' | 'Boots'
export type ClassId = 'STR' | 'AGI' | 'INT'
export type PageId = 'Top' | 'Bot'

export const CLASSES: ClassId[] = ['STR', 'AGI', 'INT']
export const PAGES: PageId[] = ['Top', 'Bot']
export const GEAR_TYPES: GearType[] = ['Weapon', 'Helmet', 'Armor', 'Boots']
export const SLOT_COUNT = 20
export const COLS = 5

export interface Substat {
  code: StatCode
  value: number
  percent: boolean
}

export interface Gear {
  type: GearType | null
  substats: Substat[]
  /** Auto tag, recomputed from substats. */
  tag: string
  /** Manual override; survives substat edits. */
  customTag?: string
}

export type BoardKey = `${ClassId}-${PageId}`
export const boardKey = (c: ClassId, p: PageId): BoardKey => `${c}-${p}`

export interface Preset {
  id: string
  name: string
  /** board -> slot numbers (1..20) included in this preset */
  members: Partial<Record<BoardKey, number[]>>
}

export interface Profile {
  id: string
  name: string
  /** board -> slot number -> gear */
  gear: Partial<Record<BoardKey, Record<number, Gear>>>
  presets: Preset[]
  activePresetId: string | null
}

export interface AppData {
  version: 1
  activeProfileId: string
  profiles: Profile[]
}
