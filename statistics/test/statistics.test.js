// SPDX-License-Identifier: MPL-2.0
'use strict'

const test = require('node:test')
const assert = require('node:assert/strict')
const { randomUUID, randomBytes, createHash } = require('node:crypto')
const { createHandler } = require('../uniCloud-alipay/cloudfunctions/campuskit-stats')

function database() {
  let store = {}
  let revision = 0
  let fail = false
  function tables(records) {
    return name => {
      const table = records[name] ||= {}
      return {
        doc(id) {
          return {
            get: async () => ({ data: table[id] || null }),
            update: async fields => { Object.assign(table[id], fields) },
            remove: async () => { delete table[id] }
          }
        },
        async add(record) {
          if (fail && name.endsWith('_receipts')) throw new Error('injected before commit')
          if (table[record._id]) throw new Error('duplicate _id')
          table[record._id] = structuredClone(record)
        },
        where(filter) {
          let ordered = false
          const query = {
            orderBy() { ordered = true; return query },
            limit(maximum) {
              return { async get() {
                const data = Object.values(table).filter(row =>
                  Object.entries(filter).every(([key, predicate]) => predicate(row[key])))
                if (ordered) data.sort((a, b) => a._id.localeCompare(b._id))
                return { data: data.slice(0, maximum) }
              } }
            }
          }
          return query
        }
      }
    }
  }
  return {
    command: { gte: value => x => x >= value, gt: value => x => x > value, lt: value => x => x < value },
    collection: name => tables(store)(name),
    get store() { return store },
    fail(value) { fail = value },
    async startTransaction() {
      const initial = revision
      const changes = structuredClone(store)
      return {
        collection: tables(changes),
        async commit() {
          if (revision !== initial) throw new Error('write conflict')
          store = changes
          revision++
        },
        async rollback() {}
      }
    }
  }
}

function fixture() {
  const db = database()
  const credential = randomBytes(32).toString('hex')
  let now = Date.parse('2026-12-03T16:01:00Z')
  const env = { STATS_SCOPE: 'test', STATS_INGEST: 'true', STATS_ADMIN_SHA256: createHash('sha256').update(credential).digest('hex') }
  const call = createHandler({ db: () => db, env, now: () => now })
  const invoke = async (input, authenticate = false, options = {}) => {
    const token = authenticate === true ? credential : authenticate
    const result = await call({
      httpMethod: 'POST', body: JSON.stringify(input),
      headers: token ? { Authorization: 'Bearer ' + token } : {}, ...options
    })
    return { status: result.statusCode, body: JSON.parse(result.body) }
  }
  const event = (partial = {}) => ({
    type: 'launch', installId: randomUUID(), eventId: randomUUID(), at: now,
    starts: 1, versionName: '2.7.1', versionCode: 2701, channel: 'stable', ...partial
  })
  return { db, env, invoke, event, advance: ms => { now += ms } }
}

test('Shanghai midnight, delayed first event, independent active windows and latest version', async () => {
  const f = fixture()
  const first = f.event()
  const delayed = f.event({ installId: first.installId, at: first.at - 120000, starts: 3, versionName: '2.7.0' })
  const another = f.event({ channel: 'beta', versionName: '2.8.0-beta.1', versionCode: 2801, starts: 2 })
  for (const item of [first, delayed, another]) assert.equal((await f.invoke(item)).status, 200)
  const stats = (await f.invoke({ type: 'summary' }, true)).body
  assert.deepEqual(stats.yesterday, { date: '2026-12-03', active: 1, starts: 3, newInstalls: 1 })
  assert.deepEqual(stats.today, { date: '2026-12-04', active: 2, starts: 3, newInstalls: 1 })
  assert.equal(stats.trend.length, 90)
  assert.equal(stats.totalInstalls, 2)
  assert.equal(stats.wau, 2)
  assert.equal(stats.mau, 2)
  assert.deepEqual(stats.channels, { stable: 1, beta: 1 })
  assert.deepEqual(stats.versions.map(item => item.versionName), ['2.8.0-beta.1', '2.7.1'])
  f.advance(7 * 86400000)
  const next = (await f.invoke({ type: 'summary' }, true)).body
  assert.equal(next.wau, 0)
  assert.equal(next.mau, 2)
})

test('concurrent replay, mismatch, failed transaction and safe retry', async () => {
  const f = fixture()
  const item = f.event()
  f.db.fail(true)
  assert.equal((await f.invoke(item)).status, 503)
  assert.equal((await f.invoke({ type: 'summary' }, true)).body.totalInstalls, 0)
  f.db.fail(false)
  const results = await Promise.all(Array.from({ length: 4 }, () => f.invoke(item)))
  assert.equal(results.filter(item => item.body.committed).length, 1)
  assert.equal(results.filter(item => item.body.duplicate).length, 3)
  assert.equal((await f.invoke({ ...item, starts: 2 })).status, 409)
  assert.equal((await f.invoke({ type: 'summary' }, true)).body.today.starts, 1)
})

test('authentication, malformed input, monthly quota and expiry cleanup', async () => {
  const f = fixture()
  assert.equal((await f.invoke({ type: 'health' })).status, 401)
  assert.equal((await f.invoke({ type: 'cleanup' })).status, 401)
  const viewer = randomBytes(32).toString('hex')
  f.env.STATS_READ_SHA256 = createHash('sha256').update(viewer).digest('hex')
  assert.equal((await f.invoke({ type: 'summary' }, viewer)).status, 200)
  assert.equal((await f.invoke({ type: 'health' }, viewer)).status, 200)
  assert.equal((await f.invoke({ type: 'cleanup' }, viewer)).status, 401)
  assert.equal((await f.invoke({ type: 'summary' }, randomBytes(32).toString('hex'))).status, 401)
  assert.equal((await f.invoke({ type: 'summary' }, true)).status, 200)
  assert.equal((await f.invoke(f.event(), false, { httpMethod: 'GET' })).status, 405)
  assert.equal((await f.invoke(f.event(), false, { body: 'x'.repeat(1025) })).status, 413)
  assert.equal((await f.invoke(f.event({ channel: 'unknown' }))).status, 400)
  assert.equal((await f.invoke({ ...f.event(), location: 'forbidden' })).status, 400)
  f.env.STATS_MONTHLY_LIMIT = '1'
  const item = f.event()
  assert.equal((await f.invoke(item)).status, 200)
  assert.equal((await f.invoke(f.event())).status, 429)
  assert.deepEqual((await f.invoke(item)).body, { duplicate: true })
  f.advance(8 * 86400000)
  assert.deepEqual((await f.invoke({ type: 'cleanup' }, true)).body.deleted, { receipts: 1, members: 1, daily: 0 })
  assert.equal((await f.invoke(item)).status, 400)
  const after = (await f.invoke({ type: 'summary' }, true)).body
  assert.equal(after.totalInstalls, 1)
  assert.equal(after.mau, 1)
  assert.equal(after.trend[81].starts, 1)
})
