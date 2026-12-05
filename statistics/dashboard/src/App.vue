<!-- SPDX-License-Identifier: MPL-2.0 -->
<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue'
import { init, use, type EChartsType } from 'echarts/core'
import { LineChart } from 'echarts/charts'
import { GridComponent, LegendComponent, TooltipComponent } from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'

use([LineChart, GridComponent, LegendComponent, TooltipComponent, CanvasRenderer])
type Day = { date: string; active: number; starts: number; newInstalls: number }
type Summary = {
  today: Day; yesterday: Day; trend: Day[]; wau: number; mau: number; totalInstalls: number;
  channels: { stable: number; beta: number };
  versions: { versionName: string; versionCode: number; installs: number }[];
  updatedAt: number; usage: null
}

const data = ref<Summary>()
const state = ref<'loading' | 'ready' | 'error' | 'auth'>('loading')
const status = ref('')
const testScope = ref(false)
const range = ref(30)
const dark = ref(window.matchMedia('(prefers-color-scheme: dark)').matches)
const chartElement = ref<HTMLDivElement>()
let chart: EChartsType | undefined
const observer = new ResizeObserver(() => chart?.resize())
const days = computed(() => data.value?.trend.slice(-range.value) || [])
const cards = computed(() => data.value ? [
  ['今日活跃', data.value.today.active], ['昨日活跃', data.value.yesterday.active],
  ['今日启动次数', data.value.today.starts], ['今日新增安装实例', data.value.today.newInstalls],
  ['累计参与安装实例', data.value.totalInstalls], ['近 7 日活跃', data.value.wau],
  ['近 30 日活跃', data.value.mau]
] as const : [])
const change = computed(() => {
  if (!data.value) return '—'
  const { today, yesterday } = data.value
  if (!yesterday.active) return '—'
  return new Intl.NumberFormat('zh-CN', { style: 'percent', maximumFractionDigits: 1, signDisplay: 'exceptZero' })
    .format((today.active - yesterday.active) / yesterday.active)
})
const number = new Intl.NumberFormat('zh-CN')
const timestamp = new Intl.DateTimeFormat('zh-CN', {
  timeZone: 'Asia/Shanghai', dateStyle: 'medium', timeStyle: 'medium'
})

async function refresh() {
  state.value = 'loading'
  try {
    const [report, health] = await Promise.all([
      fetch('/api/summary', { cache: 'no-store' }), fetch('/api/health', { cache: 'no-store' })
    ])
    if (report.status === 401 || health.status === 401) { state.value = 'auth'; return }
    if (!report.ok || !health.ok) throw new Error('API unavailable')
    const result = await report.json() as Summary
    if (!Array.isArray(result.trend) || !Array.isArray(result.versions) || !result.today) throw new Error('Invalid response')
    data.value = result
    const service = await health.json() as { status: string; ingest: boolean; scope: string }
    testScope.value = service.scope === 'test'
    status.value = service.status === 'ok' ? (service.ingest ? '运行中' : '暂停接收') : '状态未知'
    state.value = 'ready'
  } catch { state.value = 'error' }
}

async function draw() {
  await nextTick()
  chart?.dispose()
  observer.disconnect()
  if (!chartElement.value || !days.value.length) return
  observer.observe(chartElement.value)
  chart = init(chartElement.value, dark.value ? 'dark' : undefined)
  chart.setOption({
    backgroundColor: 'transparent',
    animation: !window.matchMedia('(prefers-reduced-motion: reduce)').matches,
    color: dark.value ? ['#8eaeff', '#f3bb6c', '#54c9b2'] : ['#234eb2', '#925800', '#0f766e'],
    grid: { left: 16, right: 18, top: 52, bottom: 18, containLabel: true },
    legend: { top: 0 }, tooltip: { trigger: 'axis' },
    xAxis: { type: 'category', data: days.value.map(day => day.date.slice(5)) },
    yAxis: { type: 'value', minInterval: 1 },
    series: [
      { name: '活跃安装实例', type: 'line', showSymbol: false, data: days.value.map(day => day.active) },
      { name: '启动次数', type: 'line', showSymbol: false, lineStyle: { type: 'dashed' }, data: days.value.map(day => day.starts) },
      { name: '新增安装实例', type: 'line', showSymbol: false, lineStyle: { type: 'dotted' }, data: days.value.map(day => day.newInstalls) }
    ]
  })
}

