import fs from 'node:fs'

/**
 * 全站亮/深色主题浏览器走查（Headless Chrome CDP，需先启动 :9222 调试实例）。
 * 覆盖：跟随系统默认、顶栏切换、本地持久化、登录页/首页/模型管理/设计器亮色、深色回归。
 */
const BASE = 'http://localhost:5173'
const OUT = 'D:/workspace/lo-activiti5/docs/测试/三期/screenshots/'
const sleep = (ms) => new Promise((r) => setTimeout(r, ms))

const targets = await (await fetch('http://127.0.0.1:9222/json/list')).json()
const page = targets.find((t) => t.type === 'page')
const ws = new WebSocket(page.webSocketDebuggerUrl)
await new Promise((res, rej) => {
  ws.addEventListener('open', res)
  ws.addEventListener('error', rej)
})
let msgId = 0
const pending = new Map()
const errors = []
ws.addEventListener('message', (ev) => {
  const msg = JSON.parse(ev.data)
  if (msg.method === 'Runtime.exceptionThrown') errors.push(JSON.stringify(msg.params.exceptionDetails).slice(0, 400))
  if (msg.method === 'Page.javascriptDialogOpening') send('Page.handleJavaScriptDialog', { accept: true }).catch(() => {})
  if (msg.id && pending.has(msg.id)) {
    const { resolve, reject } = pending.get(msg.id)
    pending.delete(msg.id)
    if (msg.error) reject(new Error(JSON.stringify(msg.error)))
    else resolve(msg.result)
  }
})
function send(method, params = {}, timeout = 15000) {
  return new Promise((resolve, reject) => {
    const id = ++msgId
    const timer = setTimeout(() => { pending.delete(id); reject(new Error('CDP TIMEOUT ' + method)) }, timeout)
    pending.set(id, {
      resolve: (v) => { clearTimeout(timer); resolve(v) },
      reject: (e) => { clearTimeout(timer); reject(e) }
    })
    ws.send(JSON.stringify({ id, method, params }))
  })
}
async function evalJs(expression) {
  const r = await send('Runtime.evaluate', { expression, returnByValue: true, awaitPromise: true })
  if (r.exceptionDetails) throw new Error('eval: ' + JSON.stringify(r.exceptionDetails).slice(0, 700))
  return r.result.value
}
async function waitFor(expr, timeout = 25000, interval = 250) {
  const start = Date.now()
  while (Date.now() - start < timeout) {
    try { const v = await evalJs(expr); if (v) return v } catch {}
    await sleep(interval)
  }
  return null
}
async function navigate(url, wait = 900) {
  await send('Page.navigate', { url })
  await sleep(wait)
}
async function screenshot(name) {
  const { data } = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: false })
  fs.writeFileSync(OUT + name, Buffer.from(data, 'base64'))
  console.log('SHOT', name)
}
async function clickAt(x, y) {
  await send('Input.dispatchMouseEvent', { type: 'mouseMoved', x, y })
  await send('Input.dispatchMouseEvent', { type: 'mousePressed', x, y, button: 'left', clickCount: 1 })
  await send('Input.dispatchMouseEvent', { type: 'mouseReleased', x, y, button: 'left', clickCount: 1 })
  await sleep(500)
}
async function emulateSystem(value) {
  await send('Emulation.setEmulatedMedia', { features: [{ name: 'prefers-color-scheme', value }] })
  await sleep(400)
}
async function loginUi() {
  await waitFor(`!!document.querySelector('input[placeholder="请输入用户名"]')`, 15000)
  await evalJs(`(() => {
    const setV = (el, v) => {
      const setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value').set
      setter.call(el, v); el.dispatchEvent(new Event('input', { bubbles: true }));
    };
    setV(document.querySelector('input[placeholder="请输入用户名"]'), 'ADMIN');
    setV(document.querySelector('input[placeholder="请输入密码"]'), 'admin');
  })()`)
  await sleep(200)
  await evalJs(`(() => { const b = Array.from(document.querySelectorAll('button')).find(x => /登\\s*录/.test(x.innerText || '')); if (b) b.click() })()`)
  await sleep(2800)
  return (await evalJs('location.pathname')) === '/home'
}
async function chooseTheme(label) {
  await evalJs(`document.querySelector('[data-theme-switch]')?.click()`)
  await sleep(500)
  const clicked = await evalJs(`(() => {
    const target = Array.from(document.querySelectorAll('.n-dropdown-option')).find(el => (el.innerText || '').trim() === ${JSON.stringify(label)});
    if (!target) return null;
    const r = target.getBoundingClientRect();
    return { x: r.left + r.width / 2, y: r.top + r.height / 2, text: target.innerText };
  })()`)
  if (!clicked) throw new Error('未找到主题菜单项: ' + label)
  await clickAt(clicked.x, clicked.y)
  await sleep(700)
  return clicked.text
}
function assert(cond, message) {
  if (!cond) throw new Error('ASSERT FAILED: ' + message)
  console.log('PASS', message)
}
async function themeSnapshot() {
  return evalJs(`(() => {
    const cs = (sel, prop) => { const el = document.querySelector(sel); return el ? getComputedStyle(el)[prop] : null }
    return {
      theme: document.documentElement.dataset.theme,
      colorScheme: document.documentElement.style.colorScheme,
      stored: localStorage.getItem('bpmwf.theme'),
      button: document.querySelector('[data-theme-switch]')?.innerText?.trim() || null,
      appBg: getComputedStyle(document.documentElement).getPropertyValue('--app-bg').trim(),
      bodyBg: cs('body', 'backgroundColor'),
      siderBg: cs('.app-sider', 'backgroundColor'),
      headerBg: cs('.header', 'backgroundColor'),
      cardBg: cs('.n-card', 'backgroundColor'),
      chartBg: cs('.home-chart', 'backgroundColor')
    }
  })()`)
}

