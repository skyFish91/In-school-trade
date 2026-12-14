/**
 * 交付截图统一入口 —— 一次跑完 _shots/ 下 37 张页面截图。
 *
 *   cd frontend && node shots.mjs
 *
 * 前置：MySQL 3306、后端 8080、前端 5173 均在运行，且已灌入演示数据。
 *
 * 注意两处会写数据，均排在最后执行：
 *   1) 16b：以卖家身份向会话 1 推送一条消息（验证 WebSocket 实时到达）
 *   2) 15c：用取件码 771204 核销订单 5（订单转为已完成，物品 16 转为已成交）
 * 其余全部为只读浏览。若要重跑，需重新执行 db/05-seed-iter23.sql 恢复演示数据。
 */
import puppeteer from 'puppeteer-core'
import fs from 'node:fs'
import path from 'node:path'

const CHROME = 'C:/Program Files/Google/Chrome/Application/chrome.exe'
const BASE = 'http://localhost:5173'
const API = 'http://localhost:8080/api'
const OUT = path.resolve('../_shots')
const DPR = 1.5

// 用于核销的取件码（订单 5 · 李同学买电磁炉）
const PICKUP_CODE = '771204'

fs.mkdirSync(OUT, { recursive: true })
const sleep = (ms) => new Promise((r) => setTimeout(r, ms))

async function login(account, password = '123456') {
  const res = await fetch(`${API}/auth/login`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ account, password })
  })
  const j = await res.json()
  if (j.code !== 0) throw new Error(`登录失败 ${account}: ${j.message}`)
  return j.data
}

const browser = await puppeteer.launch({
  executablePath: CHROME,
  headless: 'new',
  args: ['--no-sandbox', '--disable-gpu', '--hide-scrollbars', '--font-render-hinting=none']
})
const page = await browser.newPage()
await page.setViewport({ width: 1440, height: 900, deviceScaleFactor: DPR })

const errors = []
page.on('console', (m) => {
  if (m.type() === 'error') errors.push(`[console] ${m.text().slice(0, 200)}`)
})
page.on('pageerror', (e) => errors.push(`[pageerror] ${String(e).slice(0, 200)}`))
page.on('response', (r) => {
  const u = r.url()
  if (u.includes('/api/') && r.status() >= 400) errors.push(`[http ${r.status()}] ${u}`)
})

/** 带时间戳整页刷新，确保 Pinia store 从 localStorage 重新初始化 */
async function open(hash, wait = 1400) {
  for (let attempt = 0; attempt < 2; attempt++) {
    await page.goto(`${BASE}/?t=${Date.now()}#${hash}`, { waitUntil: 'networkidle2', timeout: 40000 })
    await sleep(wait)
    const now = await page.evaluate(() => location.hash)
    if (now === `#${hash}`) return
    // 懒加载 chunk 偶发失败会回落到首页，二次导航兜底
    if (attempt === 0) await sleep(400)
  }
  console.log(`  ! 路由未到位: ${hash}`)
}

async function shoot(name, { full = true, wait = 0 } = {}) {
  if (wait) await sleep(wait)
  const file = path.join(OUT, `${name}.png`)
  await page.screenshot({ path: file, fullPage: full })
  const kb = fs.statSync(file).size / 1024
  console.log(`  ✓ ${name.padEnd(26)} ${kb.toFixed(0).padStart(4)}KB${full ? '' : '  (视口)'}`)
}

/** 注入登录态；下一次 open() 的整页刷新即生效 */
async function as(account) {
  const d = await login(account)
  await page.goto(`${BASE}/#/`, { waitUntil: 'domcontentloaded' })
  await page.evaluate((x) => {
    localStorage.setItem('ct_token', x.token)
    localStorage.setItem('ct_user', JSON.stringify({
      userId: x.userId, nickname: x.nickname, studentNo: x.studentNo,
      role: x.role, authStatus: x.authStatus, creditScore: x.creditScore
    }))
  }, d)
  return d
}

async function guest() {
  await page.goto(`${BASE}/#/`, { waitUntil: 'domcontentloaded' })
  await page.evaluate(() => localStorage.clear())
}

async function clickText(text, selector = 'button') {
  return page.evaluate((t, s) => {
    const el = [...document.querySelectorAll(s)].find((e) => (e.innerText || '').includes(t))
    if (!el) return false
    el.click()
    return true
  }, text, selector)
}

/* ============================ 1. 游客 ============================ */
console.log('游客页面')
await guest()
await open('/login', 1200)
await shoot('01-登录页', { full: false })
await open('/')
await shoot('02-首页')
await open('/item/21')
await shoot('03-物品详情')

/* ============================ 2. 买家（王同学 5） ============================ */
console.log('买家视角')
await as('20210003')

