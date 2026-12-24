import { useEffect, useMemo, useRef, useState } from 'react'
import {
  CLASSES, COLS, GEAR_TYPES, PAGES, SLOT_COUNT,
  type AppData, type ClassId, type Gear, type GearType, type PageId, type Profile, type Substat, type StatCode,
} from './core/types'
import {
  activePreset, describeSlots, exportJson, firstEmptySlot, gearLabel, getGear, importJson, loadData,
  makeGear, matchingSlots, newProfile, saveData, uid,
} from './core/model'
import { formatSubstat, parseClass, parseGearType, parseSubstats, STAT_LABELS } from './core/parser'
import { classIcon, gearIcon } from './theme'
import { recognize } from './ocr'
import { drawCard, PipController } from './pip'

type Tab = 'Board' | 'Library' | 'Presets'
const STAT_CODES: StatCode[] = ['ATK', 'CD', 'CR', 'PEN', 'HP', 'DEF', 'CC', 'CRes', 'PR', 'MR', 'ACC', 'DO']
const slots = Array.from({ length: SLOT_COUNT }, (_, i) => i + 1)

export function App() {
  const [data, setData] = useState<AppData>(loadData)
  const [tab, setTab] = useState<Tab>('Board')
  const [cls, setCls] = useState<ClassId>('STR')
  const [page, setPage] = useState<PageId>('Top')
  const [edit, setEdit] = useState<{ cls: ClassId; page: PageId; slot: number } | null>(null)
  const [scan, setScan] = useState(false)
  const [pipMsg, setPipMsg] = useState('')
  const [pipOn, setPipOn] = useState(false)
  const pip = useRef<PipController | undefined>(undefined)

  useEffect(() => saveData(data), [data])
  const profile = data.profiles.find((p) => p.id === data.activeProfileId) ?? data.profiles[0]
  const update = (fn: (p: Profile) => void) =>
    setData((d) => {
      const profiles = d.profiles.map((p) => {
        if (p.id !== profile.id) return p
        const c = structuredClone(p); fn(c); return c
      })
      return { ...d, profiles }
    })
  const preset = activePreset(profile)

  // Keep the PiP card in sync with preset / class / page / gear changes.
  useEffect(() => {
    pip.current?.setPainter(() => {
      const ctx = pip.current!.canvas.getContext('2d')!
      drawCard(ctx, profile, preset, cls, page)
    })
  }, [profile, preset, cls, page])

  useEffect(() => () => { pip.current?.dispose(); pip.current = undefined }, [])

  const stopPip = () => pip.current?.stop()
  const startPip = async () => {
    setPipMsg('')
    try {
      pip.current ??= new PipController(setPipOn)
      pip.current.setPainter(() => drawCard(pip.current!.canvas.getContext('2d')!, profile, preset, cls, page))
      await pip.current.start()
    } catch (e) {
      setPipMsg(`Couldn't open Picture-in-Picture: ${(e as Error).message || 'blocked by this browser'}`)
    }
  }

  return (
    <div className="app">
      <header>
        <h1>SOULS Gear Presets</h1>
        <ProfilePicker data={data} setData={setData} />
      </header>
      {tab === 'Board' && (
        <BoardTab {...{ profile, preset, cls, page, setCls, setPage, pipMsg, pipOn }}
          onSlot={(s) => setEdit({ cls, page, slot: s })} onScan={() => setScan(true)} onPip={pipOn ? stopPip : startPip} />
      )}
      {tab === 'Library' && <LibraryTab profile={profile} onEdit={(c, p, s) => setEdit({ cls: c, page: p, slot: s })} />}
      {tab === 'Presets' && <PresetsTab profile={profile} update={update} />}
      <About data={data} setData={setData} />
      <nav className="tabbar">
        {(['Board', 'Library', 'Presets'] as Tab[]).map((t) => (
          <button key={t} className={tab === t ? 'on' : ''} onClick={() => setTab(t)}>{t}</button>
        ))}
      </nav>
      {edit && <SlotSheet key={`${edit.cls}${edit.page}${edit.slot}`} {...edit} profile={profile} update={update} onClose={() => setEdit(null)} />}
      {scan && <ScanSheet profile={profile} update={update} cls={cls} page={page} onClose={() => setScan(false)} />}
    </div>
  )
}