await send('Page.enable')
await send('Runtime.enable')
await send('Network.enable')
await send('Emulation.setDeviceMetricsOverride', { width: 1680, height: 1080, deviceScaleFactor: 1, mobile: false })

/* 0. 系统偏好为亮色、无本地记忆：默认跟随系统亮色 */
await emulateSystem('light')
await send('Network.clearBrowserCookies')
await navigate(BASE + '/login', 1200)
await evalJs(`localStorage.removeItem('bpmwf.theme')`)
await navigate(BASE + '/login', 1400)
await waitFor(`!!document.querySelector('input[placeholder="请输入用户名"]')`, 15000)
const loginSnap = await themeSnapshot()
console.log('LOGIN LIGHT', JSON.stringify(loginSnap))
assert(loginSnap.theme === 'light', '无本地记忆 + 系统亮色 → html[data-theme=light]')
assert(loginSnap.stored === null, '首次进入不提前写入本地偏好')
const loginCard = await evalJs(`(() => { const el = document.querySelector('.login-card'); if (!el) return null; const s = getComputedStyle(el); return { bg: s.backgroundColor, border: s.borderColor, shadow: s.boxShadow } })()`)
console.log('LOGIN CARD', JSON.stringify(loginCard))
assert(loginCard?.bg === 'rgb(255, 255, 255)', '登录页亮色卡片为白底')
await screenshot('主题2-全站亮色-登录Demo.png')

/* 1. 登录后首页（全站亮色：壳层 + 首页 + 图表） */
console.log('LOGIN', await loginUi())
await waitFor(`!!document.querySelector('[data-theme-switch]') && !!document.querySelector('.home-chart canvas')`, 20000)
await sleep(700)
const homeSnap = await themeSnapshot()
console.log('HOME LIGHT', JSON.stringify(homeSnap))
assert(homeSnap.theme === 'light', '登录后首页保持跟随系统亮色')
assert(homeSnap.button?.includes('跟随系统（亮色）'), '顶栏主题入口显示跟随系统（亮色）')
assert(homeSnap.siderBg === 'rgb(255, 255, 255)', '侧栏亮色为纯白')
assert(homeSnap.cardBg === 'rgb(255, 255, 255)', '首页卡片亮色为白底')
assert(homeSnap.chartBg === 'rgb(255, 255, 255)', '首页图表卡片亮色为白底')
const chartLight = await evalJs(`(() => {
  const hero = document.querySelector('.hero'); const kpi = document.querySelector('.kpi');
  const chart = document.querySelector('.home-chart');
  return { heroBg: hero ? getComputedStyle(hero).backgroundImage.slice(0, 120) : null, heroBgColor: hero ? getComputedStyle(hero).backgroundColor : null, kpiBg: kpi ? getComputedStyle(kpi).backgroundColor : null, kpiBorder: kpi ? getComputedStyle(kpi).borderColor : null, chartBorder: chart ? getComputedStyle(chart).borderColor : null }
})()`)
console.log('HOME HERO/KPI', JSON.stringify(chartLight))
assert(chartLight.kpiBg === 'rgb(255, 255, 255)', '首页 KPI 卡片亮色为白底')
assert(chartLight.chartBorder === 'rgb(226, 232, 240)', '首页图表卡片亮色边框正确')
await screenshot('主题2-全站亮色-首页Demo.png')

