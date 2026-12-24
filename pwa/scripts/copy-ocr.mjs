// Copies tesseract worker, wasm cores and English data into public/ocr so OCR is fully self-hosted.
import { copyFileSync, mkdirSync, readdirSync } from 'node:fs'
const out = 'public/ocr'
mkdirSync(out, { recursive: true })
copyFileSync('node_modules/tesseract.js/dist/worker.min.js', `${out}/worker.min.js`)
const core = 'node_modules/tesseract.js-core'
for (const f of readdirSync(core)) {
  if (/-lstm\.(js|wasm|wasm\.js)$/.test(f)) copyFileSync(`${core}/${f}`, `${out}/${f}`)
}
copyFileSync('node_modules/@tesseract.js-data/eng/4.0.0_best_int/eng.traineddata.gz', `${out}/eng.traineddata.gz`)
