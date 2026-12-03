// SPDX-License-Identifier: MPL-2.0
'use strict'

const { randomUUID } = require('node:crypto')
const assert = require('node:assert/strict')

async function main() {
  const url = new URL(process.env.CAMPUSKIT_STATS_URL)
  const token = process.env.CAMPUSKIT_STATS_ADMIN_TOKEN
  if (url.protocol !== 'https:' || url.username || url.password || url.search ||
      !/^[0-9a-f]{64}$/.test(token || '')) throw new Error('Provide local test endpoint and dashboard credentials')

  async function call(body, authenticate = false) {
    const headers = { 'content-type': 'application/json' }
    if (authenticate) headers.authorization = 'Bearer ' + token
    const response = await fetch(url, {
      method: 'POST', headers, body: JSON.stringify(body), signal: AbortSignal.timeout(15000), redirect: 'error'
    })
    return { status: response.status, body: await response.json() }
  }

  assert.equal((await call({ type: 'summary' })).status, 401)
  const authenticatedHealth = await call({ type: 'health' }, true)
  assert.equal(authenticatedHealth.status, 200)
  assert.equal(authenticatedHealth.body.scope, 'test', 'Smoke tests require an isolated test namespace')
  assert.equal((await call({ type: 'launch' })).status, 400)
  const before = (await call({ type: 'summary' }, true)).body
  const event = {
    type: 'launch', installId: randomUUID(), eventId: randomUUID(), at: Date.now(), starts: 2,
    versionName: 'synthetic-smoke', versionCode: 1, channel: 'beta'
  }
  const results = await Promise.all([call(event), call(event), call(event)])
  assert.deepEqual(results.map(result => result.status), [200, 200, 200])
  assert.equal(results.filter(result => result.body.committed).length, 1)
  assert.equal(results.filter(result => result.body.duplicate).length, 2)
  assert.equal((await call({ ...event, starts: 3 })).status, 409)
  const after = (await call({ type: 'summary' }, true)).body
  assert.equal(after.today.date, before.today.date)
  for (const key of ['active', 'newInstalls']) assert.equal(after.today[key] - before.today[key], 1)
  assert.equal(after.today.starts - before.today.starts, 2)
  for (const key of ['wau', 'mau', 'totalInstalls']) assert.equal(after[key] - before[key], 1)
  assert.equal(after.channels.beta - before.channels.beta, 1)
  console.log('PASS: isolated cloud smoke, auth, input validation, concurrent replay, and aggregate deltas')
}
main().catch(error => { console.error(error.message); process.exitCode = 1 })