/* 2. 模型管理列表页亮色 */
await navigate(BASE + '/model-manage', 1600)
await waitFor(`!!document.querySelector('.n-data-table, .n-card')`, 15000)
await sleep(900)
const modelSnap = await themeSnapshot()
const modelPage = await evalJs(`(() => {
  const cards = Array.from(document.querySelectorAll('.n-card')).map(el => getComputedStyle(el).backgroundColor);
  const table = document.querySelector('.n-data-table'); const tableBg = table ? getComputedStyle(table).backgroundColor : null;
  return { theme: document.documentElement.dataset.theme, cards, tableBg, tableTh: document.querySelector('.n-data-table-th') ? getComputedStyle(document.querySelector('.n-data-table-th')).backgroundColor : null }
})()`)
console.log('MODEL PAGE', JSON.stringify(modelPage))
assert(modelSnap.theme === 'light' && modelSnap.siderBg === 'rgb(255, 255, 255)', '模型管理页全站保持亮色壳层')
assert(modelPage.cards.every((c) => c === 'rgb(255, 255, 255)') || modelPage.cards.length === 0, '模型管理页卡片为白底')
await screenshot('主题2-全站亮色-模型管理Demo.png')

/* 3. 设计器跟随全站亮色（无独立参数/按钮，无嵌套主题） */
await navigate(BASE + '/designer-v2?mode=edit&modelId=45007', 1300)
const lightDesignerReady = await waitFor(`!!document.querySelector('.designer-v2--light') && document.querySelectorAll('.bpmn-canvas .djs-shape').length >= 1 && !document.querySelector('.designer-v2__overlay')`, 30000)
await sleep(1200)
const designerSnap = await evalJs(`(() => {
  const cs = (sel, prop) => { const el = document.querySelector(sel); return el ? getComputedStyle(el)[prop] : null }
  const shape = document.querySelector('.bpmn-canvas .djs-shape .djs-visual > rect, .bpmn-canvas .djs-shape .djs-visual > circle, .bpmn-canvas .djs-shape .djs-visual > polygon')
  const label = document.querySelector('.bpmn-canvas .djs-label')
  const toolbarBtns = Array.from(document.querySelectorAll('.designer-v2__toolbar button')).map(b => b.innerText.trim())
  return {
    theme: document.documentElement.dataset.theme,
    rootClass: document.querySelector('.designer-v2')?.className,
    toolbarBg: cs('.designer-v2__toolbar', 'backgroundColor'),
    toolboxBg: cs('.designer-toolbox', 'backgroundColor'),
    panelBg: cs('.designer-v2__panel', 'backgroundColor'),
    canvasBg: cs('.bpmn-canvas', 'backgroundColor'),
    titleColor: cs('.designer-v2__title', 'color'),
    propLabelColor: cs('.prop-label', 'color'),
    shapeFill: shape ? getComputedStyle(shape).fill : null,
    shapeStroke: shape ? getComputedStyle(shape).stroke : null,
    labelFill: label ? getComputedStyle(label).fill : null,
    toolbarBtns
  }
})()`)
console.log('DESIGNER LIGHT', !!lightDesignerReady, JSON.stringify(designerSnap))
assert(!!lightDesignerReady, '设计器亮色就绪（.designer-v2--light 且画布图元加载）')
assert(designerSnap.toolbarBg === 'rgb(255, 255, 255)', '设计器工具栏亮色为白底')
assert(designerSnap.canvasBg === 'rgb(248, 250, 252)' || designerSnap.canvasBg === 'rgb(255, 255, 255)', '设计器画布亮色为浅色底')
assert(!designerSnap.toolbarBtns.some((t) => /主题/.test(t)), '设计器工具栏不再有独立主题切换按钮')
await screenshot('主题2-全站亮色-设计器Demo.png')

