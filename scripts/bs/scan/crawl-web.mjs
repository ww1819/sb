import { chromium } from 'playwright'
import fs from 'node:fs'
import path from 'node:path'

const inputPath = process.argv[2]
const outputPath = process.argv[3]
if (!inputPath || !outputPath) {
  console.error('usage: node crawl-web.mjs <input.json> <output.json>')
  process.exit(2)
}

function readJson(file) {
  const raw = fs.readFileSync(file, 'utf8').replace(/^\uFEFF/, '')
  return JSON.parse(raw)
}

const input = readJson(inputPath)
const webUrl = String(input.webUrl || 'http://localhost:5173').replace(/\/$/, '')
const menusRaw = input.menus
const menus = Array.isArray(menusRaw) ? menusRaw : menusRaw ? [menusRaw] : []
const maxMenus = Number(input.maxMenus || menus.length)
const tenantCode = input.tenantCode || 'demo'
const username = input.username || 'admin'
const password = input.password || 'admin123'

const issues = []
const pages = []

function addIssue(severity, page, code, message) {
  issues.push({ severity, page, code, message })
}

async function launchBrowser() {
  const channels = ['msedge', 'chrome']
  let lastErr
  for (const channel of channels) {
    try {
      return await chromium.launch({ channel, headless: true })
    } catch (e) {
      lastErr = e
    }
  }
  try {
    return await chromium.launch({ headless: true })
  } catch (e) {
    throw lastErr || e
  }
}

async function login(page) {
  await page.goto(`${webUrl}/login`, { waitUntil: 'domcontentloaded', timeout: 30000 })
  await page.getByPlaceholder('demo', { exact: true }).fill(tenantCode)
  await page.getByPlaceholder('admin', { exact: true }).fill(username)
  await page.locator('.login-form-panel input[type="password"]').first().fill(password)
  await page.getByRole('button', { name: '登录' }).click()
  await page.waitForURL((url) => !url.pathname.includes('/login'), { timeout: 20000 })
}

async function openByMenuSearch(page, menu) {
  await page.keyboard.press('Control+K')
  const dialog = page.locator('.menu-search-dialog')
  await dialog.waitFor({ state: 'visible', timeout: 8000 })
  const box = dialog.locator('input').first()
  await box.fill('')
  await box.pressSequentially(menu.title, { delay: 30 })
  const titles = dialog.locator('.result-item .result-title')
  await titles.first().waitFor({ state: 'visible', timeout: 8000 })
  const exact = titles.filter({ hasText: new RegExp(`^${escapeRegExp(menu.title)}$`) })
  const count = await exact.count()
  if (count === 0) {
    await dialog.locator('.result-item').filter({ hasText: menu.title }).first().click()
  } else {
    await exact.first().click()
  }
  await dialog.waitFor({ state: 'hidden', timeout: 8000 }).catch(() => {})
}

function escapeRegExp(s) {
  return String(s).replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
}

async function inspectPage(page, menu) {
  await page.waitForTimeout(900)
  const url = page.url()
  const body = await page.locator('body').innerText()
  const pathname = new URL(url).pathname
  const bounced = pathname === '/' || pathname === '/dashboard' || pathname === '/login'
  const unknown = [...body.matchAll(/未知\([^)]+\)/g)].map((m) => m[0])
  const iso = [...body.matchAll(/\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}/g)].map((m) => m[0])
  const rowCount = await page.locator('.el-table__body tr').count()
  const tableCount = await page.locator('.el-table').count()
  const failedReq = page.__failed || []
  page.__failed = []

  const rec = {
    title: menu.title,
    path: menu.path,
    url,
    bouncedHome: bounced && menu.path && menu.path !== '/dashboard' && menu.path !== '/',
    tableCount,
    rowCount,
    unknownCodes: [...new Set(unknown)].slice(0, 8),
    isoTimes: [...new Set(iso)].slice(0, 8),
    failedRequests: failedReq.slice(0, 8)
  }
  pages.push(rec)

  if (rec.bouncedHome) addIssue('error', menu.title, 'BOUNCE_HOME', `打开后落到 ${pathname}，未停在 ${menu.path}`)
  if (rec.unknownCodes.length) addIssue('warn', menu.title, 'RAW_CODE', rec.unknownCodes.join('；'))
  if (rec.isoTimes.length) addIssue('warn', menu.title, 'ISO_TIME', rec.isoTimes.join('；'))
  if (failedReq.length) addIssue('error', menu.title, 'API_FAIL', failedReq.map((x) => `${x.status} ${x.url}`).join('；'))
  if (tableCount > 0 && rowCount === 0 && !body.includes('暂无') && !body.includes('没有')) {
    addIssue('info', menu.title, 'EMPTY_TABLE', '页面有表格但当前无数据行')
  }
}

const browser = await launchBrowser()
const context = await browser.newContext({ viewport: { width: 1440, height: 900 } })
const page = await context.newPage()
page.__failed = []
page.on('response', (resp) => {
  const url = resp.url()
  if (!url.includes('/api/')) return
  const status = resp.status()
  if (status >= 400) page.__failed.push({ status, url })
})

try {
  await login(page)
  const slice = menus.filter((m) => m && m.path && m.title).slice(0, maxMenus)
  for (const menu of slice) {
    try {
      await openByMenuSearch(page, menu)
      await inspectPage(page, menu)
    } catch (e) {
      addIssue('error', menu.title, 'OPEN_FAIL', String(e.message || e))
      pages.push({ title: menu.title, path: menu.path, error: String(e.message || e) })
      await page.keyboard.press('Escape').catch(() => {})
    }
  }
} catch (e) {
  addIssue('error', 'login', 'LOGIN_FAIL', String(e.message || e))
} finally {
  await browser.close()
}

const out = {
  scanned: pages.length,
  issues,
  pages
}
fs.mkdirSync(path.dirname(outputPath), { recursive: true })
fs.writeFileSync(outputPath, JSON.stringify(out, null, 2), 'utf8')
console.log(`web crawl scanned=${pages.length} issues=${issues.length}`)
if (issues.some((x) => x.code === 'LOGIN_FAIL' || x.code === 'CRAWL_FAIL')) process.exit(1)
