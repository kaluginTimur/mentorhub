#!/usr/bin/env node
// Runs Bombadil (frontend/bombadil/) on the screens a change reaches, as every persona that sees them, at two widths,
// and writes one report. Run it from frontend/:
//
//   node scripts/bombadil.mjs                    the screens the diff against origin/main reaches (committed or not)
//   node scripts/bombadil.mjs --base <ref>       against another base
//   node scripts/bombadil.mjs --screens /tracks/:id,/profile   these routes, whatever the diff
//   node scripts/bombadil.mjs --all              every screen
//   options: --time 90s (per run), --parallel 4, --budget 540s (the whole call), --personas admin,student,
//            --widths desktop,narrow, --dry-run (the screens, the runs and an estimate of the time, split into calls
//            that fit the budget)
//
// What it does: builds the development configuration with its module graph, serves it on :4300 with /api proxied to
// :8080, brings the backend up with scripts/stack.mjs, runs each pair of a screen and a persona at each width for the
// whole time, and reports each violation with the number of runs that found it, and which changed files ran. Runs are
// not deterministic outside Antithesis, so a violation is not replayed: one found by several runs is checked by hand,
// one found by a single run is only listed, and a property that fires without a defect is fixed in the property.
// Bombadil changes the data (statuses, mentors, profile text): the stack this run started is stopped at the end, so the
// next start restores the sample center; a backend that was already running is left as it is, and the report says it
// needs a restart. It fixes nothing. A run that would end past the budget is not started: the report lists it, the
// stack is stopped all the same, and the report gives the --screens call for the rest. The budget keeps a call within a
// caller's time limit, such as an agent's 10-minute shell call, so that the stack is never left running.
//
// Why its own build, not the stack's dev server: choosing the screens a diff reaches needs the build's module graph
// (--stats-json), which only `ng build` gives, so the build is made anyway; serving it then keeps coverage reading the
// source maps from disk and lets the runner's own server record every API answer of 400 or more with the user. (Since
// 0.8.1 the dev server's modules no longer break Bombadil's instrumentation, antithesishq/bombadil#500.)
//
// Exit codes: 0 no violation, 2 a violation, 3 no violation but runs skipped by the budget, 1 the run itself failed.
import { spawn, spawnSync } from 'node:child_process';
import fs from 'node:fs';
import http from 'node:http';
import os from 'node:os';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const frontend = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const root = path.resolve(frontend, '..');
const work = path.join(root, '.bombadil');
const PORT = 4300;
const ORIGIN = `http://localhost:${PORT}`;
const KEYCLOAK = 'http://localhost:8180';

const PERSONAS = {
  admin: 'admin@mentorhub.local',
  coordinator: 'coordinator@mentorhub.local',
  mentor: 'mentor@mentorhub.local',
  student: 'student@mentorhub.local',
};
const ALL = Object.keys(PERSONAS);
const WIDTHS = { desktop: [1280, 800], narrow: [390, 844] };
// Rough costs for the budget, beyond the runs' own time: a run's start, sign-in, trace reading and screenshots; the
// stack's start when the backend does not answer yet (it starts the dev server too); stopping the stack.
const RUN_OVERHEAD = 45;
const STACK_START = 180;
const STACK_STOP = 30;

// Every lazy route component of app.routes.ts, with the URL a run starts at (sample center ids) and the personas
// that see it; a route that is not a screen to explore is in NOT_RUN with the reason. A route in neither fails the run.
const SCREENS = [
  { route: '/', entry: 'src/app/features/shell/home.ts', url: '/', personas: ALL },
  {
    route: '/users',
    entry: 'src/app/features/users/users-list.ts',
    url: '/users',
    personas: ['admin'],
  },
  {
    route: '/users/:id',
    entry: 'src/app/features/users/user-page.ts',
    url: '/users/00000000-0000-4000-a000-000000000119', // Daniel Kim: roles, history of more than one page
    personas: ['admin'],
  },
  {
    route: '/tracks',
    entry: 'src/app/features/tracks/tracks-list.ts',
    url: '/tracks',
    personas: ['admin', 'coordinator'],
  },
  {
    route: '/tracks/:id',
    entry: 'src/app/features/tracks/track-page.ts',
    url: '/tracks/00000000-0000-4000-f000-000000000001', // Software Engineering, coordinated by coordinator@
    personas: ['admin', 'coordinator'],
  },
  {
    route: '/invitations',
    entry: 'src/app/features/invitations/invitations-list.ts',
    url: '/invitations',
    personas: ['admin'],
  },
  {
    route: '/my-enrollment',
    entry: 'src/app/features/enrollments/my-enrollment-page.ts',
    url: '/my-enrollment',
    personas: ['student'],
  },
  {
    route: '/my-students',
    entry: 'src/app/features/enrollments/my-students-page.ts',
    url: '/my-students',
    personas: ['mentor'],
  },
  {
    route: '/profile',
    entry: 'src/app/features/profile/my-profile.ts',
    url: '/profile',
    personas: ALL,
  },
];
const NOT_RUN = {
  'src/app/features/shell/shell.ts': 'the frame of every screen: a change to it reaches them all',
  'src/app/features/access/access-screen.ts': 'shown only to a user without full access',
  'src/app/features/access/unavailable-page.ts': 'shown only when the backend fails',
  'src/app/features/invite/invite-page.ts': 'public, needs an invitation token',
};

