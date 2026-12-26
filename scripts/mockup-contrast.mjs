#!/usr/bin/env node
// Measures the contrast of a prototype or another page of the running application, or of a ui-designer mockup, against
// WCAG 2.2 AA, in the light and the dark theme, so that it is measured rather than estimated. Text (SC 1.4.3) goes
// through the color-contrast rule of axe-core. Non-text contrast (SC 1.4.11, 3:1), which no open-source engine checks,
// is measured here: icons, the boundaries of text fields and of checkboxes, radios and switches, and the keyboard focus
// indicator.
//
//   node scripts/mockup-contrast.mjs .screens/<change>/mockups/<screen>.html
//   node scripts/mockup-contrast.mjs http://localhost:4200/<path> [--as <email>] [--width <px>] [--click "<locator>"]...
//
// A page of the application needs the stack up (scripts/stack.mjs). The script signs in as --as (a development user of
// README.md, coordinator@mentorhub.local by default), and clicks each --click in order before measuring, to open a menu
// or a dialog; a locator is a Playwright selector, such as "role=button[name='Create track']".
//
// Exit code 1 when anything fails, 0 otherwise; what cannot be measured is listed for a look by eye, without failing.
//
// What a mockup must follow for the measurement to hold (ui-designer's definition says it too):
// - The dark theme is the `dark` class on <html>, as in the app; the script sets it itself on a mockup.
// - An icon with no visible text beside it in the same element (an icon-only button) must reach 3:1; one with text beside it is
//   listed below 3:1 without failing. aria-hidden does not exempt an icon.
// - Each frame has an id; a finding names the nearest ancestor with one.
// - Disabled controls (disabled, aria-disabled="true") are exempt, as WCAG exempts inactive components.
//
// The background of a non-text element is the composite of the background colors of its ancestors, the page white
// under them; an ancestor with a background image or a gradient makes it unknown. Overlap by positioned elements
// outside the ancestor chain is not seen: mockups show popovers as static copies in the flow.
//
// A mockup is opened from file:// and nothing else is loaded: every other request is aborted. A page of the application
// loads only from localhost.
import { createRequire } from 'node:module';
import { existsSync, realpathSync } from 'node:fs';
import path from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const require = createRequire(path.join(root, 'frontend', 'package.json'));
// playwright comes with @playwright/cli, which pins it; declare it in frontend/package.json if the cli stops doing so.
const { chromium } = require('playwright');
const axeSource = require('axe-core').source;

const TEXT_RULE = 'color-contrast';
const NON_TEXT = 3;
const TAB_LIMIT = 400;

const APP = 'http://localhost:4200';
const PASSWORD = 'mentorhub'; // of every development user (README.md)

function usage(message) {
  console.error(`${message}\nUsage: node scripts/mockup-contrast.mjs .screens/<change>/mockups/<screen>.html
       node scripts/mockup-contrast.mjs ${APP}/<path> [--as <email>] [--width <px>] [--click "<locator>"]...`);
  process.exit(2);
}
const [arg, ...rest] = process.argv.slice(2);
if (!arg) usage('Nothing to measure.');
const inApp = URL.canParse(arg) && new URL(arg).origin === APP;
const options = { as: 'coordinator@mentorhub.local', width: 1440, clicks: [] };
for (let i = 0; i < rest.length; i += 2) {
  const value = rest[i + 1];
  if (!inApp || value === undefined) usage(`Unexpected: ${rest[i]}`);
  if (rest[i] === '--as') options.as = value;
  else if (rest[i] === '--width' && Number(value) >= 320) options.width = Number(value);
  else if (rest[i] === '--click') options.clicks.push(value);
  else usage(`Unexpected: ${rest[i]} ${value}`);
}
let url = inApp ? new URL(arg).href : arg; // as the browser reports it
if (!inApp) {
  const screens = path.join(realpathSync(root), '.screens') + path.sep;
  const file = existsSync(path.resolve(arg)) ? realpathSync(path.resolve(arg)) : '';
  if (!file.startsWith(screens) || !file.endsWith('.html')) {
    usage(`Neither a page of ${APP} nor an existing .html file under ${screens}: ${arg}`);
  }
  url = pathToFileURL(file).href;
}

