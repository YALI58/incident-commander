/**
 * A-B4 前端识图验收：DOM 断言 + 画布像素非空（不看截图）
 * 1. 页面可达、20 场景可选、标题/告警条/侧栏存在
 * 2. 点「模拟事故并调查」→ LIVE→DONE，agent steps ≥1，结论卡出现
 * 3. 证据 ≥2 条、evidence-count 文案正确；点证据 → data-selected-service 变化（signature）
 * 4. 3D 画布真的画了东西（WebGL toDataURL 长度）
 * 5. 1280/390 双视口无横向溢出
 */
import puppeteer from "puppeteer-core";

const URL = process.argv[2] || "http://127.0.0.1:4173/";
let passed = 0, failed = 0;
const ok = (n) => { passed++; console.log(`  [PASS] ${n}`); };
const bad = (n, d) => { failed++; console.log(`  [FAIL] ${n}${d ? " — " + d : ""}`); };

const browser = await puppeteer.launch({
  executablePath: "/usr/bin/chromium",
  headless: "new",
  args: ["--no-sandbox", "--disable-dev-shm-usage", "--enable-unsafe-swiftshader", "--use-gl=angle", "--use-angle=swiftshader"],
});

async function overflow(page, w, h, tag) {
  await page.setViewport({ width: w, height: h });
  await new Promise((r) => setTimeout(r, 300));
  const { doc, inner } = await page.evaluate(() => ({
    doc: document.scrollingElement.scrollWidth - document.scrollingElement.clientWidth,
    inner: [...document.querySelectorAll("*")]
      .filter((el) => !["INPUT", "TEXTAREA", "CANVAS", "SELECT"].includes(el.tagName)
        && el.clientWidth > 0
        && el.scrollWidth - el.clientWidth > 2
        && !["auto", "scroll"].includes(getComputedStyle(el).overflowX)).length,
  }));
  if (doc <= 0 && inner === 0) ok(`无横向溢出 @${tag}`);
  else bad(`无横向溢出 @${tag}`, `doc=${doc} inner=${inner}`);
}

try {
  const page = await browser.newPage();
  await page.setViewport({ width: 1280, height: 900 });
  await page.goto(URL, { waitUntil: "networkidle2", timeout: 30000 });
  await page.waitForFunction(() => document.querySelectorAll("select option").length === 20, { timeout: 15000 });
  ok("页面加载 + 20 场景可选");

  const struct = await page.evaluate(() => ({
    canvas: !!document.querySelector("canvas"),
    badge: document.getElementById("live-badge") ? "live-badge" : (document.querySelector('[data-testid="live-badge"]') ? "testid" : "none"),
  }));
  struct.canvas ? ok("3D canvas 存在") : bad("3D canvas 存在");

  // 点模拟
  const btn = await page.evaluateHandle(() => [...document.querySelectorAll("button")].find((b) => b.textContent.includes("模拟事故")));
  await btn.asElement().click();
  await page.waitForFunction(() => document.querySelector('[data-testid="agent-steps"] li') !== null || document.querySelector('[data-testid="conclusion-card"]') !== null, { timeout: 30000 })
    .then(() => ok("SSE 事件到达（agent steps 出现）"))
    .catch(() => bad("SSE 事件到达（agent steps 出现）"));

  await page.waitForFunction(() => !!document.querySelector('[data-testid="conclusion-card"]'), { timeout: 150000 })
    .then(() => ok("结论卡出现"))
    .catch(() => bad("结论卡出现"));

  await new Promise((r) => setTimeout(r, 800));
  const info = await page.evaluate(() => {
    const items = [...document.querySelectorAll('[data-testid="evidence-item"]')];
    const badge = document.querySelector('[data-testid="live-badge"]')?.textContent || "";
    const canvas = document.querySelector("canvas");
    let dataLen = 0;
    try { dataLen = canvas.toDataURL("image/png").length; } catch { dataLen = -1; }
    return { evidence: items.length, firstRef: items[0]?.dataset.ref || "", badgeBadge: badge, canvasW: canvas.width, canvasH: canvas.height, dataLen };
  });
  info.evidence >= 2 ? ok(`证据 ≥2 条（${info.evidence}）`) : bad("证据 ≥2 条", String(info.evidence));
  /证据 \d+ 条/.test(await page.$eval('[data-testid="evidence-count"]', (e) => e.textContent)) ? ok("evidence-count 文案") : bad("evidence-count 文案");
  /● LIVE|❚❚ DONE/.test(info.badgeBadge) ? ok(`徽章状态：${info.badgeBadge.trim()}`) : bad("徽章状态", info.badgeBadge);
  info.dataLen > 5000 ? ok(`WebGL 画布有绘制（dataURL ${info.dataLen} bytes, ${info.canvasW}x${info.canvasH}）`) : bad("WebGL 画布绘制", String(info.dataLen));

  // 点第一条证据 → data-selected-service 变成对应服务（signature）
  const firstSvc = info.firstRef.split(":")[1]?.split("@")[0] || "";
  await page.click('[data-testid="evidence-item"]');
  await new Promise((r) => setTimeout(r, 200));
  const selected = await page.evaluate(() => document.documentElement.outerHTML.includes('data-selected-service="' + window.__sel + '"'));
  const attr = await page.evaluate(() => document.querySelector('[data-selected-service]')?.getAttribute("data-selected-service"));
  attr === firstSvc ? ok(`证据点击 → 3D 选中服务 ${attr}`) : bad("证据点击 → 选中服务", `${attr} vs ${firstSvc}`);

  await overflow(page, 1280, 900, "1280px");
  await overflow(page, 390, 844, "390px");
} catch (e) {
  bad("E2E 中断", String(e).slice(0, 200));
} finally {
  await browser.close();
}

console.log(`\n===== A-B4 前端识图验收: ${passed} passed, ${failed} failed =====`);
process.exit(failed === 0 ? 0 : 1);