// Files of the main chunk that only list routes. A change to them does not take every screen as other global code does:
// the screen a route adds is reached through its own files. A change to the routes alone (a guard) needs --screens.
const ROUTE_LISTS = ['src/app/app.routes.ts', 'src/environments/dev-tools.ts'];

// --- Arguments ---

function parseArgs(argv) {
  const options = {
    base: 'origin/main',
    time: '90s',
    parallel: 4,
    budget: '540s',
    personas: ALL,
    widths: Object.keys(WIDTHS),
  };
  for (let i = 0; i < argv.length; i++) {
    const arg = argv[i];
    const value = () => argv[++i] ?? fail(`${arg} needs a value`);
    if (arg === '--base') options.base = value();
    else if (arg === '--screens') options.screens = value().split(',');
    else if (arg === '--all') options.all = true;
    else if (arg === '--time') options.time = value();
    else if (arg === '--parallel') options.parallel = Number(value());
    else if (arg === '--budget') options.budget = value();
    else if (arg === '--personas') options.personas = value().split(',');
    else if (arg === '--widths') options.widths = value().split(',');
    else if (arg === '--dry-run') options.dryRun = true;
    else fail(`unknown option ${arg}`);
  }
  if (!Number.isInteger(options.parallel) || options.parallel < 1)
    fail('--parallel needs a whole number of at least 1');
  options.seconds = seconds(options.time) ?? fail('--time needs a duration such as 90s, 2m or 1h');
  options.budgetSeconds =
    seconds(options.budget) ?? fail('--budget needs a duration such as 540s or 9m');
  for (const p of options.personas) if (!PERSONAS[p]) fail(`unknown persona ${p}`);
  for (const w of options.widths) if (!WIDTHS[w]) fail(`unknown width ${w}`);
  return options;
}

function seconds(duration) {
  const m = /^(\d+)([smh])$/.exec(duration);
  return m ? Number(m[1]) * { s: 1, m: 60, h: 3600 }[m[2]] : null;
}

function fail(message) {
  console.error(`bombadil: ${message}`);
  process.exit(1);
}

function run(command, args, opts = {}) {
  const result = spawnSync(command, args, { encoding: 'utf8', maxBuffer: 1 << 28, ...opts });
  if (result.status !== 0 && !opts.allowFailure) {
    fail(`${command} ${args.join(' ')} failed:\n${result.stdout ?? ''}${result.stderr ?? ''}`);
  }
  return result;
}

// --- The routes in app.routes.ts against the table ---