// Runs in the page: the measurement of non-text contrast at the current state of focus. `mode` is 'static' (icons and
// boundaries of every element) or 'focus' (the indicator of document.activeElement).
function measure({ mode, ratio, unfocused }) {
  const { Color, flattenColors, getContrast } = window.axe.commons.color;
  const parse = (s) => new Color().parseString(s);
  const round = (n) => Math.floor(n * 100) / 100;

  const frameOf = (el) => el.closest('[id]')?.id ?? '(no id)';
  const describe = (el) => {
    const name = (el.getAttribute('aria-label') || el.textContent || el.getAttribute('placeholder') || '').trim().replace(/\s+/g, ' ');
    const id = el.id ? `#${el.id}` : '';
    const cls = typeof el.className === 'string' && el.className ? `.${el.className.trim().split(/\s+/).slice(0, 2).join('.')}` : '';
    return `<${el.tagName.toLowerCase()}${id}${cls}>${name ? ` "${name.slice(0, 40)}"` : ''}`;
  };
  const visible = (el) => {
    const r = el.getBoundingClientRect();
    return r.width > 0 && r.height > 0 && el.checkVisibility({ opacityProperty: true, visibilityProperty: true });
  };
  const disabled = (el) => el.matches(':disabled, [aria-disabled="true"]') || !!el.closest('[aria-disabled="true"], fieldset:disabled');

  // The composite background behind `el`'s content: its own background included when `own`.
  const background = (el, own) => {
    const chain = [];
    for (let n = own ? el : el.parentElement; n; n = n.parentElement) chain.push(n);
    const layers = [];
    for (const n of chain) {
      const s = getComputedStyle(n);
      if (s.backgroundImage !== 'none') return { unknown: `background image on ${describe(n)}` };
      const c = parse(s.backgroundColor);
      if (c.alpha > 0) layers.push(c);
      if (c.alpha === 1) break;
    }
    let bg = new Color(255, 255, 255, 1);
    for (const c of layers.reverse()) bg = flattenColors(c, bg);
    return { color: bg };
  };
  const hex = (c) => c.toHexString();
  const finding = (kind, el, fg, bg, extra = {}) => {
    const value = round(getContrast(bg, flattenColors(fg, bg)));
    return { kind, frame: frameOf(el), element: describe(el), fg: hex(flattenColors(fg, bg)), bg: hex(bg), ratio: value, pass: value >= ratio, ...extra };
  };

  const results = [];
  const unknown = (kind, el, reason) => results.push({ kind, frame: frameOf(el), element: describe(el), unknown: reason });

  if (mode === 'static') {
    // Icons: the best-contrasting color the icon paints against the background under it. An icon with text beside it
    // in the same element (a status mark, a labelled button) is not needed to understand the content, so below 3:1 it
    // is listed, not failed; one without (an icon-only button) must reach 3:1. aria-hidden says nothing here: it marks
    // the icon of an icon-only button too.
    // A paint as the browser resolves it (var(), currentColor, inherit), through a probe in the icon's own svg.
    const resolvePaint = (svg, prop, value, color) => {
      const probe = document.createElementNS('http://www.w3.org/2000/svg', 'path');
      probe.style.color = color;
      probe.style[prop] = value;
      svg.appendChild(probe);
      const resolved = getComputedStyle(probe)[prop];
      probe.remove();
      return resolved;
    };
    const paintsOf = (svg) => {
      const paints = [];
      const add = (value, alpha, width) => {
        if (!value || value === 'none' || value.startsWith('url(') || parseFloat(width) === 0) return;
        const c = parse(value);
        c.alpha *= Number(alpha);
        if (c.alpha > 0) paints.push(c);
      };
      // A <line> paints no fill, though its computed fill is black.
      const fills = (shape) => shape.tagName.toLowerCase() !== 'line';
      const svgOpacity = Number(getComputedStyle(svg).opacity);
      for (const shape of svg.querySelectorAll('path, circle, ellipse, rect, line, polyline, polygon, use, text')) {
        const s = getComputedStyle(shape);
        const opacity = Number(s.opacity) * svgOpacity;
        const href = shape.tagName.toLowerCase() === 'use' && (shape.getAttribute('href') || shape.getAttribute('xlink:href'));
        if (href) {
          // A <use> paints its symbol in a shadow tree: read the symbol's paint attributes (the shape's, then its
          // groups' up to the symbol), inheriting from the <use>, and resolve them as the browser would.
          const target = href.startsWith('#') && document.getElementById(href.slice(1));
          if (!target) continue;
          const attr = (n, name) => {
            for (; n && n !== target.parentNode; n = n.parentNode) if (n.getAttribute?.(name) != null) return n.getAttribute(name);
            return null;
          };
          for (const inner of target.querySelectorAll('path, circle, ellipse, rect, line, polyline, polygon, text')) {
            const fill = attr(inner, 'fill');
            const stroke = attr(inner, 'stroke');
            const width = attr(inner, 'stroke-width') ?? s.strokeWidth;
            if (fills(inner)) add(fill == null ? s.fill : resolvePaint(svg, 'fill', fill, s.color), Number(s.fillOpacity) * opacity, '1');
            add(stroke == null ? s.stroke : resolvePaint(svg, 'stroke', stroke, s.color), Number(s.strokeOpacity) * opacity, width);
          }
          continue;
        }
        if (fills(shape)) add(s.fill, Number(s.fillOpacity) * opacity, '1');
        add(s.stroke, Number(s.strokeOpacity) * opacity, s.strokeWidth);
      }
      return paints;
    };
    // Text beside an icon counts only when it is seen: a visually hidden label (sr-only: 1 px, clipped) does not.
    const seenText = (parent, svg) => {
      const walker = document.createTreeWalker(parent, NodeFilter.SHOW_TEXT);
      const words = [];
      for (let t = walker.nextNode(); t; t = walker.nextNode()) {
        if (!t.textContent.trim() || svg.contains(t)) continue;
        let hidden = false;
        for (let n = t.parentElement; n && n !== parent.parentElement; n = n.parentElement) {
          const s = getComputedStyle(n);
          const r = n.getBoundingClientRect();
          if (!visible(n) || r.width <= 1 || r.height <= 1 || (s.clip !== 'auto' && s.position === 'absolute') || s.clipPath !== 'none') { hidden = true; break; }
        }
        if (!hidden) words.push(t.textContent.trim());
      }
      return words.join(' ');
    };
    for (const svg of document.querySelectorAll('svg')) {
      if (svg.parentElement?.closest('svg') || !visible(svg) || disabled(svg)) continue;
      const bg = background(svg, false);
      if (bg.unknown) { unknown('icon', svg, bg.unknown); continue; }
      let paints;
      try {
        paints = paintsOf(svg);
      } catch (e) {
        unknown('icon', svg, `a paint that cannot be read (${e.message})`);
        continue;
      }
      if (!paints.length) { unknown('icon', svg, 'paints nothing measurable'); continue; }
      const best = paints.map((c) => finding('icon', svg, c, bg.color)).sort((a, b) => b.ratio - a.ratio)[0];
      const parent = svg.parentElement;
      if (parent) best.element = `<svg> in ${describe(parent)}`;
      const label = parent ? seenText(parent, svg) : '';
      if (!best.pass && label) { best.pass = true; best.beside = label.slice(0, 40); }
      results.push(best);
    }

    // Boundaries: a text field, a checkbox, radio or switch must be told apart from what surrounds it, by its fill or its
    // border. A button with a text label needs no boundary (WCAG Understanding 1.4.11), so buttons are not measured.
    const FIELDS = [
      'input:not([type]), input[type=text], input[type=search], input[type=email], input[type=password], input[type=number],',
      'input[type=tel], input[type=url], input[type=date], input[type=time], input[type=datetime-local], input[type=month],',
      'input[type=week], input[type=checkbox], input[type=radio], textarea, select,',
      '[role=textbox], [role=combobox], [role=searchbox], [role=spinbutton], [role=checkbox], [role=radio], [role=switch]',
    ].join(' ');
    for (const el of document.querySelectorAll(FIELDS)) {
      if (!visible(el) || disabled(el) || el.closest('[aria-hidden="true"]')) continue;
      const outside = background(el, false);
      if (outside.unknown) { unknown('boundary', el, outside.unknown); continue; }
      const s = getComputedStyle(el);
      const fill = flattenColors(parse(s.backgroundColor), outside.color);
      const candidates = [finding('boundary', el, fill, outside.color, { by: 'fill' })];
      for (const side of ['Top', 'Right', 'Bottom', 'Left']) {
        if (s[`border${side}Style`] === 'none' || parseFloat(s[`border${side}Width`]) === 0) continue;
        candidates.push(finding('boundary', el, parse(s[`border${side}Color`]), outside.color, { by: `border-${side.toLowerCase()}` }));
      }
      if (s.appearance !== 'none' && el.matches('input[type=checkbox], input[type=radio], select')) {
        unknown('boundary', el, 'drawn by the browser (appearance is not none)');
        continue;
      }
      results.push(candidates.sort((a, b) => b.ratio - a.ratio)[0]);
    }
    return results;
  }

  // Focus: the indicator of the focused element, by outline or by a box-shadow ring, against the background outside.
  const el = document.activeElement;
  if (!el || el === document.body || !visible(el)) return results;
  const s = getComputedStyle(el);
  const outside = background(el, false);
  if (outside.unknown) { unknown('focus', el, outside.unknown); return results; }
  const rings = [];
  if (s.outlineStyle === 'auto') {
    // The browser's own focus ring is exempt from 1.4.11 only while the author has not changed its color or width.
    const probe = document.createElement('div');
    // Chromium's own: outline: -webkit-focus-ring-color auto 1px.
    probe.style.cssText = 'outline: -webkit-focus-ring-color auto 1px; position: absolute; visibility: hidden';
    document.body.appendChild(probe);
    const ua = getComputedStyle(probe);
    const own = ua.outlineColor === s.outlineColor && ua.outlineWidth === s.outlineWidth;
    probe.remove();
    if (own) {
      unknown('focus', el, "the browser's default focus ring (outline-style auto), exempt from SC 1.4.11");
      return results;
    }
    rings.push({ color: s.outlineColor, by: `outline auto ${s.outlineWidth}`, against: outside.color });
  } else if (s.outlineStyle !== 'none' && parseFloat(s.outlineWidth) > 0) {
    rings.push({ color: s.outlineColor, by: `outline ${s.outlineWidth}`, against: outside.color });
  }
  if (s.boxShadow && s.boxShadow !== 'none') {
    // Computed box-shadow: "<color> <x> <y> <blur> <spread>[ inset], ..." with the color first. An inset ring is drawn
    // on the element's own background.
    const shadows = s.boxShadow.split(/,(?![^(]*\))/).map((x) => x.trim());
    for (const shadow of shadows) {
      const m = shadow.match(/^((?:[a-z-]+\([^)]*\))|#[0-9a-f]+|[a-z]+)\s+(-?[\d.]+)px\s+(-?[\d.]+)px\s+([\d.]+)px\s+(-?[\d.]+)px/i);
      if (!m) continue;
      const [, color, , , blur, spread] = m;
      if (!(parseFloat(spread) > 0 && parseFloat(blur) <= parseFloat(spread))) continue;
      if (shadow.includes('inset')) {
        const inside = background(el, true);
        if (inside.unknown) continue;
        rings.push({ color, by: `inset box-shadow ring ${spread}px`, against: inside.color });
      } else rings.push({ color, by: `box-shadow ring ${spread}px`, against: outside.color });
    }
  }
  // A border that changes color on focus is an indicator too: the best of the ring and the border counts.
  const before = unfocused;
  if (before && before.borderTopColor !== s.borderTopColor && s.borderTopStyle !== 'none' && parseFloat(s.borderTopWidth) > 0) {
    rings.push({ color: s.borderTopColor, by: 'border color on focus', against: outside.color });
  }
  if (rings.length) {
    const best = rings.map((r) => finding('focus', el, parse(r.color), r.against, { by: r.by })).sort((a, b) => b.ratio - a.ratio)[0];
    results.push(best);
    return results;
  }
  const changed = before && ['backgroundColor', 'color', 'textDecorationLine'].some((p) => before[p] !== s[p]);
  if (changed) unknown('focus', el, 'shown by a change of background or text, not by an outline, a ring or a border');
  else results.push({ kind: 'focus', frame: frameOf(el), element: describe(el), ratio: 0, pass: false, by: 'no visible focus indicator' });
  return results;
}

const browser = await chromium.launch();
let failed = 0;
try {
  const context = await browser.newContext({ viewport: { width: options.width, height: 900 } });
  const page = await context.newPage();
  const allowed = (target) => target === url || target.startsWith('data:') || (inApp && new URL(target).hostname === 'localhost');
  await page.route('**/*', (route) => (allowed(route.request().url()) ? route.continue() : route.abort()));
  const errors = [];
  page.on('pageerror', (e) => errors.push(e.message));

  if (inApp) {
    await page.goto(url);
    await page.locator('#username').fill(options.as);
    await page.locator('#password').fill(PASSWORD);
    await page.locator('#kc-login').click();
    await page.waitForURL((u) => u.origin === APP && !u.searchParams.has('code'));
    await page.waitForLoadState('networkidle');
  }

  for (const theme of ['light', 'dark']) {
    // Opened anew for each theme, so that the clicks start from the same state. The application follows the system's
    // theme in a new context and sets the class and `color-scheme` itself; a mockup gets only the class, below.
    if (inApp) await page.emulateMedia({ colorScheme: theme });
    await page.goto(url);
    if (inApp) await page.waitForLoadState('networkidle');
    if (page.url() !== url) throw new Error(`The page redirected to ${page.url()}: does ${options.as} have access to it?`);
    // Transitions would let a measurement read a color or a ring halfway: after a theme switch, right after a Tab.
    await page.addStyleTag({ content: '*, *::before, *::after { transition: none !important; animation: none !important; }' });
    await page.addScriptTag({ content: axeSource });
    if (!inApp) await page.evaluate((dark) => document.documentElement.classList.toggle('dark', dark), theme === 'dark');
    for (const locator of options.clicks) await page.locator(locator).click();
    if (!options.clicks.length) await page.evaluate(() => document.activeElement?.blur());

    const axe = await page.evaluate(async (rule) => {
      const r = await window.axe.run(document, { runOnly: { type: 'rule', values: [rule] }, resultTypes: ['violations', 'incomplete'] });
      const pick = (nodes, pass) =>
        nodes.map((n) => {
          const d = n.any[0]?.data ?? {};
          const el = document.querySelector(n.target[0]);
          return {
            kind: 'text',
            frame: el?.closest('[id]')?.id ?? '(no id)',
            element: n.target.join(' '),
            text: (el?.textContent ?? '').trim().replace(/\s+/g, ' ').slice(0, 40),
            fg: d.fgColor, bg: d.bgColor, ratio: d.contrastRatio, expected: d.expectedContrastRatio,
            pass, unknown: pass === undefined ? d.messageKey ?? n.any[0]?.message : undefined,
          };
        });
      return [...pick(r.violations.flatMap((v) => v.nodes), false), ...pick(r.incomplete.flatMap((v) => v.nodes), undefined)];
    }, TEXT_RULE);

    const statics = await page.evaluate(measure, { mode: 'static', ratio: NON_TEXT });

    // The focus indicator as the keyboard shows it: Tab through the page and measure each element it reaches.
    const unfocused = await page.evaluate(() => {
      window.__mcStyles = new Map();
      for (const el of document.querySelectorAll('*')) {
        const s = getComputedStyle(el);
        window.__mcStyles.set(el, { borderTopColor: s.borderTopColor, backgroundColor: s.backgroundColor, color: s.color, textDecorationLine: s.textDecorationLine });
      }
      return true;
    });
    const focus = [];
    const seen = new Set();
    for (let i = 0; i < TAB_LIMIT && unfocused; i++) {
      await page.keyboard.press('Tab');
      const key = await page.evaluate(() => {
        const el = document.activeElement;
        if (!el || el === document.body) return null;
        el.__mcKey ??= Math.random().toString(36).slice(2);
        return el.__mcKey;
      });
      if (key === null) { if (seen.size) break; continue; }
      if (seen.has(key)) break;
      seen.add(key);
      const before = await page.evaluate(() => window.__mcStyles.get(document.activeElement));
      focus.push(...(await page.evaluate(measure, { mode: 'focus', ratio: NON_TEXT, unfocused: before })));
    }

    const all = [...axe, ...statics, ...focus];
    const bad = all.filter((r) => r.pass === false);
    const unsure = all.filter((r) => r.unknown);
    failed += bad.length;
    const measured = { text: 0, icon: 0, boundary: 0, focus: 0 };
    for (const r of [...statics, ...focus]) if (!r.unknown) measured[r.kind]++;
    console.log(`\n## ${theme} theme`);
    console.log(`Measured: text by axe (violations and incomplete listed below), ${measured.icon} icons, ${measured.boundary} boundaries, ${measured.focus} focus indicators.`);
    console.log(bad.length ? `\nFail (${bad.length}):` : '\nFail: none');
    for (const r of bad) {
      const need = r.kind === 'text' ? r.expected : `${NON_TEXT}:1`;
      const what = r.kind === 'text' ? `${r.element} "${r.text}"` : `${r.element}${r.by ? ` (${r.by})` : ''}`;
      console.log(`- [${r.kind}] #${r.frame} ${what}: ${r.ratio}:1, needs ${need}${r.fg ? `; ${r.fg} on ${r.bg}` : ''}`);
    }
    const beside = statics.filter((r) => r.beside);
    if (beside.length) {
      console.log(`\nIcons below ${NON_TEXT}:1 with text beside them, not required by SC 1.4.11 (${beside.length}):`);
      for (const r of beside) console.log(`- [icon] #${r.frame} ${r.element} beside "${r.beside}": ${r.ratio}:1; ${r.fg} on ${r.bg}`);
    }
    if (unsure.length) {
      console.log(`\nNot measured, look by eye (${unsure.length}):`);
      for (const r of unsure) console.log(`- [${r.kind}] #${r.frame} ${r.element}${r.text ? ` "${r.text}"` : ''}: ${r.unknown}`);
    }
  }
  if (errors.length) {
    console.log(`\nPage errors: ${errors.join('; ')}`);
    failed += errors.length;
  }
} finally {
  await browser.close();
}
console.log(failed ? `\nFAIL: ${failed}` : '\nPASS');
process.exit(failed ? 1 : 0);