function ProfilePicker({ data, setData }: { data: AppData; setData: React.Dispatch<React.SetStateAction<AppData>> }) {
  const cur = data.profiles.find((p) => p.id === data.activeProfileId)!
  const act = (a: 'add' | 'rename' | 'delete') => {
    if (a === 'add') {
      const name = prompt('New account name?')?.trim()
      if (!name) return
      const p = newProfile(name)
      setData((d) => ({ ...d, profiles: [...d.profiles, p], activeProfileId: p.id }))
    } else if (a === 'rename') {
      const name = prompt('Rename account', cur.name)?.trim()
      if (name) setData((d) => ({ ...d, profiles: d.profiles.map((p) => (p.id === cur.id ? { ...p, name } : p)) }))
    } else if (data.profiles.length > 1 && confirm(`Delete account "${cur.name}" and all its gear?`)) {
      setData((d) => {
        const profiles = d.profiles.filter((p) => p.id !== cur.id)
        return { ...d, profiles, activeProfileId: profiles[0].id }
      })
    }
  }
  return (
    <div className="row">
      <select value={cur.id} onChange={(e) => setData((d) => ({ ...d, activeProfileId: e.target.value }))} aria-label="Account">
        {data.profiles.map((p) => <option key={p.id} value={p.id}>{p.name}</option>)}
      </select>
      <button onClick={() => act('add')} aria-label="Add account">＋</button>
      <button onClick={() => act('rename')} aria-label="Rename account">✎</button>
      <button className="danger" disabled={data.profiles.length < 2} onClick={() => act('delete')} aria-label="Delete account">🗑</button>
    </div>
  )
}

function GearTile({ cls, gear, slot, hit, onClick }: { cls: ClassId; gear?: Gear; slot: number; hit?: boolean; onClick: () => void }) {
  const icon = gear ? gearIcon(cls, gear.type) : null
  return (
    <button className={`slot ${gear ? 'gold' : ''} ${hit ? 'hit' : ''}`} onClick={onClick} aria-label={`Slot ${slot}`}>
      <span className="badge">#{slot}</span>
      {icon && <img src={icon} alt="" />}
      {gear && <span className="pill">{gearLabel(gear) || '—'}</span>}
    </button>
  )
}

function BoardTab(p: {
  profile: Profile; preset: ReturnType<typeof activePreset>; cls: ClassId; page: PageId
  setCls: (c: ClassId) => void; setPage: (c: PageId) => void; pipMsg: string; pipOn: boolean
  onSlot: (s: number) => void; onScan: () => void; onPip: () => void
}) {
  const board = `${p.cls}-${p.page}` as const
  const gear = getGear(p.profile, board)
  const hits = matchingSlots(p.preset, p.profile, board)
  return (
    <>
      <div className="seg">{CLASSES.map((c) => <button key={c} className={p.cls === c ? 'on' : ''} onClick={() => p.setCls(c)}>{c}</button>)}</div>
      <div className="seg" style={{ marginTop: 8 }}>{PAGES.map((c) => <button key={c} className={p.page === c ? 'on' : ''} onClick={() => p.setPage(c)}>{c}</button>)}</div>
      <div className="card">
        <h2>{p.preset ? p.preset.name : 'No active preset'}</h2>
        <div className="muted">{p.preset ? `${hits.length} ${hits.length === 1 ? 'match' : 'matches'} on ${p.cls} ${p.page}` : 'Create one in the Presets tab.'}</div>
        {hits.length > 0 && <div style={{ marginTop: 6, color: 'var(--match)' }}>Slots: {describeSlots(hits, p.profile, board)}</div>}
      </div>
      <div className="row">
        <button className="primary grow" onClick={p.onScan}>+ Scan Screenshots (OCR)</button>
        <button className={`grow ${p.pipOn ? 'danger' : ''}`} onClick={p.onPip}>{p.pipOn ? 'Stop PiP' : 'Float PiP Card'}</button>
      </div>
      {p.pipMsg && <p className="err">{p.pipMsg}</p>}
      <div className="grid" style={{ marginTop: 12 }}>
        {slots.map((s) => <GearTile key={s} cls={p.cls} gear={gear[s]} slot={s} hit={hits.includes(s)} onClick={() => p.onSlot(s)} />)}
      </div>
    </>
  )
}