function checkRouteTable() {
  const routes = fs.readFileSync(path.join(frontend, 'src/app/app.routes.ts'), 'utf8');
  const entries = [...routes.matchAll(/import\('\.\/([^']+)'\)/g)].map((m) => `src/app/${m[1]}.ts`);
  const known = new Set([...SCREENS.map((s) => s.entry), ...Object.keys(NOT_RUN)]);
  const missing = entries.filter((e) => !known.has(e));
  if (missing.length) {
    fail(
      `app.routes.ts loads ${missing.join(', ')}, which is in neither SCREENS nor NOT_RUN of this script`,
    );
  }
}

// --- Build, and the screens a change reaches ---

function build() {
  const out = path.join(work, 'build');
  run(
    'npx',
    ['ng', 'build', '--configuration', 'development', '--output-path', out, '--stats-json'],
    {
      cwd: frontend,
      stdio: ['ignore', 'pipe', 'pipe'],
    },
  );
  return {
    dir: path.join(out, 'browser'),
    stats: JSON.parse(fs.readFileSync(path.join(out, 'browser-stats.json'))),
  };
}

function changedFiles(base) {
  const git = (...args) => run('git', args, { cwd: root }).stdout.split('\n').filter(Boolean);
  run('git', ['rev-parse', '--verify', base], { cwd: root });
  const mergeBase = git('merge-base', base, 'HEAD')[0];
  const files = new Set([
    ...git('diff', '--name-only', '--merge-base', base),
    ...git('ls-files', '--others', '--exclude-standard'),
  ]);
  const changed = [...files]
    .filter((f) => f.startsWith('frontend/') && !f.endsWith('.spec.ts'))
    .map((f) => f.slice(9));
  return { changed, mergeBase };
}

/**
 * The source a changed file is built from: a component's template or style is not an input of the build's module
 * graph, so it stands for the component that names it, its sibling `.ts` by the project's naming, else the `.ts` in
 * its folder whose templateUrl or styleUrl names it.
 */
function asBuilt(file) {
  if (!/\.(html|css|scss)$/.test(file) || file.startsWith('src/styles')) return file;
  const sibling = file.replace(/\.(html|css|scss)$/, '.ts');
  if (fs.existsSync(path.join(frontend, sibling))) return sibling;
  const dir = path.dirname(path.join(frontend, file));
  const name = `./${path.basename(file)}`;
  const owner = fs.existsSync(dir)
    ? fs
        .readdirSync(dir)
        .filter((f) => f.endsWith('.ts') && !f.endsWith('.spec.ts'))
        .find((f) => fs.readFileSync(path.join(dir, f), 'utf8').includes(`'${name}'`))
    : undefined;
  return owner ? path.relative(frontend, path.join(dir, owner)).split(path.sep).join('/') : file;
}

/**
 * The source files an output loads: its own and those of the chunks it imports statically, and with `dynamic` also
 * those it loads with import(), except the chunks in `stop` (other screens, which a screen reaches by navigation).
 */
function closure(stats, output, { dynamic = false, stop = new Set() } = {}) {
  const seen = new Set();
  const inputs = new Set();
  const visit = (name) => {
    if (seen.has(name) || !stats.outputs[name]) return;
    seen.add(name);
    for (const input of Object.keys(stats.outputs[name].inputs ?? {})) inputs.add(input);
    for (const imp of stats.outputs[name].imports ?? []) {
      if (imp.kind === 'import-statement') visit(imp.path);
      else if (dynamic && imp.kind === 'dynamic-import' && !stop.has(imp.path)) visit(imp.path);
    }
  };
  visit(output);
  return inputs;
}

/**
 * The screens a changed file reaches: all of them for global code (main, the shell, styles) but none for a list of
 * routes, else those whose lazy chunk loads it.
 */
function reach(stats, changed) {
  const outputs = Object.entries(stats.outputs);
  const entryOutput = (entry) => outputs.find(([, o]) => o.entryPoint === entry)?.[0];
  // Main and the shell by static imports only: what they load with import() is the routes, not every screen.
  const main = closure(stats, entryOutput('src/main.ts'));
  const shell = closure(stats, entryOutput('src/app/features/shell/shell.ts'));
  const routeChunks = new Set(
    [...SCREENS.map((s) => s.entry), ...Object.keys(NOT_RUN)].map(entryOutput).filter(Boolean),
  );
  const perScreen = SCREENS.map((s) => ({
    screen: s,
    inputs: closure(stats, entryOutput(s.entry), { dynamic: true, stop: routeChunks }),
  }));
  const built = new Set(outputs.flatMap(([, o]) => Object.keys(o.inputs ?? {})));
  const reached = new Map();
  const notBuilt = [];
  for (const file of changed.map(asBuilt)) {
    if (ROUTE_LISTS.includes(file)) continue;
    const global =
      main.has(file) || shell.has(file) || file.startsWith('src/styles') || file === 'src/main.ts';
    if (!global && !built.has(file)) {
      if (file.startsWith('src/') && !notBuilt.includes(file)) notBuilt.push(file);
      continue;
    }
    for (const { screen, inputs } of perScreen) {
      if (global || inputs.has(file)) reached.set(screen.route, screen);
    }
  }
  return { screens: [...reached.values()], notBuilt };
}

// --- The static server ---

/** The user of a request: the `email` claim of its bearer token, read without verifying it (the backend does). */
function userOf(req) {
  const token = /^Bearer (.+)$/.exec(req.headers.authorization ?? '')?.[1];
  try {
    const claims = JSON.parse(Buffer.from(token.split('.')[1], 'base64url').toString());
    return claims.email ?? claims.preferred_username ?? '?';
  } catch {
    return 'anonymous';
  }
}

/** Serves the build and proxies /api to :8080; every API answer of 400 or more goes to `apiErrors`. */
function serve(dir, apiErrors) {
  const types = {
    '.js': 'text/javascript',
    '.css': 'text/css',
    '.html': 'text/html',
    '.map': 'application/json',
    '.json': 'application/json',
    '.woff2': 'font/woff2',
    '.svg': 'image/svg+xml',
    '.ico': 'image/x-icon',
    '.png': 'image/png',
  };
  const server = http.createServer((req, res) => {
    if (req.url.startsWith('/api/') || req.url === '/api') {
      const upstream = http.request(
        { host: 'localhost', port: 8080, path: req.url, method: req.method, headers: req.headers },
        (r) => {
          res.writeHead(r.statusCode ?? 502, r.headers);
          r.pipe(res);
          if ((r.statusCode ?? 502) < 400) return;
          let body = '';
          r.on('data', (d) => body.length < 2000 && (body += d));
          r.on('end', () => {
            let type = '';
            try {
              type = JSON.parse(body).type ?? '';
            } catch {
              // not a problem document
            }
            apiErrors.push({
              time: new Date().toISOString().slice(11, 23),
              user: userOf(req),
              request: `${req.method} ${req.url}`,
              status: r.statusCode,
              type,
            });
          });
        },
      );
      upstream.on('error', () => {
        res.writeHead(502);
        res.end();
      });
      req.pipe(upstream);
      return;
    }
    let file = path.join(dir, decodeURIComponent(req.url.split('?')[0]));
    if (!file.startsWith(dir) || !fs.existsSync(file) || fs.statSync(file).isDirectory()) {
      file = path.join(dir, 'index.html');
    }
    res.writeHead(200, { 'content-type': types[path.extname(file)] ?? 'application/octet-stream' });
    fs.createReadStream(file).pipe(res);
  });
  return new Promise((resolve, reject) => {
    server.once('error', (e) =>
      reject(
        e.code === 'EADDRINUSE' ? new Error(`port ${PORT} is taken; another Bombadil run?`) : e,
      ),
    );
    server.listen(PORT, () => resolve(server));
  });
}

// --- One run ---

function chrome() {
  if (process.env.CHROME) return process.env.CHROME;
  const cache = path.join(os.homedir(), '.cache/ms-playwright');
  const dir = fs.existsSync(cache)
    ? fs
        .readdirSync(cache)
        .filter((d) => /^chromium-\d+$/.test(d))
        .sort()
        .pop()
    : null;
  const binary = dir && path.join(cache, dir, 'chrome-linux64/chrome');
  if (!binary || !fs.existsSync(binary)) {
    fail(
      "no Chromium: install Playwright's (npx playwright-cli install-browser chromium) or set CHROME",
    );
  }
  return binary;
}

/** The names of the properties in properties.ts: its own and the defaults it re-exports. */
function propertyNames() {
  const source = fs.readFileSync(path.join(frontend, 'bombadil/properties.ts'), 'utf8');
  const own = [...source.matchAll(/^export const (\w+)/gm)].map((m) => m[1]);
  const reexported = [...source.matchAll(/^export \{([^}]*)\}/gm)].flatMap((m) =>
    m[1]
      .split(',')
      .map((n) => n.trim())
      .filter(Boolean),
  );
  return [...reexported, ...own];
}

