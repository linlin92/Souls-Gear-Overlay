import { createWorker, type Worker } from 'tesseract.js'

let worker: Promise<Worker> | null = null
const abs = (p: string) => new URL(p, document.baseURI).href

/** Fully self-hosted tesseract: worker, wasm core and language data all come from ./ocr/. */
function getWorker() {
  worker ??= createWorker('eng', 1, {
    workerPath: abs('ocr/worker.min.js'),
    corePath: abs('ocr/'),
    langPath: abs('ocr/'),
    gzip: true,
  }).catch((e) => {
    worker = null // don't cache a failed init; let the next scan retry
    throw e
  })
  return worker
}

export async function recognize(file: File): Promise<string> {
  const w = await getWorker()
  const { data } = await w.recognize(file)
  return data.text
}