function LibraryTab({ profile, onEdit }: { profile: Profile; onEdit: (c: ClassId, p: PageId, s: number) => void }) {
  const rows = CLASSES.flatMap((c) => PAGES.flatMap((pg) =>
    Object.entries(getGear(profile, `${c}-${pg}`)).map(([s, g]) => ({ c, pg, s: Number(s), g }))))
  return (
    <div className="card">
      <h2>Library · {rows.length} pieces</h2>
      {rows.length === 0 && <div className="muted">No gear mapped yet. Scan screenshots on the Board tab.</div>}
      {rows.map(({ c, pg, s, g }) => (
        <div key={`${c}${pg}${s}`} className="item" onClick={() => onEdit(c, pg, s)}>
          <div className="tile">{gearIcon(c, g.type) && <img src={gearIcon(c, g.type)!} alt="" />}</div>
          <div className="grow" style={{ flex: 1 }}>
            <div><b>#{s}</b> {gearLabel(g)} {g.type && <span className="muted">· {g.type}</span>}</div>
            <div className="muted">{g.substats.map(formatSubstat).join(' · ') || 'No substats'}</div>
          </div>
          <div style={{ textAlign: 'center' }}><img src={classIcon(c)} width={28} alt={c} /><div className="muted">{c} {pg}</div></div>
        </div>
      ))}
    </div>
  )
}

function PresetsTab({ profile, update }: { profile: Profile; update: (fn: (p: Profile) => void) => void }) {
  const [open, setOpen] = useState<string | null>(null)
  const add = () => {
    const name = prompt('Preset name?')?.trim()
    if (!name) return
    const id = uid()
    update((p) => { p.presets.push({ id, name, members: {} }); p.activePresetId ??= id })
  }
  return (
    <>
      <button className="primary" onClick={add}>+ New preset</button>
      {profile.presets.length === 0 && <p className="muted">No presets yet.</p>}
      {profile.presets.map((pr) => (
        <div className="card" key={pr.id}>
          <div className="row">
            <b style={{ flex: 1 }}>{pr.name}{profile.activePresetId === pr.id && <span style={{ color: 'var(--match)' }}> · active</span>}</b>
            <button onClick={() => update((p) => { p.activePresetId = pr.id })} disabled={profile.activePresetId === pr.id}>Set active</button>
            <button onClick={() => setOpen(open === pr.id ? null : pr.id)}>{open === pr.id ? 'Done' : 'Pieces'}</button>
            <button aria-label="Rename" onClick={() => { const n = prompt('Rename preset', pr.name)?.trim(); if (n) update((p) => { p.presets.find((x) => x.id === pr.id)!.name = n }) }}>✎</button>
            <button className="danger" aria-label="Delete" onClick={() => confirm(`Delete preset "${pr.name}"?`) && update((p) => {
              p.presets = p.presets.filter((x) => x.id !== pr.id)
              if (p.activePresetId === pr.id) p.activePresetId = p.presets[0]?.id ?? null
            })}>🗑</button>
          </div>
          {open === pr.id && <PieceChecklist profile={profile} presetId={pr.id} update={update} />}
        </div>
      ))}
    </>
  )
}