/** The entry of one run: the properties, and the actions of its persona and screen. */
function writeEntry(dir, job) {
  const rel = (p) => path.relative(dir, p).split(path.sep).join('/');
  fs.copyFileSync(
    path.join(frontend, 'node_modules/axe-core/axe.min.js'),
    path.join(dir, 'axe.txt'),
  );
  const args = { email: PERSONAS[job.persona], start: job.screen.url };
  const entry = path.join(dir, 'entry.ts');
  fs.writeFileSync(
    entry,
    [
      `export { ${propertyNames().join(', ')} } from '${rel(path.join(frontend, 'bombadil/properties.ts'))}';`,
      `import { runOn } from '${rel(path.join(frontend, 'bombadil/actions.ts'))}';`,
      `import axeSource from './axe.txt' with { type: 'text' };`,
      `export const run = runOn({ ...${JSON.stringify(args)}, axeSource });`,
      '',
    ].join('\n'),
  );
  return entry;
}

function bombadil(args, env) {
  return new Promise((resolve) => {
    const child = spawn(path.join(frontend, 'node_modules/.bin/bombadil'), args, {
      cwd: frontend,
      env,
      stdio: ['ignore', 'pipe', 'pipe'],
    });
    let output = '';
    child.stdout.on('data', (d) => (output += d));
    child.stderr.on('data', (d) => (output += d));
    child.on('close', (code) => resolve({ code, output }));
  });
}