/* 3.1 设计器选中态与元素替换弹窗（亮色） */
const rect = await evalJs(`(() => {
  const els = Array.from(document.querySelectorAll('.bpmn-canvas .djs-shape')).filter((e) => {
    const id = e.getAttribute('data-element-id') || '';
    return !id.endsWith('_label') && !!e.querySelector('.djs-visual > rect, .djs-visual > circle, .djs-visual > polygon');
  });
  const el = els.find(e => (e.textContent || '').includes('经理审批')) || els.find(e => (e.textContent || '').trim().length > 0) || els[0];
  if (!el) return null; const r = el.getBoundingClientRect();
  return { id: el.getAttribute('data-element-id'), x: r.left + r.width / 2, y: r.top + r.height / 2 };
})()`)
console.log('CLICK SHAPE', rect)
if (rect) await clickAt(rect.x, rect.y)
await sleep(600)
const selLight = await evalJs(`(() => {
  const selected = document.querySelector('.bpmn-canvas .djs-shape.selected .djs-visual > *:first-child')
  const entry = document.querySelector('.bpmn-canvas .djs-context-pad .entry')
  return { selectedId: document.querySelector('.bpmn-canvas .djs-shape.selected')?.getAttribute('data-element-id'), stroke: selected ? getComputedStyle(selected).stroke : null, contextPad: !!entry, entryBg: entry ? getComputedStyle(entry).backgroundColor : null }
})()`)
console.log('SELECTED LIGHT', JSON.stringify(selLight))
assert(!!selLight.selectedId && selLight.contextPad, '设计器亮色选中节点与上下文操作条可见')
await screenshot('主题2-全站亮色-设计器选中Demo.png')
const opened = await evalJs(`(() => {
  const entries = Array.from(document.querySelectorAll('.bpmn-canvas .djs-context-pad .entry'));
  const el = entries.find(e => /更改|替换|更换|Change|Replace/.test((e.getAttribute('title') || '') + (e.getAttribute('data-action') || ''))) || entries.find(e => /replace/i.test(e.getAttribute('data-action') || '')) || entries[0];
  if (!el) return null; const r = el.getBoundingClientRect(); return { x: r.left + r.width/2, y: r.top + r.height/2 };
})()`)
if (opened) await clickAt(opened.x, opened.y)
await sleep(700)
const popupLight = await evalJs(`(() => {
  const p = document.querySelector('.bpmn-canvas .djs-popup');
  if (!p) return null; const s = getComputedStyle(p); return { bg: s.backgroundColor, color: s.color, border: s.borderColor };
})()`)
console.log('POPUP LIGHT', JSON.stringify(popupLight))
assert(!!popupLight && popupLight.bg !== 'rgb(13, 19, 38)', '设计器元素替换弹窗在亮色主题下为浅色样式')
await screenshot('主题2-全站亮色-设计器弹窗Demo.png')
await send('Input.dispatchKeyEvent', { type: 'keyDown', key: 'Escape', code: 'Escape', windowsVirtualKeyCode: 27 })
await send('Input.dispatchKeyEvent', { type: 'keyUp', key: 'Escape', code: 'Escape', windowsVirtualKeyCode: 27 })
await sleep(300)