function PieceChecklist({ profile, presetId, update }: { profile: Profile; presetId: string; update: (fn: (p: Profile) => void) => void }) {
  const pr = profile.presets.find((x) => x.id === presetId)!
  const toggle = (b: `${ClassId}-${PageId}`, s: number) => update((p) => {
    const m = p.presets.find((x) => x.id === presetId)!.members
    const set = new Set(m[b] ?? [])
    set.has(s) ? set.delete(s) : set.add(s)
    m[b] = [...set].sort((a, c) => a - c)
  })
  const rows = CLASSES.flatMap((c) => PAGES.flatMap((pg) =>
    Object.entries(getGear(profile, `${c}-${pg}`)).map(([s, g]) => ({ b: `${c}-${pg}` as const, c, pg, s: Number(s), g }))))
  if (!rows.length) return <div className="muted" style={{ marginTop: 8 }}>Map some gear first.</div>
  return (
    <div style={{ marginTop: 8 }}>
      {rows.map(({ b, c, pg, s, g }) => (
        <label key={b + s} className="item">
          <input type="checkbox" checked={(pr.members[b] ?? []).includes(s)} onChange={() => toggle(b, s)} />
          <span>{c} {pg} <b>#{s}</b> {gearLabel(g)} <span className="muted">{g.type ?? ''}</span></span>
        </label>
      ))}
    </div>
  )
}

function Sheet({ title, onClose, children }: { title: string; onClose: () => void; children: React.ReactNode }) {
  return (
    <div className="sheet-bg" onClick={onClose}>
      <div className="sheet" onClick={(e) => e.stopPropagation()}>
        <div className="row" style={{ justifyContent: 'space-between' }}><h2>{title}</h2><button onClick={onClose}>Close</button></div>
        {children}
      </div>
    </div>
  )
}

/** Shared editor for type / substats / custom tag. */
function GearForm({ initial, onSave, onClear, saveLabel = 'Save' }: {
  initial?: Gear; onSave: (g: Gear) => void; onClear?: () => void; saveLabel?: string
}) {
  const [type, setType] = useState<GearType | null>(initial?.type ?? null)
  const [subs, setSubs] = useState<Substat[]>(initial?.substats ?? [])
  const [custom, setCustom] = useState(initial?.customTag ?? '')
  const auto = makeGear(type, subs).tag
  const set = (i: number, patch: Partial<Substat>) => setSubs(subs.map((s, j) => (j === i ? { ...s, ...patch } : s)))
  return (
    <div>
      <div className="row">
        <label className="muted">Type</label>
        <select value={type ?? ''} onChange={(e) => setType((e.target.value || null) as GearType | null)}>
          <option value="">—</option>
          {GEAR_TYPES.map((t) => <option key={t}>{t}</option>)}
        </select>
      </div>
      <h2 style={{ marginTop: 12 }}>Substats</h2>
      {subs.map((s, i) => (
        <div className="sub" key={i}>
          <select value={s.code} onChange={(e) => set(i, { code: e.target.value as StatCode })}>{STAT_CODES.map((c) => <option key={c} value={c}>{c} – {STAT_LABELS[c]}</option>)}</select>
          <input className="num" type="text" inputMode="decimal" value={String(s.value)}
            onChange={(e) => { const v = parseFloat(e.target.value.replace(',', '.')); set(i, { value: Number.isNaN(v) ? 0 : v }) }} />
          <label className="muted"><input type="checkbox" checked={s.percent} onChange={(e) => set(i, { percent: e.target.checked })} />%</label>
          <button className="danger" onClick={() => setSubs(subs.filter((_, j) => j !== i))}>✕</button>
        </div>
      ))}
      <button onClick={() => setSubs([...subs, { code: 'ATK', value: 0, percent: false }])}>+ Substat</button>
      <div className="row" style={{ marginTop: 12 }}>
        <label className="muted">Custom tag</label>
        <input type="text" value={custom} placeholder={auto || 'auto'} onChange={(e) => setCustom(e.target.value)} />
      </div>
      <div className="muted">Auto tag: {auto || '—'}</div>
      <div className="row" style={{ marginTop: 14 }}>
        <button className="primary" onClick={() => onSave(makeGear(type, subs, custom.trim() || undefined))}>{saveLabel}</button>
        {onClear && <button className="danger" onClick={onClear}>Clear slot</button>}
      </div>
    </div>
  )
}