function readTrace(file) {
  const result = run(path.join(frontend, 'node_modules/.bin/bombadil'), ['trace', '--json', file], {
    allowFailure: true,
  });
  if (result.status !== 0) return [];
  return (
    result.stdout
      .split('\n')
      .filter(Boolean)
      .map((line) => JSON.parse(line))
      // Bombadil 0.8.1 may end a trace with a time-limited action record that has no metadata.
      .filter((record) => record.metadata)
  );
}

/** One key per property, and per axe rule for the axe property, with the first state that violated it. */
function violations(states) {
  const found = new Map();
  for (const state of states) {
    for (const v of state.metadata.violations ?? []) {
      const rules = v.name === 'noAccessibilityViolations' ? axeRules(v) : [null];
      for (const rule of rules) {
        const key = rule ? `${v.name}: ${rule.id}` : v.name;
        if (!found.has(key))
          found.set(key, { key, property: v.name, rule, state: state.index, detail: v.violation });
      }
    }
  }
  return found;
}

/** The axe findings of an axe violation: the `axeFindings` snapshot Bombadil keeps with it. */
function axeRules(v) {
  const search = (node) => {
    if (Array.isArray(node)) return node.map(search).find(Boolean) ?? null;
    if (node && typeof node === 'object') {
      if (node.name === 'axeFindings' && Array.isArray(node.value)) return node.value;
      return Object.values(node).map(search).find(Boolean) ?? null;
    }
    return null;
  };
  const rules = search(v.violation);
  return rules?.length ? rules : [{ id: 'unknown', targets: [] }];
}

function actionsBefore(states, index, count = 8) {
  return states
    .slice(Math.max(0, index - count + 1), index + 1)
    .map((s) => JSON.stringify(s.metadata.action))
    .filter((a) => a !== 'null');
}

/** One pair of a screen and a persona at one width, explored for the whole time limit. */
async function runJob(job, options, env) {
  const dir = path.join(options.out, job.id);
  fs.mkdirSync(dir, { recursive: true });
  const entry = writeEntry(dir, job);
  const [width, height] = WIDTHS[job.width];
  const startUrl = `${ORIGIN}${job.screen.url}`;
  const trace = path.join(dir, 'trace.bin');
  const symbols = path.join(dir, 'symbols.jsonl');
  const result = await bombadil(
    [
      'browser',
      'test',
      startUrl,
      entry,
      '--headless',
      '--allow-url',
      `${ORIGIN}/*`,
      '--allow-url',
      `${KEYCLOAK}/*`,
      '--width',
      String(width),
      '--height',
      String(height),
      '--time-limit',
      options.time,
      '--output-path',
      trace,
      '--coverage-symbols',
      symbols,
    ],
    env,
  );
  fs.writeFileSync(path.join(dir, 'output.txt'), result.output);
  // A run that crashed keeps what it found before: its trace is read all the same.
  const error = result.code !== 0 && result.code !== 2 ? lastLines(result.output) : null;
  const states = fs.existsSync(trace) ? readTrace(trace) : [];
  if (error && !states.length) return { job, error };
  const found = [...violations(states).values()];
  const shots = path.join(dir, 'screenshots');
  fs.mkdirSync(shots, { recursive: true });
  for (const v of found) {
    v.actions = actionsBefore(states, v.state);
    run(
      path.join(frontend, 'node_modules/.bin/bombadil'),
      ['trace', '--state', String(v.state), '--screenshots', shots, trace],
      { allowFailure: true },
    );
    const shot = fs.readdirSync(shots).find((f) => f.startsWith(`${v.state}.`));
    v.screenshot = shot ? path.relative(root, path.join(shots, shot)) : null;
  }
  return {
    job,
    error,
    dir,
    trace,
    reproduce: `npx bombadil browser test ${startUrl} ${path.relative(frontend, entry)} --reproduce ${path.relative(frontend, trace)}`,
    states: states.length,
    onStart: states.filter((s) => s.metadata.state.url?.startsWith(startUrl)).length,
    found,
    branches: new Set(states.flatMap((s) => s.metadata.state.branches ?? [])),
    symbols,
  };
}

function lastLines(text, n = 15) {
  return text.trim().split('\n').slice(-n).join('\n');
}

// --- Whether the changed code ran: Bombadil's block symbols through the build's source maps ---

const VLQ = Object.fromEntries(
  [...'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/'].map((c, i) => [c, i]),
);

