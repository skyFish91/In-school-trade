/* 重拍首页交付截图（2160 宽，等同 1440 视口 @1.5x）
   用法：node reshoot-home.cjs */
const puppeteer = require('puppeteer-core')

const OUT = 'D:/学习/大三上/专业综合设计/系统开发/_shots/02-首页.png'
const OUT_PREVIEW = 'D:/学习/大三上/专业综合设计/系统开发/_shots/_preview/b-home-full.png'
const OUT_VIEW = 'D:/学习/大三上/专业综合设计/系统开发/_shots/_preview/b-home.png'

/* 商品图是 loading="lazy"，先整页滚动触发加载，再回到顶部截图 */
async function settle(page) {
  await page.evaluate(async () => {
    const step = 700
    const sleep = (ms) => new Promise((r) => setTimeout(r, ms))
    for (let y = 0; y < document.body.scrollHeight; y += step) {
      window.scrollTo(0, y)
      await sleep(80)
    }
    window.scrollTo(0, document.body.scrollHeight)
    await sleep(400)
    window.scrollTo(0, 0)
    await sleep(400)
  })
  await page
    .waitForFunction(
      () => Array.from(document.images).every((img) => img.complete && img.naturalWidth > 0),
      { timeout: 20000 }
    )
    .catch(() => {})
  await new Promise((r) => setTimeout(r, 800))
}

;(async () => {
  const browser = await puppeteer.launch({
    executablePath: 'C:/Program Files/Google/Chrome/Application/chrome.exe',
    headless: true,
    args: ['--disable-gpu', '--hide-scrollbars', '--font-render-hinting=none']
  })
  try {
    const page = await browser.newPage()
    await page.setViewport({ width: 1440, height: 900, deviceScaleFactor: 1.5 })
    await page.goto('http://localhost:5173/', { waitUntil: 'networkidle2', timeout: 60000 })
    await settle(page)
    await page.screenshot({ path: OUT, fullPage: true })

    // 预览图统一 1440 宽（1x）
    const preview = await browser.newPage()
    await preview.setViewport({ width: 1440, height: 900, deviceScaleFactor: 1 })
    await preview.goto('http://localhost:5173/', { waitUntil: 'networkidle2', timeout: 60000 })
    await settle(preview)
    await preview.screenshot({ path: OUT_PREVIEW, fullPage: true })
    await preview.screenshot({ path: OUT_VIEW })
    console.log('saved', OUT)
  } finally {
    await browser.close()
  }
})()