function SlotSheet({ cls, page, slot, profile, update, onClose }: {
  cls: ClassId; page: PageId; slot: number; profile: Profile; update: (fn: (p: Profile) => void) => void; onClose: () => void
}) {
  const b = `${cls}-${page}` as const
  const cur = getGear(profile, b)[slot]
  const put = (g: Gear | null) => update((p) => {
    const m = (p.gear[b] ??= {})
    if (g) m[slot] = g; else delete m[slot]
  })
  return (
    <Sheet title={`${cls} ${page} · #${slot}`} onClose={onClose}>
      {!cur && <p className="muted">Empty slot — fill it in manually or use Scan Screenshots.</p>}
      <GearForm initial={cur} onSave={(g) => { put(g); onClose() }}
        onClear={cur ? () => { if (confirm(`Clear slot #${slot}?`)) { put(null); onClose() } } : undefined} />
    </Sheet>
  )
}

interface QItem { id: string; name: string; status: 'ocr' | 'done' | 'error'; reason?: string; gear?: Gear; slot: number | null; cls: ClassId | null; edit: boolean; saved: boolean }

function ScanSheet({ profile, update, cls, page, onClose }: {
  profile: Profile; update: (fn: (p: Profile) => void) => void; cls: ClassId; page: PageId; onClose: () => void
}) {
  const [items, setItems] = useState<QItem[]>([])
  const [busy, setBusy] = useState(false)
  const b = `${cls}-${page}` as const
  const taken = useMemo(() => new Set(items.filter((i) => i.saved).map((i) => i.slot)), [items])

  const onFiles = async (files: File[]) => {
    if (!files.length) return
    setBusy(true)
    const fresh: QItem[] = [...files].map((f) => ({ id: uid(), name: f.name, status: 'ocr', slot: null, cls: null, edit: false, saved: false }))
    setItems((x) => [...x, ...fresh])
    for (let i = 0; i < fresh.length; i++) {
      const id = fresh[i].id
      try {
        const text = await recognize(files[i])
        const gear = makeGear(parseGearType(text), parseSubstats(text))
        setItems((x) => x.map((it) => (it.id === id ? { ...it, status: 'done', gear, cls: parseClass(text) } : it)))
      } catch (e) {
        const reason = (e instanceof Error ? e.message : String(e)).slice(0, 120)
        setItems((x) => x.map((it) => (it.id === id ? { ...it, status: 'error', reason } : it)))
      }
    }
    setBusy(false)
  }
  // Suggest next empty slot (skipping ones already saved/queued) for items with no choice.
  const suggest = (): number | null => {
    const used = new Set([...taken, ...items.map((i) => i.slot)])
    for (const s of slots) if (!getGear(profile, b)[s] && !used.has(s)) return s
    return firstEmptySlot(profile, b)
  }
  const patch = (id: string, p: Partial<QItem>) => setItems((x) => x.map((it) => (it.id === id ? { ...it, ...p } : it)))
  const save = (it: QItem) => {
    const slot = it.slot ?? suggest()
    if (!slot || !it.gear) return
    if (getGear(profile, b)[slot] && !confirm(`Slot #${slot} already holds ${gearLabel(getGear(profile, b)[slot])}. Overwrite it?`)) return
    update((p) => { (p.gear[b] ??= {})[slot] = it.gear! })
    patch(it.id, { saved: true, slot })
  }

  return (
    <Sheet title={`Scan → ${cls} ${page}`} onClose={onClose}>
      <p className="muted">Pick one or more gear-popup screenshots. Text recognition runs on this device; nothing is uploaded.</p>
      <input type="file" accept="image/*" multiple disabled={busy} onChange={(e) => { const picked = Array.from(e.target.files ?? []); e.target.value = ''; onFiles(picked) }} />
      {items.map((it) => (
        <div className="card" key={it.id}>
          <div className="muted">{it.name}</div>
          {it.status === 'ocr' && <div>Reading… (first run loads the OCR engine)</div>}
          {it.status === 'error' && <div className="err">Couldn't read this image{it.reason ? ` (${it.reason})` : ''}.</div>}
          {it.status === 'done' && it.gear && (
            <>
              <div><b>{it.gear.type ?? 'Unknown type'}</b>{it.cls && <span className="muted"> · {it.cls}{it.cls !== cls ? ' (differs from current board)' : ''}</span>} → <b>{gearLabel(it.gear) || '—'}</b></div>
              <div className="muted">{it.gear.substats.map(formatSubstat).join(' · ') || 'No Refinement substats found — edit manually'}</div>
              {it.edit && <GearForm initial={it.gear} saveLabel="Apply" onSave={(g) => patch(it.id, { gear: g, edit: false })} />}
              <div className="row" style={{ marginTop: 8 }}>
                <label className="muted">Slot</label>
                <select value={it.slot ?? suggest() ?? ''} disabled={it.saved} onChange={(e) => patch(it.id, { slot: Number(e.target.value) })}>
                  {slots.map((s) => <option key={s} value={s}>#{s}{getGear(profile, b)[s] ? ' (occupied)' : ''}</option>)}
                </select>
                <button onClick={() => patch(it.id, { edit: !it.edit })} disabled={it.saved}>Edit</button>
                <button className="primary" disabled={it.saved} onClick={() => save(it)}>{it.saved ? 'Saved ✓' : 'Save'}</button>
              </div>
            </>
          )}
        </div>
      ))}
    </Sheet>
  )
}

function About({ data, setData }: { data: AppData; setData: React.Dispatch<React.SetStateAction<AppData>> }) {
  const file = useRef<HTMLInputElement>(null)
  const [msg, setMsg] = useState('')
  const doExport = () => {
    const a = document.createElement('a')
    a.href = URL.createObjectURL(new Blob([exportJson(data)], { type: 'application/json' }))
    a.download = 'souls-gear-backup.json'
    a.click()
    setTimeout(() => URL.revokeObjectURL(a.href), 1000)
  }
  const doImport = async (f?: File) => {
    if (!f) return
    try {
      const d = importJson(await f.text())
      if (!confirm(`Replace all current data with this backup (${d.profiles.length} account(s))?`)) return
      setData(d); setMsg('Backup restored.')
    } catch (e) { setMsg((e as Error).message) }
  }
  return (
    <div className="card">
      <h2>Backup</h2>
      <div className="row">
        <button onClick={doExport}>Export JSON</button>
        <button onClick={() => file.current?.click()}>Import JSON</button>
        <input ref={file} type="file" accept="application/json,.json" hidden onChange={(e) => { doImport(e.target.files?.[0]); e.target.value = '' }} />
      </div>
      {msg && <div className="muted" style={{ marginTop: 6 }}>{msg}</div>}
      <p className="footer">
        Made by Lin — an unofficial fan-made tool, not affiliated with SOULS or Habby. Information shown is for reference purposes only; always refer to in-game details for the latest and most accurate information. Operates 100% locally on your device after loading; no screenshots or data are uploaded.
        <br />Font: Roboto (<a href="licenses/LICENSE-Roboto-Apache2.txt" style={{ color: 'var(--primary)' }}>Apache License 2.0</a>)
      </p>
    </div>
  )
}
