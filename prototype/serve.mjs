// Private desktop preview. Node 22+, no packages. Run from the repository root.
import { createServer } from 'node:http'
import { readFile } from 'node:fs/promises'
import { extname } from 'node:path'

const origin = 'http://127.0.0.1:4187'
const files = new Set(['index.html', 'ambient.js', 'ambient.css', 'mock.js', 'style.css', 'voice.css', 'voice.js', 'realtime.js'])
const types = {'.html':'text/html', '.js':'text/javascript', '.css':'text/css', '.webp':'image/webp', '.jpg':'image/jpeg', '.mp4':'video/mp4', '.svg':'image/svg+xml'}
const key = process.env.OPENAI_API_KEY
if (!key) throw Error('Set OPENAI_API_KEY in the root .env file.')
let last = 0

createServer(async (req, res) => {
  const fail = status => { res.writeHead(status); res.end() }
  res.setHeader('Cache-Control', 'no-store')
  res.setHeader('X-Frame-Options', 'DENY')
  res.setHeader('Cross-Origin-Resource-Policy', 'same-origin')
  if ('http://' + req.headers.host !== origin) return fail(403)
  const path = req.url.split('?')[0].slice(1) || 'index.html'
  if (req.method === 'POST' && path === 'session') {
    if (req.headers.origin !== origin || req.headers['content-type'] !== 'application/sdp') return fail(403)
    if (Date.now() - last < 2000) return fail(429)
    try {
      let sdp = ''
      for await (const chunk of req) {
        sdp += chunk
        if (sdp.length > 32768) return fail(413)
      }
      if (!sdp.startsWith('v=0') || !sdp.includes('m=audio')) return fail(400)
      last = Date.now()
      const body = new FormData()
      body.set('sdp', sdp)
      body.set('session', JSON.stringify({ type: 'realtime', model: 'gpt-realtime-2.1',
        audio: { output: { voice: 'marin' } } }))
      const reply = await fetch('https://api.openai.com/v1/realtime/calls', {
        method: 'POST', headers: {Authorization: 'Bearer ' + key}, body, signal: AbortSignal.timeout(12000)
      })
      if (!reply.ok) return fail(reply.status)
      res.setHeader('Content-Type', 'application/sdp')
      return res.end(await reply.text())
    } catch { return fail(502) }
  }
  if (req.method !== 'GET' || !(files.has(path) || /^assets\/[\w.-]+\.(jpg|mp4|svg|webp)$/.test(path))) return fail(404)
  try {
    const content = await readFile(new URL(path, import.meta.url))
    res.setHeader('Content-Type', types[extname(path)])
    res.end(content)
  } catch { fail(404) }
}).listen(4187, '127.0.0.1', () => console.log(origin + '/?ambient'))