await open('/orders')
await shoot('04-我的订单')
await open('/order/4')
await shoot('05-订单详情-取件码')
await open('/order/1')
await shoot('05b-订单详情-已完成')
await open('/profile')
await shoot('06-个人中心')
await open('/favorites')
await shoot('07-收藏')
await open('/notifications')
await shoot('17-通知中心')
await open('/swap')
await shoot('18-换物中心-收到')
await clickText('我发起的', '.el-radio-button, button')
await sleep(1500)
await shoot('18b-换物中心-我发起')
await open('/demands')
await shoot('19-求购广场')
await open('/credit')
await shoot('20-信用档案')
await open('/tickets')
await shoot('21-异常反馈')
await open('/item/20')
await shoot('22-物品详情-咨询换物')

// 换物弹窗（入口按钮 → 选择拿出物品 → 差价）
await open('/item/17')
await clickText('换物')
await sleep(1200)
await shoot('22-物品详情-换物入口', { full: false })

await open('/order/6')
await shoot('23b-订单详情-自提时段')

/* ============================ 3. 聊天 ============================ */
console.log('即时通讯')
await open('/chat/1', 2200)
await shoot('16-实时聊天', { full: false })

// WebSocket 推送：页面不刷新，用卖家身份发一条，前端应实时出现
const seller = await login('20210001')
const before = await page.evaluate(() => document.querySelectorAll('.msg').length)
await fetch(`${API}/chat/sessions/1/messages`, {
  method: 'POST',
  headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${seller.token}` },
  body: JSON.stringify({ msgType: 1, content: '我到了，在图书馆一楼智能柜这边' })
})
await sleep(2200)
const after = await page.evaluate(() => ({
  n: document.querySelectorAll('.msg').length,
  has: document.body.innerText.includes('我到了，在图书馆一楼智能柜这边')
}))
console.log(`  WS 推送：消息数 ${before} → ${after.n}，新消息可见 ${after.has}`)
await shoot('16b-聊天-实时推送', { full: false })

/* ============================ 4. 卖家（陈同学 2） ============================ */
console.log('卖家视角')
await as('20210001')
await open('/seller/items')
await shoot('08-卖家中心')
await open('/seller/publish')
await shoot('09-发布物品')
await open('/order/4')
await shoot('23-订单详情-催取改期')

/* ============================ 5. 换物中心（李同学 3） ============================ */
await as('20210002')
await open('/swap')
await shoot('18-换物中心')

/* ============================ 6. 管理端 ============================ */
console.log('管理端')
await as('admin')

await open('/admin/dashboard', 1800)
await shoot('10-管理看板', { full: false })
await open('/admin/items', 1600)
await shoot('11-物品审核')
await open('/admin/auths', 1600)
await shoot('12-实名审核')
await open('/admin/users', 1600)
await shoot('13-用户管理')
await open('/admin/orders', 1600)
await shoot('14-订单监控')
await open('/admin/pickup-monitor', 2200)
await shoot('24-滞留监控')
await open('/admin/tickets', 2000)
await shoot('25-工单与举报')
await open('/admin/dictionary', 2000)
await shoot('26-分类与自提点')
await open('/admin/credit-rules', 1800)
await shoot('27-信用规则')
await open('/admin/announcements', 1600)
await shoot('15-公告管理')
await open('/admin/dashboard', 2200)
await shoot('28-看板-新增指标', { full: true })

/* ============================ 7. 取件核销（会改数据，放最后） ============================ */
console.log('取件核销')
await open('/admin/pickup', 1600)
await shoot('15-取件核销', { full: false })

await page.evaluate((v) => {
  const el = document.querySelector('.code-input input')
  const setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value').set
  setter.call(el, v)
  el.dispatchEvent(new Event('input', { bubbles: true }))
}, PICKUP_CODE)
await sleep(400)
await page.evaluate(() => document.querySelector('.input-row .el-button').click())
await sleep(1800)
await shoot('15b-取件核销-预览', { full: false })

const ok = await page.evaluate(() => {
  const btn = [...document.querySelectorAll('.confirm-row .el-button')].find((b) => b.innerText.includes('确认核销'))
  if (!btn) return false
  btn.click()
  return true
})
if (!ok) console.log('  ! 未找到核销确认按钮，可能取件码已失效')
await sleep(2200)
await shoot('15c-取件核销-成功', { full: false })

/* ============================ 汇总 ============================ */
await browser.close()

const files = fs.readdirSync(OUT).filter((f) => f.endsWith('.png'))
const total = files.reduce((s, f) => s + fs.statSync(path.join(OUT, f)).size, 0)
console.log(`\n共 ${files.length} 张，合计 ${(total / 1024 / 1024).toFixed(1)}MB`)

console.log('\n=== 运行时报错 ===')
const uniq = [...new Set(errors)]
if (!uniq.length) console.log('  无')
else {
  uniq.slice(0, 15).forEach((e) => console.log('  !', e))
  console.log(`  共 ${uniq.length} 条`)
}
