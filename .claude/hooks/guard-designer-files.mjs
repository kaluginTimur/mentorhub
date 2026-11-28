// PreToolUse hook of `ui-designer`: it writes mockups under .screens/ and nothing else, so a round of design never
// touches the plan, the requirements or the code.
//
// It also opens its own mockup in the mockup session of the browser skill, which can read every local file, and the page
// it opens is the one it wrote. So a mockup loads and navigates to nothing: every URL in it is `#...`, `data:` or empty,
// and it has no frames, no external resources and no script that fetches or navigates. Otherwise its page could open a
// `.env` that the Read deny rules keep from the agent, or send it out. A list of patterns stops a mistake or a careless
// copy, not a deliberate workaround (an obfuscated script); the session's commands are held by guard-bash.mjs.
import { existsSync, readFileSync } from 'node:fs';
import path from 'node:path';
import { deny, readInput, repoRoot, toPosix } from './lib.mjs';

const input = readInput();
const tool = input.tool_input ?? {};
const filePath = tool.file_path;
if (!filePath) process.exit(0);

const root = repoRoot(filePath) ?? process.env.CLAUDE_PROJECT_DIR ?? process.cwd();
const rel = toPosix(path.relative(root, path.resolve(filePath)));
if (!rel.startsWith('.screens/')) {
  deny(`${rel}: ui-designer writes only under .screens/<change>/mockups/. Put anything else in your report.`);
}

// The file as it will be after this call.
let content = tool.content;
if (content === undefined && tool.old_string !== undefined) {
  const before = existsSync(filePath) ? readFileSync(filePath, 'utf8') : '';
  content = tool.replace_all
    ? before.split(tool.old_string).join(tool.new_string ?? '')
    : before.replace(tool.old_string, () => tool.new_string ?? '');
}
if (content === undefined) process.exit(0);

// The checks run on .html files only: notes beside a mockup are never opened in the browser.
if (!rel.endsWith('.html')) process.exit(0);

// What runs as script: <script> bodies and inline handlers (onclick="..."). Prose and labels stay out of these checks.
const scripts = [
  ...[...content.matchAll(/<script\b[^>]*>([\s\S]*?)<\/script>/gi)].map((m) => m[1]),
  ...[...content.matchAll(/\son\w+\s*=\s*("([^"]*)"|'([^']*)')/gi)].map((m) => m[2] ?? m[3]),
].join('\n');

const URL_VALUE = /^\s*(#|data:|mailto:|tel:|$)/i;
// A tag is `<name` followed by whitespace, `/` or `>`, so `i<rows.length` in a script is not one; a tag inside a script
// string (`el.innerHTML = '<img src=...>'`) is.
const TAG = /<[a-zA-Z][\w-]*(?=[\s/>])[^<>]*>/g;
const URL_ATTRIBUTE = /[\s/](src|srcset|srcdoc|href|xlink:href|action|formaction|poster|background|ping|data)\s*=\s*("([^"]*)"|'([^']*)'|([^\s>]*))/gi;
const IN_CONTENT = [
  [/<(iframe|frame|object|embed|portal|base|link)\b/i, 'a frame, an embed, <base> or <link>'],
  [/<meta\b[^>]*http-equiv\s*=\s*["']?refresh/i, 'a <meta> refresh'],
  [/@import\b/, '@import'],
  [/<script\b[^>]*\btype\s*=\s*["']?module/i, 'a module script'],
];
const IN_SCRIPT = [
  [/\bfetch\s*\(|\bnew\s+(XMLHttpRequest|WebSocket|EventSource|SharedWorker|Worker)\b|\bsendBeacon\b|\bimportScripts\b|\bimport\s*\(/, 'a request'],
  [
    /\b(window|document|self|top|parent|frames|globalThis)\s*\.\s*location\b|(?<![.\w$])(?<!\b(?:const|let|var)\s+)location\s*(\.\s*\w+\s*=(?!=)|\.\s*(assign|replace|reload)\b|=(?!=)|\[)/,
    'navigation through location',
  ],
  [/\bwindow\s*\.\s*open\s*\(|(?<![.\w$])(?<!\bfunction\s+)open\s*\(|\bhistory\s*\.\s*(push|replace)State\b|\bnavigation\s*\.\s*navigate\b|\.\s*(submit|requestSubmit)\s*\(/, 'navigation'],
  [/\.\s*(src|srcset|srcdoc|href|formAction|poster)\s*=(?!=)(?!\s*["'`]#)|\bsetAttribute(NS)?\s*\([^,)]*["'`](src|srcset|srcdoc|href|xlink:href|action|formaction|poster|background|ping|data)["'`]/, 'a URL set from a script'],
  [/[{,]\s*["'`]?(src|srcset|srcdoc|href|formAction)["'`]?\s*:(?!\s*["'`]#)/, 'a URL property in an object (Object.assign)'],
  [/\bcreateElement(NS)?\s*\([^)]*["'`](iframe|frame|object|embed|portal|base|link|script|form|meta)["'`]/i, 'a frame, a script or a form built from a script'],
  [/\beval\s*\(|\bnew\s+Function\b|\bdocument\s*\.\s*write/, 'eval, Function or document.write'],
];

const problems = [];
for (const tag of content.matchAll(TAG)) {
  for (const m of tag[0].matchAll(URL_ATTRIBUTE)) {
    const value = m[3] ?? m[4] ?? m[5] ?? '';
    if (!URL_VALUE.test(value)) problems.push(`${m[1]}="${value}"`);
  }
}
for (const m of content.matchAll(/\burl\(\s*(["']?)([^)"']*)\1\s*\)/gi)) {
  if (!URL_VALUE.test(m[2])) problems.push(`url(${m[2]})`);
}
for (const [list, text] of [[IN_CONTENT, content], [IN_SCRIPT, scripts]]) {
  for (const [re, what] of list) {
    const m = re.exec(text);
    if (m) problems.push(`${what} (\`${m[0].trim()}\`)`);
  }
}

if (problems.length) {
  deny(
    `${rel}: a mockup loads and navigates to nothing, since you open it in a session that can read local files. ` +
      `Found: ${[...new Set(problems)].slice(0, 5).join('; ')}. Keep everything inline: styles in <style>, icons as ` +
      'inline <svg>, images as data: URLs, links as href="#...", the theme switch as a class toggle. ' +
      'When a harmless name trips this check (a variable called `location`, a function called `open`), rename it; ' +
      'never work around what the check is for, loading or navigating to anything.',
  );
}
