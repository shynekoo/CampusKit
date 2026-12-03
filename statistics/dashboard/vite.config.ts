// SPDX-License-Identifier: MPL-2.0
import { defineConfig, type Connect } from 'vite'
import vue from '@vitejs/plugin-vue'

const proxy: Connect.NextHandleFunction = async (req, res, next) => {
  const action = req.url === '/api/summary' ? 'summary' : req.url === '/api/health' ? 'health' : null
  if (!action) return next()
  res.setHeader('Cache-Control', 'no-store')
  res.setHeader('Content-Type', 'application/json; charset=utf-8')
  if (req.method !== 'GET' || req.headers['sec-fetch-site'] === 'cross-site' ||
      !/^(localhost|127\.0\.0\.1)(:\d+)?$/.test(req.headers.host || '')) {
    res.statusCode = 403
    return void res.end(JSON.stringify({ error: 'forbidden' }))
  }
  try {
    const endpoint = new URL(process.env.CAMPUSKIT_STATS_URL || '')
    const token = process.env.CAMPUSKIT_STATS_ADMIN_TOKEN || ''
    if (endpoint.protocol !== 'https:' || endpoint.username || endpoint.password ||
        endpoint.search || endpoint.hash || !/^[0-9a-f]{64}$/.test(token)) {
      throw new Error('invalid configuration')
    }
    const response = await fetch(endpoint, {
      method: 'POST', redirect: 'error', signal: AbortSignal.timeout(12000),
      headers: { 'Content-Type': 'application/json', Authorization: 'Bearer ' + token },
      body: JSON.stringify({ type: action })
    })
    res.statusCode = response.status
    res.end(await response.text())
  } catch {
    res.statusCode = 503
    res.end(JSON.stringify({ error: 'service_unavailable' }))
  }
}

export default defineConfig({
  plugins: [vue(), {
    name: 'local-statistics-proxy',
    configureServer(server) { server.middlewares.use(proxy) },
    configurePreviewServer(server) { server.middlewares.use(proxy) }
  }],
  server: { host: '127.0.0.1', cors: false },
  preview: { host: '127.0.0.1', cors: false }
})