/** For each generated line of a script, the sources that line was built from. */
function sourcesByLine(mapFile) {
  const map = JSON.parse(fs.readFileSync(mapFile, 'utf8'));
  const lines = [];
  let source = 0;
  map.mappings.split(';').forEach((line, i) => {
    const sources = new Set();
    for (const segment of line.split(',')) {
      if (!segment) continue;
      const values = [];
      let value = 0;
      let shift = 0;
      for (const c of segment) {
        const digit = VLQ[c];
        value += (digit & 31) << shift;
        if (digit & 32) shift += 5;
        else {
          values.push(value & 1 ? -(value >> 1) : value >> 1);
          value = 0;
          shift = 0;
        }
      }
      if (values.length >= 4) {
        source += values[1];
        sources.add(map.sources[source]);
      }
    }
    lines[i + 1] = sources;
  });
  return lines;
}

function coverage(results, changed, buildDir) {
  const maps = new Map();
  const perFile = new Map(changed.map((f) => [f, { blocks: new Set(), ran: new Set() }]));
  for (const r of results) {
    if (!r.symbols || !fs.existsSync(r.symbols)) continue;
    for (const line of fs.readFileSync(r.symbols, 'utf8').split('\n')) {
      if (!line) continue;
      const symbol = JSON.parse(line);
      const script = path.join(buildDir, symbol.script);
      if (!maps.has(script))
        maps.set(script, fs.existsSync(`${script}.map`) ? sourcesByLine(`${script}.map`) : []);
      for (const source of maps.get(script)[symbol.line] ?? []) {
        const entry = perFile.get(source);
        if (!entry) continue;
        entry.blocks.add(symbol.id);
        if (r.branches.has(symbol.id)) entry.ran.add(symbol.id);
      }
    }
  }
  return perFile;
}

// --- The stack ---

function stackStart() {
  const result = run('node', ['scripts/stack.mjs', 'start'], {
    cwd: root,
    timeout: 600000,
    allowFailure: true,
  });
  if (result.status !== 0)
    fail(`the stack did not start:\n${lastLines(result.stdout + result.stderr)}`);
  const token = result.stdout.match(/stack\.mjs stop (\w+)/)?.[1] ?? null;
  const backendStarted = /backend: starting/.test(result.stdout);
  return { token, backendStarted };
}

// --- Report ---

/** Each violation key across the runs: the runs that found it, the first of them in the order of the matrix. */
function byKey(results) {
  const groups = new Map();
  for (const r of results) {
    for (const v of r.found ?? []) {
      if (!groups.has(v.key)) groups.set(v.key, { key: v.key, first: v, firstRun: r, runs: [] });
      groups.get(v.key).runs.push(r);
    }
  }
  return [...groups.values()].sort((a, b) => b.runs.length - a.runs.length);
}

