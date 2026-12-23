export const C = {
  bg: '#0E1117', surface: '#161B22', surfaceVariant: '#1F2633', outline: '#384454',
  text: '#F3F6FA', textSecondary: '#A8B3C4', primary: '#2F81F7', match: '#4ADE80', danger: '#F85149',
  goldA: '#F2C94C', goldB: '#C68B17', goldBorder: '#FFE899', matchPill: '#10763C', matchBorder: '#86EFAC',
}
const SPRITE = { Weapon: 'weapon', Helmet: 'hat', Armor: 'robe', Boots: 'boots' } as const
export const gearIcon = (cls: string, type: keyof typeof SPRITE | null) =>
  type ? `icons/ic_gear_${cls.toLowerCase()}_${SPRITE[type]}.png` : null
export const classIcon = (cls: string) => `icons/ic_class_${cls.toLowerCase()}.png`
