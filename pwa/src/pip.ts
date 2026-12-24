import { C } from './theme'
import { getGear, gearLabel, matchingSlots } from './core/model'
import { COLS, SLOT_COUNT, type BoardKey, type ClassId, type PageId, type Preset, type Profile } from './core/types'

export const PIP_W = 640
export const PIP_H = 380

export function drawCard(ctx: CanvasRenderingContext2D, profile: Profile, preset: Preset | null, cls: ClassId, page: PageId) {
  const board: BoardKey = `${cls}-${page}`
  const gear = getGear(profile, board)
  const hits = matchingSlots(preset, profile, board)
  ctx.fillStyle = C.bg
  ctx.fillRect(0, 0, PIP_W, PIP_H)
  ctx.textBaseline = 'middle'
  ctx.font = 'bold 24px Roboto, sans-serif'
  ctx.fillStyle = C.text
  ctx.textAlign = 'left'
  ctx.fillText(`${preset?.name ?? 'No active preset'} · ${cls} ${page}`, 16, 26)

  const gx = 16, gy = 54, gap = 6
  const cw = (PIP_W - 32 - gap * (COLS - 1)) / COLS
  const ch = 52
  for (let i = 0; i < SLOT_COUNT; i++) {
    const slot = i + 1
    const x = gx + (i % COLS) * (cw + gap), y = gy + Math.floor(i / COLS) * (ch + gap)
    const hit = hits.includes(slot)
    ctx.fillStyle = hit ? C.matchPill : C.surfaceVariant
    ctx.strokeStyle = hit ? C.matchBorder : C.outline
    ctx.lineWidth = 2
    ctx.beginPath(); ctx.roundRect(x, y, cw, ch, 8); ctx.fill(); ctx.stroke()
    ctx.textAlign = 'center'
    if (hit) {
      ctx.font = 'bold 14px Roboto, sans-serif'; ctx.fillStyle = '#FACC15'
      ctx.fillText(`#${slot}`, x + cw / 2, y + 15)
      ctx.font = 'bold 18px Roboto, sans-serif'; ctx.fillStyle = '#FFFFFF'
      ctx.fillText(gearLabel(gear[slot]), x + cw / 2, y + 36, cw - 8)
    } else {
      ctx.font = '16px Roboto, sans-serif'; ctx.fillStyle = C.textSecondary
      ctx.fillText(`#${slot}`, x + cw / 2, y + ch / 2)
    }
  }
  ctx.textAlign = 'left'
  ctx.font = '18px Roboto, sans-serif'
  ctx.fillStyle = C.textSecondary
  ctx.fillText(hits.length ? `Tap ${hits.map((s) => `#${s}`).join(', ')} in SOULS` : 'No matching pieces on this board', 16, PIP_H - 18, PIP_W - 32)
}

type PipVideo = HTMLVideoElement & {
  webkitSetPresentationMode?: (m: string) => void
  webkitSupportsPresentationMode?: (m: string) => boolean
  webkitPresentationMode?: string
}

/** Owns the offscreen canvas + hidden video that drive the PiP window. */
export class PipController {
  readonly canvas = document.createElement('canvas')
  readonly video = document.createElement('video') as PipVideo
  private timer: number | null = null
  private redraw: (() => void) | null = null
  private onChange: (active: boolean) => void
  private disposed = false
  private active = false

  constructor(onChange: (active: boolean) => void = () => {}) {
    this.onChange = onChange
    this.canvas.width = PIP_W
    this.canvas.height = PIP_H
    this.video.autoplay = true
    this.video.muted = true
    this.video.playsInline = true
    this.video.setAttribute('playsinline', '')
    this.video.setAttribute('webkit-playsinline', '')
    this.video.style.cssText = 'position:fixed;width:1px;height:1px;opacity:0;pointer-events:none;bottom:0;left:0'
    document.body.appendChild(this.video)
    this.video.addEventListener('enterpictureinpicture', this.onEnter)
    this.video.addEventListener('leavepictureinpicture', this.onLeave)
    this.video.addEventListener('webkitpresentationmodechanged', this.onWebkitMode)
    document.addEventListener('visibilitychange', this.onVisibility)
    // Pre-warm so readyState >= HAVE_METADATA before the user taps (PiP must be requested synchronously).
    this.warm()
    // Autoplay may be deferred until a gesture: retry on first interaction.
    document.addEventListener('pointerdown', this.warm, { once: true, capture: true })
    document.addEventListener('touchstart', this.warm, { once: true, capture: true })
  }

  /** Attach the canvas stream and start playback (idempotent, never awaited). */
  private warm = () => {
    const v = this.video
    if (this.disposed) return
    if (!v.srcObject && this.canvas.captureStream) v.srcObject = this.canvas.captureStream(1)
    if (v.srcObject && v.paused) v.play().catch(() => {})
  }

  /** Pause the idle decoder while backgrounded (srcObject stays attached); resume when visible. */
  private onVisibility = () => {
    if (document.hidden) { if (!this.active) this.video.pause() }
    else this.warm()
  }

  private onEnter = () => { this.active = true; this.onChange(true) }
  private onLeave = () => this.stop()
  private onWebkitMode = () => {
    if (this.video.webkitPresentationMode === 'picture-in-picture') { this.active = true; this.onChange(true) }
    else this.stop()
  }

  /** Update the draw callback; also repaints immediately. */
  setPainter(fn: () => void) { this.redraw = fn; fn(); this.warm() }
  repaint() { this.redraw?.() }

  /**
   * Must be called directly from a tap handler: nothing is awaited before the PiP request,
   * so Safari still sees the user gesture. Never retries after an await (activation would be lost).
   */
  async start(): Promise<void> {
    const v = this.video
    if (this.disposed) throw new Error('Picture-in-Picture controller was closed.')
    const standalone = (navigator as Navigator & { standalone?: boolean }).standalone === true ||
      (!!window.matchMedia?.('(display-mode: standalone)').matches && v.webkitSupportsPresentationMode?.('picture-in-picture') === false)
    if (standalone) throw new Error('Open this page in Safari to use Picture-in-Picture — iOS blocks PiP in Home Screen standalone apps.')
    const canStd = !!v.requestPictureInPicture && document.pictureInPictureEnabled !== false
    const canWebkit = !!v.webkitSupportsPresentationMode?.('picture-in-picture') && !!v.webkitSetPresentationMode
    if (!this.canvas.captureStream || (!canStd && !canWebkit))
      throw new Error('This browser does not support canvas Picture-in-Picture.')
    this.repaint()
    this.warm()
    const warming = new Error('Warming up video — tap Float PiP Card once more.')
    if (v.readyState < 1) throw warming // keep srcObject so the next tap is synchronous
    try {
      if (canWebkit) v.webkitSetPresentationMode!('picture-in-picture')
      else await v.requestPictureInPicture()
    } catch (e) {
      if ((e as Error).name === 'InvalidStateError') throw warming
      throw e
    }
    // Low-frequency keepalive (state changes repaint via setPainter) while PiP is active.
    this.active = true
    this.timer ??= window.setInterval(() => this.repaint(), 10000)
    this.onChange(true)
  }

  /** Leaves PiP and stops the keepalive timer; the stream stays attached so re-opening is instant. */
  stop() {
    const v = this.video
    this.active = false
    if (this.timer !== null) { clearInterval(this.timer); this.timer = null }
    try {
      if (document.pictureInPictureElement === v) void document.exitPictureInPicture().catch(() => {})
      else if (v.webkitPresentationMode === 'picture-in-picture') v.webkitSetPresentationMode?.('inline')
    } catch { /* already closed */ }
    v.pause() // keep srcObject so readyState stays >= 1; start() replays synchronously
    this.onChange(false)
  }

  dispose() {
    this.disposed = true
    this.stop()
    document.removeEventListener('visibilitychange', this.onVisibility)
    document.removeEventListener('pointerdown', this.warm, { capture: true })
    document.removeEventListener('touchstart', this.warm, { capture: true })
    const stream = this.video.srcObject as MediaStream | null
    this.video.srcObject = null
    stream?.getTracks().forEach((t) => t.stop())
    this.video.pause()
    this.video.removeEventListener('enterpictureinpicture', this.onEnter)
    this.video.removeEventListener('leavepictureinpicture', this.onLeave)
    this.video.removeEventListener('webkitpresentationmodechanged', this.onWebkitMode)
    this.video.remove()
  }
}