function report({
  options,
  changed,
  reached,
  notBuilt,
  jobs,
  results,
  cover,
  stack,
  apiErrors,
  skipped,
}) {
  const lines = [`# Bombadil run ${path.basename(options.out)}`, ''];
  const groups = byKey(results);
  // runs with a trace, a crashed one included; `failed`: runs that ended in an error
  const completed = results.filter((r) => r.states !== undefined);
  const failed = results.filter((r) => r.error).length;
  lines.push(
    `Base: ${options.screens || options.all ? 'not used (screens given)' : `${options.base}, merge base ${options.mergeBase.slice(0, 10)}`}. Runs: ${results.length} of ${options.time} each` +
      `${skipped.length ? `, ${skipped.length} skipped by the budget of ${options.budget}` : ''}` +
      `${failed ? `, ${failed} failed (what a crashed run found before is counted)` : ''}. Violations: ${groups.length}.`,
    '',
  );
  if (!options.screens && !options.all) {
    lines.push('## Screens the change reaches', '');
    lines.push(reached.length ? reached.map((s) => `- \`${s.route}\``).join('\n') : '- none', '');
    if (notBuilt.length)
      lines.push(`Changed sources in no chunk of the build: ${notBuilt.join(', ')}`, '');
  }
  const runName = (r) => `\`${r.job.screen.route}\` ${r.job.persona} ${r.job.width}`;
  lines.push('## Violations', '');
  if (!groups.length) lines.push(`None in ${completed.length} runs.`, '');
  for (const g of groups) {
    const { first: v, firstRun: r } = g;
    lines.push(`### ${g.key}: found in ${g.runs.length} of ${completed.length} runs`, '');
    lines.push(`- runs: ${g.runs.map(runName).join(', ')}`);
    if (v.rule?.targets?.length)
      lines.push(`- elements: ${v.rule.targets.map((t) => `\`${t}\``).join(', ')}`);
    lines.push(
      `- first found by ${runName(r)}, state ${v.state}${v.screenshot ? `, \`${v.screenshot}\`` : ''}`,
    );
    lines.push(`- actions before: ${v.actions.join(' → ')}`);
    lines.push(
      `- replay, a hint only (a replay may diverge outside Antithesis): \`${r.reproduce}\` (from \`frontend/\`)`,
    );
    lines.push('');
  }
  if (skipped.length) {
    lines.push(
      '## Skipped by the budget',
      '',
      ...skipped.map((j) => `- ${runName({ job: j })}`),
      '',
      'The rest, from `frontend/`, each call in turn:',
      '',
      ...restCalls(skipped, options).map((c) => `- \`${c}\``),
      '',
    );
  }
  lines.push('## Runs', '');
  for (const r of results) {
    if (r.states !== undefined) {
      lines.push(
        `- ${runName(r)}: ${r.states} states, ${r.onStart} on the start screen; ` +
          `${r.found.length ? r.found.map((v) => v.key).join(', ') : 'no violation'}. Trace: \`${path.relative(root, r.trace)}\`.`,
      );
    }
    if (r.error) lines.push(`- ${runName(r)}: the run failed:`, '', '```', r.error, '```', '');
  }
  lines.push('');
  const changedSources = [...cover].filter(([file]) => file.startsWith('src/'));
  if (changedSources.length) {
    lines.push('## Whether the changed code ran', '');
    for (const [file, c] of changedSources) {
      lines.push(
        c.blocks.size
          ? `- \`${file}\`: ${c.ran.size} of ${c.blocks.size} branches ran`
          : `- \`${file}\`: no instrumented branch (it has none, or no run loaded it)`,
      );
    }
    lines.push('');
  }
  lines.push('## API answers of 400 or more', '');
  if (!apiErrors.length) lines.push('None.', '');
  else {
    lines.push(
      'Expected ones (a conflict the screen explains) are here too. The time is UTC, as in the traces.',
      '',
      '| Time | User | Request | Status | Problem type |',
      '|---|---|---|---|---|',
      ...apiErrors.map(
        (e) => `| ${e.time} | ${e.user} | \`${e.request}\` | ${e.status} | ${e.type} |`,
      ),
      '',
    );
  }
  lines.push('## Data', '');
  lines.push(
    stack.backendStarted
      ? 'The backend this run started is stopped: its next start restores the sample center.'
      : '**The backend was already running: Bombadil changed its data. Restart it before anyone looks at the screens.**',
    '',
  );
  const file = path.join(options.out, 'report.md');
  fs.writeFileSync(file, lines.join('\n'));
  return { file, violations: groups.length };
}

// --- The matrix and the budget ---

function jobsOf(screens, options) {
  return screens.flatMap((screen) =>
    screen.personas
      .filter((p) => options.personas.includes(p))
      .flatMap((persona) =>
        options.widths.map((width) => ({
          id: `${screen.route.replace(/[^a-z]+/gi, '-').replace(/^-|-$/g, '') || 'home'}.${persona}.${width}`,
          screen,
          persona,
          width,
        })),
      ),
  );
}

/** Calls that run exactly the skipped runs: per screen, the personas that share the same skipped widths. */
function restCalls(skipped, options) {
  const calls = new Map();
  for (const route of [...new Set(skipped.map((j) => j.screen.route))]) {
    const widthsOf = new Map();
    for (const j of skipped.filter((j) => j.screen.route === route))
      widthsOf.set(j.persona, [...(widthsOf.get(j.persona) ?? []), j.width]);
    for (const [persona, widths] of widthsOf) {
      const key = `${route} ${widths.join(',')}`;
      calls.set(key, { route, widths, personas: [...(calls.get(key)?.personas ?? []), persona] });
    }
  }
  return [...calls.values()].map(
    (c) =>
      `node scripts/bombadil.mjs --screens ${c.route} --personas ${c.personas.join(',')} --widths ${c.widths.join(',')} --time ${options.time}`,
  );
}

/** The screens in groups whose runs fit, in order; a screen too long for any call is a group of its own. */
function split(screens, options, fits) {
  const groups = [];
  for (const screen of screens) {
    const last = groups.at(-1);
    if (last && fits(jobsOf([...last, screen], options).length)) last.push(screen);
    else groups.push([screen]);
  }
  return groups;
}

