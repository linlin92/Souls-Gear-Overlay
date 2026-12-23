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
}

/** Owns the offscreen canvas + hidden video that drive the PiP window. */
export class PipController {
  readonly canvas = document.createElement('canvas')
  readonly video = document.createElement('video') as PipVideo
  private timer: number | null = null
  private redraw: (() => void) | null = null

  constructor() {
    this.canvas.width = PIP_W
    this.canvas.height = PIP_H
    this.video.muted = true
    this.video.playsInline = true
    this.video.setAttribute('playsinline', '')
    this.video.style.cssText = 'position:fixed;width:1px;height:1px;opacity:0;pointer-events:none;bottom:0;left:0'
    document.body.appendChild(this.video)
  }

  /** Update the draw callback; also repaints immediately. */
  setPainter(fn: () => void) { this.redraw = fn; fn() }
  repaint() { this.redraw?.() }

  async start(): Promise<void> {
    const v = this.video
    if (!v.srcObject) {
      if (!this.canvas.captureStream) throw new Error('This browser cannot stream a canvas.')
      v.srcObject = this.canvas.captureStream(1)
    }
    this.repaint()
    await v.play()
    // Keepalive: redraw at 1fps so iOS keeps receiving frames.
    this.timer ??= window.setInterval(() => this.repaint(), 1000)
    if (v.requestPictureInPicture && document.pictureInPictureEnabled !== false) {
      await v.requestPictureInPicture()
    } else if (v.webkitSupportsPresentationMode?.('picture-in-picture') && v.webkitSetPresentationMode) {
      v.webkitSetPresentationMode('picture-in-picture')
    } else {
      throw new Error('Picture-in-Picture is not available in this browser.')
    }
  }
}