/* 4. 顶栏手动切深色 → 持久化 → 刷新后保持深色（即便系统为亮色） */
await navigate(BASE + '/home', 1500)
await waitFor(`!!document.querySelector('[data-theme-switch]') && !!document.querySelector('.home-chart canvas')`, 20000)
await sleep(500)
const clickedDark = await chooseTheme('深色')
console.log('CLICKED', clickedDark)
const darkSnap = await themeSnapshot()
console.log('HOME DARK', JSON.stringify(darkSnap))
assert(darkSnap.theme === 'dark', '顶栏选择深色后 html[data-theme=dark]')
assert(darkSnap.stored === 'dark', '深色偏好写入 localStorage[bpmwf.theme]')
assert(darkSnap.button?.includes('主题：深色'), '顶栏主题文案更新为深色')
assert(darkSnap.siderBg !== 'rgb(255, 255, 255)' && darkSnap.cardBg !== 'rgb(255, 255, 255)', '深色模式恢复深色壳层与卡片')
const darkChart = await evalJs(`(() => { const el = document.querySelector('.home-chart'); const k = document.querySelector('.kpi'); return { chartBg: el ? getComputedStyle(el).backgroundColor : null, kpiBg: k ? getComputedStyle(k).backgroundColor : null } })()`)
console.log('HOME DARK CARD', JSON.stringify(darkChart))
assert(darkChart.kpiBg !== 'rgb(255, 255, 255)' && darkChart.chartBg !== 'rgb(255, 255, 255)', '深色模式首页卡片恢复深色玻璃态')
await screenshot('主题2-全站深色-首页Demo.png')
await navigate(BASE + '/home', 1500)
await waitFor(`!!document.querySelector('[data-theme-switch]') && !!document.querySelector('.home-chart canvas')`, 20000)
await sleep(600)
const reloadSnap = await themeSnapshot()
console.log('RELOAD DARK', JSON.stringify(reloadSnap))
assert(reloadSnap.theme === 'dark' && reloadSnap.stored === 'dark', '刷新后保持手动深色偏好（不被系统亮色覆盖）')

/* 4.1 设计器跟随全局深色：无独立主题类 */
await navigate(BASE + '/designer-v2?mode=edit&modelId=45007', 1300)
const darkDesignerReady = await waitFor(`!document.querySelector('.designer-v2--light') && document.querySelectorAll('.bpmn-canvas .djs-shape').length >= 1 && !document.querySelector('.designer-v2__overlay')`, 30000)
await sleep(800)
const designerDarkBg = await evalJs(`(() => { const el = document.querySelector('.bpmn-canvas'); const tb = document.querySelector('.designer-v2__toolbar'); return { canvas: el ? getComputedStyle(el).backgroundColor : null, toolbar: tb ? getComputedStyle(tb).backgroundColor : null, rootClass: document.querySelector('.designer-v2')?.className } })()`)
console.log('DESIGNER DARK', !!darkDesignerReady, JSON.stringify(designerDarkBg))
assert(!!darkDesignerReady && !designerDarkBg.rootClass.includes('designer-v2--light'), '设计器跟随全局深色（不挂 light 类）')

/* 5. 顶栏切亮色 + 再切回跟随系统，验证系统偏好实时联动 */
await navigate(BASE + '/home', 1500)
await waitFor(`!!document.querySelector('[data-theme-switch]')`, 15000)
await chooseTheme('亮色')
const manualLight = await themeSnapshot()
console.log('MANUAL LIGHT', JSON.stringify(manualLight))
assert(manualLight.theme === 'light' && manualLight.stored === 'light', '顶栏选择亮色并持久化')

await chooseTheme('跟随系统（亮色）')
const followedLight = await themeSnapshot()
console.log('FOLLOW SYSTEM LIGHT', JSON.stringify(followedLight))
assert(followedLight.theme === 'light' && followedLight.stored === 'system', '切回跟随系统：系统亮色 → 亮色')

await emulateSystem('dark')
await sleep(500)
const followedDark = await themeSnapshot()
console.log('FOLLOW SYSTEM DARK', JSON.stringify(followedDark))
assert(followedDark.theme === 'dark', '系统偏好变化为深色时自动切换深色')
assert(followedDark.button?.includes('跟随系统（深色）'), '跟随系统时顶栏实时提示系统深色')

await emulateSystem('light')
await sleep(500)
const followedLightAgain = await themeSnapshot()
assert(followedLightAgain.theme === 'light', '系统偏好恢复亮色时自动切回亮色')

console.log('RUNTIME ERRORS', errors)
console.log('ALL THEME CHECKS DONE')
ws.close()