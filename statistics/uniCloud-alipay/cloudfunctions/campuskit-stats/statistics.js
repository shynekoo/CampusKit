// SPDX-License-Identifier: MPL-2.0
'use strict'

const { createHash } = require('node:crypto')
const DAY = 86400000
const SHANGHAI = 8 * 3600000
const day = time => Math.floor((time + SHANGHAI) / DAY)
const date = number => new Date(number * DAY).toISOString().slice(0, 10)
const collection = (scope, name) => 'ckstats_' + scope + '_' + name
const digest = value => createHash('sha256').update(value).digest('hex')
const sleep = ms => new Promise(resolve => setTimeout(resolve, ms))
const bucket = (table, scope, name) => table.collection(collection(scope, name))

class HttpError extends Error {
  constructor(status, message) {
    super(message)
    this.status = status
  }
}

function rows(snapshot) {
  if (!snapshot || !Object.hasOwn(snapshot, 'data')) throw new Error('missing database response')
  return Array.isArray(snapshot.data) ? snapshot.data : snapshot.data ? [snapshot.data] : []
}

async function get(table, id) {
  return rows(await table.doc(id).get())[0]
}

async function put(table, id, old, fields) {
  if (old) await table.doc(id).update(fields)
  else await table.add({ _id: id, ...fields })
}

function limit(value, ceiling) {
  return /^\d{1,7}$/.test(value || '') ? Math.min(Number(value), ceiling) : ceiling
}

async function record(db, scope, event, now, env) {
  const today = day(now)
  const month = date(today).slice(0, 7)
  const monthlyLimit = limit(env.STATS_MONTHLY_LIMIT, 12000)
  const installLimit = limit(env.STATS_INSTALL_LIMIT, 100000)
  for (let attempt = 0; attempt < 4; attempt++) {
    let tx
    try {
      tx = await db.startTransaction()
      const receipts = bucket(tx, scope, 'receipts')
      const receipt = await get(receipts, event.id)
      if (receipt) {
        await tx.rollback()
        tx = null
        if (receipt.fingerprint !== event.fingerprint) throw new HttpError(409, 'event_mismatch')
        return { duplicate: true }
      }
      const control = bucket(tx, scope, 'control')
      const state = await get(control, 'state')
      const accepted = state?.month === month ? state.accepted : 0
      if (accepted >= monthlyLimit) throw new HttpError(429, 'monthly_capacity')
      const installs = bucket(tx, scope, 'installs')
      const install = await get(installs, event.install)
      if (!install && (state?.total || 0) >= installLimit) throw new HttpError(429, 'install_capacity')
      const daily = bucket(tx, scope, 'daily')
      const members = bucket(tx, scope, 'members')
      const memberId = digest(event.install + '/' + event.day)
      const membership = await get(members, memberId)
      if ((membership?.batches || 0) >= 24 || (membership?.starts || 0) + event.starts > 120) {
        throw new HttpError(429, 'installation_rate')
      }
      const dailyId = String(event.day)
      const current = await get(daily, dailyId)
      const firstDay = Math.min(install?.firstDay ?? event.day, event.day)
      const earlier = install && event.day < install.firstDay
      if (earlier) {
        const old = await get(daily, String(install.firstDay))
        if (!old || old.newInstalls < 1) throw new Error('missing original first day')
        await daily.doc(String(install.firstDay)).update({ newInstalls: old.newInstalls - 1 })
      }
      await put(daily, dailyId, current, {
        day: event.day, active: (current?.active || 0) + Number(!membership),
        starts: (current?.starts || 0) + event.starts,
        newInstalls: (current?.newInstalls || 0) + Number(!install || earlier)
      })
      await put(members, memberId, membership, {
        day: event.day, batches: (membership?.batches || 0) + 1,
        starts: (membership?.starts || 0) + event.starts
      })
      const latest = !install || event.at > install.lastAt ||
        (event.at === install.lastAt && event.versionCode >= install.versionCode)
      await put(installs, event.install, install, {
        firstDay, lastDay: Math.max(event.day, install?.lastDay ?? event.day),
        lastAt: latest ? event.at : install.lastAt,
        versionName: latest ? event.versionName : install.versionName,
        versionCode: latest ? event.versionCode : install.versionCode,
        channel: latest ? event.channel : install.channel
      })
      await receipts.add({ _id: event.id, fingerprint: event.fingerprint, day: event.day })
      await put(control, 'state', state, { month, accepted: accepted + 1, total: (state?.total || 0) + Number(!install) })
      await tx.commit()
      return { committed: true }
    } catch (error) {
      if (tx) try { await tx.rollback() } catch {}
      if (error instanceof HttpError) throw error
      // A timed-out commit or competing transaction is resolved by reading the receipt again.
      if (attempt === 3) throw error
      await sleep(20 * (attempt + 1) + Math.floor(Math.random() * 30))
    }
  }
}

async function summary(db, scope, now) {
  const control = bucket(db, scope, 'control')
  for (let attempt = 0; attempt < 3; attempt++) {
    const before = await get(control, 'state')
    const report = await buildSummary(db, scope, now, before?.total || 0)
    const after = await get(control, 'state')
    if (before?.month === after?.month && before?.accepted === after?.accepted) return report
  }
  throw new HttpError(503, 'summary_busy')
}

async function buildSummary(db, scope, now, totalInstalls) {
  const today = day(now)
  const command = db.command
  const daily = rows(await bucket(db, scope, 'daily')
    .where({ day: command.gte(today - 89) }).limit(90).get())
  const byDay = new Map(daily.map(item => [item.day, item]))
  const trend = Array.from({ length: 90 }, (_, index) => {
    const number = today - 89 + index
    const item = byDay.get(number)
    return { date: date(number), active: item?.active || 0, starts: item?.starts || 0, newInstalls: item?.newInstalls || 0 }
  })
  const versions = new Map()
  const channels = { stable: 0, beta: 0 }
  const installs = bucket(db, scope, 'installs')
  let mau = 0
  let wau = 0
  let cursor = ''
  for (;;) {
    const filter = { lastDay: command.gte(today - 29) }
    if (cursor) filter._id = command.gt(cursor)
    const batch = rows(await installs.where(filter).orderBy('_id', 'asc').limit(100).get())
    if (!batch.length) break
    for (const item of batch) {
      mau++
      if (item.lastDay >= today - 6) wau++
      channels[item.channel]++
      const key = item.versionName + '/' + item.versionCode
      const version = versions.get(key) || { versionName: item.versionName, versionCode: item.versionCode, installs: 0 }
      version.installs++
      versions.set(key, version)
    }
    cursor = batch[batch.length - 1]._id
    if (batch.length < 100) break
  }
  return {
    timezone: 'Asia/Shanghai', updatedAt: now,
    today: trend[89], yesterday: trend[88], trend, wau, mau,
    totalInstalls, channels,
    versions: [...versions.values()].sort((a, b) => b.installs - a.installs || b.versionCode - a.versionCode),
    usage: null
  }
}

async function cleanup(db, scope, now) {
  const cutoff = day(now) - 7
  const deleted = {}
  for (const [name, before] of [['receipts', cutoff], ['members', cutoff], ['daily', day(now) - 89]]) {
    const table = bucket(db, scope, name)
    const candidates = rows(await table.where({ day: db.command.lt(before) }).limit(100).get())
    for (const item of candidates) await table.doc(item._id).remove()
    deleted[name] = candidates.length
  }
  return { deleted }
}

module.exports = { day, record, summary, cleanup, HttpError }