async function backendAnswers() {
  try {
    const res = await fetch('http://localhost:8080/actuator/health', {
      signal: AbortSignal.timeout(3000),
    });
    return res.ok;
  } catch {
    return false;
  }
}

// --- Main ---

async function main() {
  const options = parseArgs(process.argv.slice(2));
  checkRouteTable();
  const stamp = new Date().toISOString().replace(/[:.]/g, '-').slice(0, 19);
  options.out = path.join(work, 'runs', stamp);

  const begin = Date.now();
  const elapsed = () => (Date.now() - begin) / 1000;
  console.log('Building the development configuration...');
  const { dir: buildDir, stats } = build();
  const { changed, mergeBase } = changedFiles(options.base);
  options.mergeBase = mergeBase;
  let reached = [];
  let notBuilt = [];
  let screens;
  if (options.all) screens = SCREENS;
  else if (options.screens) {
    screens = options.screens.map(
      (r) => SCREENS.find((s) => s.route === r) ?? fail(`unknown screen ${r}`),
    );
  } else {
    console.log(`Base: ${options.base}, merge base ${mergeBase.slice(0, 10)}.`);
    ({ screens: reached, notBuilt } = reach(stats, changed));
    screens = reached;
    const lists = ROUTE_LISTS.filter((f) => changed.includes(f));
    if (lists.length)
      console.log(
        `Changed lists of routes, which take no screen by themselves: ${lists.join(', ')}. ` +
          'If an existing route changed (a guard, a path), name its screen with --screens.',
      );
    if (notBuilt.length)
      console.log(
        `Changed sources in no chunk of the build (they reach no screen): ${notBuilt.join(', ')}`,
      );
  }
  const jobs = jobsOf(screens, options);
  console.log(`Screens: ${screens.map((s) => s.route).join(', ') || 'none'}; ${jobs.length} runs.`);
  const stackStartCost = (await backendAnswers()) ? 0 : STACK_START;
  const estimate = (n) =>
    elapsed() +
    stackStartCost +
    Math.ceil(n / options.parallel) * (options.seconds + RUN_OVERHEAD) +
    STACK_STOP;
  if (options.dryRun) {
    console.log(
      `Estimate: about ${Math.round(estimate(jobs.length) / 60)} min with this build` +
        `${stackStartCost ? ' and a cold backend' : ''}; the budget is ${options.budget}.`,
    );
    if (jobs.length && estimate(jobs.length) > options.budgetSeconds) {
      console.log('Over the budget; calls that each fit it:');
      for (const group of split(screens, options, (n) => estimate(n) <= options.budgetSeconds))
        console.log(`  node scripts/bombadil.mjs --screens ${group.map((s) => s.route).join(',')}`);
    }
    return 0;
  }
  if (!jobs.length) {
    console.log('No screen is reached by the change: nothing to run.');
    return 0;
  }
  fs.mkdirSync(options.out, { recursive: true });

  // Chromium is found before the stack starts: a failure after it would leave the stack running.
  const env = { ...process.env, CHROME: chrome() };
  const stack = stackStart();
  const apiErrors = [];
  const results = [];
  const skipped = [];
  let server = null;
  try {
    server = await serve(buildDir, apiErrors);
    const queue = [...jobs];
    const worker = async () => {
      for (let job = queue.shift(); job; job = queue.shift()) {
        if (elapsed() + options.seconds + RUN_OVERHEAD + STACK_STOP > options.budgetSeconds) {
          skipped.push(job);
          continue;
        }
        console.log(`Running ${job.id}...`);
        results.push(await runJob(job, options, env));
      }
    };
    await Promise.all(Array.from({ length: Math.max(1, options.parallel) }, worker));
  } finally {
    server?.close();
    if (stack.token)
      run('node', ['scripts/stack.mjs', 'stop', stack.token], { cwd: root, allowFailure: true });
  }
  results.sort((a, b) => jobs.indexOf(a.job) - jobs.indexOf(b.job));
  skipped.sort((a, b) => jobs.indexOf(a) - jobs.indexOf(b));
  if (skipped.length)
    console.log(`Skipped by the budget: ${skipped.length} runs (the report says which).`);
  const cover = coverage(results, changed, buildDir);
  const { file, violations: found } = report({
    options,
    changed,
    reached,
    notBuilt,
    jobs,
    results,
    cover,
    stack,
    apiErrors,
    skipped,
  });
  console.log(`Report: ${path.relative(root, file)}`);
  if (results.some((r) => r.error)) return 1;
  return found ? 2 : skipped.length ? 3 : 0;
}

main().then(
  (code) => process.exit(code),
  (error) => fail(error.stack ?? String(error)),
);
