// SPDX-License-Identifier: MPL-2.0
'use strict'

const { createHash, timingSafeEqual } = require('node:crypto')
const { record, summary, cleanup, day, HttpError } = require('./statistics')

const hash = value => createHash('sha256').update(value).digest('hex')
const uuid = /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/
const version = /^[0-9A-Za-z][0-9A-Za-z.+_-]{0,31}$/
const fields = ['type', 'installId', 'eventId', 'at', 'starts', 'versionName', 'versionCode', 'channel']

function validate(input, now, scope) {
  if (!input || typeof input !== 'object' || Array.isArray(input) ||
      Object.keys(input).length !== fields.length || !fields.every(key => Object.hasOwn(input, key)) ||
      input.type !== 'launch' ||
      typeof input.installId !== 'string' || !uuid.test(input.installId) ||
      typeof input.eventId !== 'string' || !uuid.test(input.eventId) ||
      !Number.isSafeInteger(input.at) || input.at <= 0 || input.at > now + 300000 ||
      day(input.at) > day(now) || day(input.at) < day(now) - 7 ||
      !Number.isInteger(input.starts) || input.starts < 0 || input.starts > 50 ||
      typeof input.versionName !== 'string' || !version.test(input.versionName) ||
      !Number.isInteger(input.versionCode) || input.versionCode < 1 || input.versionCode > 2100000000 ||
      !['stable', 'beta'].includes(input.channel)) throw new HttpError(400, 'invalid_event')
  const install = hash(scope + '/' + input.installId)
  return {
    install, id: hash(install + '/' + input.eventId),
    fingerprint: hash(JSON.stringify(fields.map(field => input[field]))),
    at: input.at, day: day(input.at), starts: input.starts,
    versionName: input.versionName, versionCode: input.versionCode, channel: input.channel
  }
}

function reply(statusCode, body) {
  return {
    mpserverlessComposedResponse: true, statusCode,
    headers: { 'content-type': 'application/json; charset=utf-8', 'cache-control': 'no-store' },
    body: JSON.stringify(body)
  }
}

function authorize(event, ...expected) {
  const header = Object.entries(event.headers || {}).find(([key]) => key.toLowerCase() === 'authorization')
  const value = header?.[1]
  if (typeof value !== 'string' || !/^Bearer [0-9a-f]{64}$/.test(value)) throw new HttpError(401, 'unauthorized')
  const actual = Buffer.from(hash(value.slice(7)))
  const shape = /^[0-9a-f]{64}$/
  const accepted = expected.some(item => shape.test(item || '') && timingSafeEqual(actual, Buffer.from(item)))
  if (!accepted) throw new HttpError(401, 'unauthorized')
}

function createHandler({ db, env, now = Date.now }) {
  return async event => {
    try {
      const scope = env.STATS_SCOPE
      if (!['test', 'production'].includes(scope)) throw new HttpError(503, 'unconfigured')
      if (event.httpMethod !== 'POST') throw new HttpError(405, 'method')
      if (event.isBase64Encoded || typeof event.body !== 'string' ||
          Buffer.byteLength(event.body) > 1024) throw new HttpError(413, 'body_size')
      let input
      try { input = JSON.parse(event.body) } catch { throw new HttpError(400, 'invalid_json') }
      const action = input?.type
      const timestamp = now()
      if (action === 'launch') {
        if (env.STATS_INGEST !== 'true') throw new HttpError(503, 'ingest_paused')
        return reply(200, await record(db(), scope, validate(input, timestamp, scope), timestamp, env))
      }
      if (!['health', 'summary', 'cleanup'].includes(action) || Object.keys(input).length !== 1) {
        throw new HttpError(400, 'invalid_action')
      }
      // cleanup 只接受管理员令牌；health 与 summary 另外接受只读令牌，供内部构建查看汇总。
      if (action === 'cleanup') {
        authorize(event, env.STATS_ADMIN_SHA256)
        return reply(200, await cleanup(db(), scope, timestamp))
      }
      authorize(event, env.STATS_READ_SHA256, env.STATS_ADMIN_SHA256)
      if (action === 'health') {
        await db().collection('ckstats_' + scope + '_control').doc('state').get()
        return reply(200, { status: 'ok', scope, ingest: env.STATS_INGEST === 'true', updatedAt: timestamp })
      }
      return reply(200, await summary(db(), scope, timestamp))
    } catch (error) {
      if (error instanceof HttpError) return reply(error.status, { error: error.message })
      return reply(503, { error: 'temporarily_unavailable' })
    }
  }
}

exports.main = createHandler({ db: () => uniCloud.database(), env: process.env })
exports.createHandler = createHandler