watch([days, dark, state], draw)
onMounted(refresh)
onUnmounted(() => { observer.disconnect(); chart?.dispose() })
</script>

<template>
  <div class="shell" :data-theme="dark ? 'dark' : 'light'">
    <main>
      <header>
        <div><div class="brand">CampusKit</div><h1>使用统计</h1></div>
        <div class="actions">
          <button @click="dark = !dark">{{ dark ? '浅色模式' : '深色模式' }}</button>
          <button class="primary" :disabled="state === 'loading'" @click="refresh">刷新数据</button>
        </div>
      </header>
      <div v-if="state !== 'ready'" class="panel notice" role="status">
        {{ state === 'loading' ? '正在读取统计数据…' : state === 'auth' ? '身份验证失败，请检查本机看板凭据。' : '连接失败，请检查本机配置或云服务状态后重试。' }}
      </div>
      <template v-else-if="data">
        <div class="meta"><span>{{ status }}</span><span v-if="testScope">测试环境</span><span>更新时间 {{ timestamp.format(data.updatedAt) }}（北京时间）</span></div>
        <div class="metrics">
          <article v-for="[label, value] in cards" :key="label" class="panel">
            <p>{{ label }}</p><strong>{{ number.format(value) }}</strong>
            <small v-if="label === '今日活跃'">较昨日 {{ change }}</small>
          </article>
        </div>
        <section class="panel">
          <div class="section-head"><h2>每日趋势</h2><div class="actions" aria-label="趋势范围">
            <button v-for="size in [7, 30, 90]" :key="size" :aria-pressed="range === size" @click="range = size">{{ size }} 日</button>
          </div></div>
          <p v-if="!data.totalInstalls" class="notice">暂无参与统计的安装实例。</p>
          <div v-else ref="chartElement" class="chart" role="img" :aria-label="'最近 ' + range + ' 日活跃、启动和新增趋势'"></div>
          <details v-if="data.totalInstalls"><summary>查看趋势数据表</summary>
            <table><thead><tr><th>日期</th><th>活跃</th><th>启动</th><th>新增</th></tr></thead>
            <tbody><tr v-for="item in days" :key="item.date"><td>{{ item.date }}</td><td>{{ item.active }}</td><td>{{ item.starts }}</td><td>{{ item.newInstalls }}</td></tr></tbody></table>
          </details>
        </section>
        <div class="split">
          <section class="panel"><h2>版本分布 <small>近 30 日</small></h2>
            <table v-if="data.versions.length"><thead><tr><th>版本</th><th>安装实例</th></tr></thead>
            <tbody><tr v-for="item in data.versions" :key="item.versionName + '/' + item.versionCode">
              <td>{{ item.versionName }} <small>({{ item.versionCode }})</small></td><td>{{ number.format(item.installs) }}</td>
            </tr></tbody></table><p v-else>暂无版本数据。</p>
          </section>
          <section class="panel"><h2>渠道分布 <small>近 30 日</small></h2>
            <table><tbody><tr><th>正式版</th><td>{{ number.format(data.channels.stable) }}</td></tr>
            <tr><th>Beta</th><td>{{ number.format(data.channels.beta) }}</td></tr></tbody></table>
            <h2>云资源用量</h2><p>当前接口未提供计量数据，请在 uniCloud 控制台查看。</p>
          </section>
        </div>
      </template>
    </main>
  </div>
</template>
