// SPDX-License-Identifier: MPL-2.0
'use strict'

const { mkdirSync, writeFileSync } = require('node:fs')
const { join } = require('node:path')

const [scope, project] = process.argv.slice(2)
if (!['test', 'production'].includes(scope) || !project) {
  throw new Error('Usage: node prepare-database.js <test|production> <HBuilderX project path>')
}
const target = join(project, 'uniCloud-alipay', 'database')
mkdirSync(target, { recursive: true })
const permission = { read: false, create: false, update: false, delete: false }
for (const [name, names] of Object.entries({
  control: { month: 'string', accepted: 'int', total: 'int' },
  daily: { day: 'int', active: 'int', starts: 'int', newInstalls: 'int' },
  installs: { firstDay: 'int', lastDay: 'int', lastAt: 'long', versionName: 'string', versionCode: 'int', channel: 'string' },
  members: { day: 'int', batches: 'int', starts: 'int' },
  receipts: { day: 'int', fingerprint: 'string' }
})) {
  const prefix = join(target, 'ckstats_' + scope + '_' + name)
  const properties = Object.fromEntries(Object.entries(names).map(([key, bsonType]) => [key, { bsonType }]))
  writeFileSync(prefix + '.schema.json', JSON.stringify({ bsonType: 'object', permission, properties }, null, 2) + '\n', { flag: 'wx' })
  const field = name === 'installs' ? 'lastDay' : Object.hasOwn(names, 'day') ? 'day' : null
  if (field) {
    const keys = [{ Name: field, Direction: '1', Type: 'int' }]
    const index = { IndexName: field, MgoKeySchema: { MgoIndexKeys: keys, MgoIsUnique: false, MgoIsSparse: false } }
    writeFileSync(prefix + '.index.json', JSON.stringify([index], null, 2) + '\n', { flag: 'wx' })
  }
}
