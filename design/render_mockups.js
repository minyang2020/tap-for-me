/* Render mockups to PNG with local Chrome + playwright-core */
const fs = require('fs');
const path = require('path');
const { pathToFileURL } = require('url');
const { chromium } = require('D:/workspace/node_modules/playwright-core');

const CHROME = 'C:/Program Files/Google/Chrome/Application/chrome.exe';
const DIR = __dirname;
const SHOTS = path.join(DIR, 'screens');

(async () => {
  fs.mkdirSync(SHOTS, { recursive: true });
  const browser = await chromium.launch({ executablePath: CHROME, headless: true, args: ['--disable-gpu', '--no-sandbox', '--hide-scrollbars'] });
  try {
    const page = await browser.newPage({ viewport: { width: 1344, height: 1000 }, deviceScaleFactor: 1 });
    await page.goto(pathToFileURL(path.join(DIR, 'mockups.html')).href, { waitUntil: 'load' });
    await page.evaluate(() => document.fonts.ready);
    const h = await page.evaluate(() => document.documentElement.scrollHeight);
    await page.screenshot({ path: path.join(DIR, 'overview.png'), fullPage: true });
    console.log('overview.png', 'height', h);

    await page.goto(pathToFileURL(path.join(DIR, 'states.html')).href, { waitUntil: 'load' });
    await page.evaluate(() => document.fonts.ready);
    const sh = await page.evaluate(() => document.documentElement.scrollHeight);
    await page.screenshot({ path: path.join(DIR, 'states-board.png'), fullPage: true });
    console.log('states-board.png', 'height', sh);
    await page.close();

    const detail = await browser.newPage({ viewport: { width: 438, height: 892 }, deviceScaleFactor: 2 });
    const mains = [
      ['home-ready', '01-home-ready'], ['home-not-ready', '02-home-not-ready'], ['home-busy', '03-home-busy'],
      ['settings', '04-settings'], ['appearance', '05-appearance'], ['appearance-uploaded', '06-appearance-uploaded'],
      ['crop', '07-crop'], ['model', '08-model-settings'], ['providers', '09-provider-sheet'],
      ['contacts', '10-contacts'], ['contact-edit', '11-contact-edit'], ['about', '12-about']
    ];
    const extras = [
      ['settings-complete', 's1-settings-complete'], ['contacts-empty', 's2-contacts-empty'],
      ['contact-validation', 's3-contact-validation'], ['model-saved', 's4-model-saved'], ['model-error', 's5-model-error'],
      ['appearance-error', 's6-appearance-error']
    ];
    for (const [key, name] of mains) {
      await detail.goto(pathToFileURL(path.join(DIR, 'mockups.html')).href + '?only=' + key, { waitUntil: 'load' });
      await detail.evaluate(() => document.fonts.ready);
      await detail.screenshot({ path: path.join(SHOTS, name + '.png') });
      console.log('shot', name + '.png');
    }
    for (const [key, name] of extras) {
      await detail.goto(pathToFileURL(path.join(DIR, 'states.html')).href + '?only=' + key, { waitUntil: 'load' });
      await detail.evaluate(() => document.fonts.ready);
      await detail.screenshot({ path: path.join(SHOTS, name + '.png') });
      console.log('shot', name + '.png');
    }
    await detail.close();
  } finally {
    await browser.close();
  }
})().catch(e => { console.error(e); process.exit(1); });
