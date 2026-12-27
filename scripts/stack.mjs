#!/usr/bin/env node
// Brings up the local stack (backend on :8080, frontend dev server on :4200) for browser checks, and stops what it
// started. Run it in the foreground: it returns once both answer, or fails within a time limit with the log's tail.
// Each service it starts runs in its own process group, recorded under .screens/stack/ with the token of the run that
// started it; `stop <token>` stops only the groups of that run, never a process found by name or port, so one agent
// cannot stop a stack another agent or the owner is using. A service that already answers is used as it is when it runs
// from this checkout; `start` refuses one from another live checkout, and stops one left by a deleted worktree under
// .claude/worktrees/, the only service it stops without having started it. A start keeps the logs of the last ten
// earlier starts of each service beside the current one. The Docker services that Spring Boot starts from
// infra/compose.yaml stay up, as after a person's run.
//
// A recorded group is recognized without the clock or the uptime, which shift under WSL after the host sleeps: by a
// variable in the environment of its processes that names the run (Linux), or else by its leader's start time. A group
// that is alive but cannot be recognized is never signalled, its state file is kept, and the script says so.
//
//   node scripts/stack.mjs start          start what is not running, wait until both answer, print the run's token
//   node scripts/stack.mjs status         whether each answers, which run started it, or which checkout it runs from
//   node scripts/stack.mjs stop <token>   stop what the run with that token started
import { execFileSync, spawn } from 'node:child_process';
import { randomBytes } from 'node:crypto';
import { existsSync, mkdirSync, openSync, readdirSync, readFileSync, readlinkSync, renameSync, rmSync, statSync, writeFileSync } from 'node:fs';
import { homedir } from 'node:os';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const dir = path.join(root, '.screens', 'stack');
const lock = path.join(dir, 'start.lock');
const nvmExec = path.join(homedir(), '.nvm', 'nvm-exec');
const LOCK_WAIT = 420;
// Set in the environment of a service and so of every process it starts: '<run token>:<service>'.
const MARK = 'MENTORHUB_STACK_RUN';
// The format of a state file. An older one records values that cannot be checked reliably.
const STATE_VERSION = 2;
// Linux; macOS has no /proc.
const BOOT_ID = '/proc/sys/kernel/random/boot_id';
const bootId = existsSync(BOOT_ID) ? readFileSync(BOOT_ID, 'utf8').trim() : null;
// A start keeps the log of the service's previous start, renamed with its time, so that a later start does not lose
// what an earlier run met; only this many earlier logs of each service are kept.
const KEPT_LOGS = 10;

const SERVICES = [
  {
    name: 'backend',
    cwd: path.join(root, 'backend'),
    command: 'exec ./mvnw spring-boot:run',
    url: 'http://localhost:8080/actuator/health',
    port: 8080,
    healthy: (status, body) => status === 200 && body.includes('"UP"'),
    limit: 300,
    ready: /Started \S+ in [\d.]+ seconds/g,
    failed: /APPLICATION FAILED TO START|BUILD FAILURE|\[ERROR\]/g,
  },
  {
    name: 'frontend',
    cwd: path.join(root, 'frontend'),
    command: existsSync(nvmExec) ? `exec ${nvmExec} npm start` : 'exec npm start',
    url: 'http://localhost:4200',
    port: 4200,
    healthy: (status) => status === 200,
    limit: 240,
    // The dev server keeps serving the last good bundle after a failed one, so an answer alone does not mean it is up.
    ready: /Application bundle generation complete/g,
    failed: /Application bundle generation failed|✘ \[ERROR\]|npm ERR!|npm error/g,
  },
];

const stateFile = (s) => path.join(dir, `${s.name}.json`);
const logFile = (s) => path.join(dir, `${s.name}.log`);
const rel = (p) => path.relative(root, p);
const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

function alive(pid, group = false) {
  try {
    process.kill(group ? -pid : pid, 0);
    return true;
  } catch {
    return false;
  }
}

// The process group and the start time, in clock ticks since boot, from the text of /proc/<pid>/stat. The command name
// before them is in parentheses and may itself hold spaces and parentheses.
function parseStat(text) {
  const fields = text.slice(text.lastIndexOf(')') + 1).trim().split(' ');
  return { pgrp: Number(fields[2]), start: fields[19] };
}

function procStat(pid) {
  try {
    return parseStat(readFileSync(`/proc/${pid}/stat`, 'utf8'));
  } catch {
    return null;
  }
}

const pids = () => readdirSync('/proc').filter((f) => /^\d+$/.test(f)).map(Number).sort((a, b) => a - b);

// A value that stays the same for the life of a process and differs for another one that later gets its id. On Linux
// the boot id and the ticks since that boot, which no clock change moves; on macOS the start time the kernel stored.
function processStart(pid) {
  if (bootId !== null) {
    const stat = procStat(pid);
    return stat ? `${bootId}:${stat.start}` : null;
  }
  try {
    const env = { ...process.env, TZ: 'UTC', LC_ALL: 'C' };
    return execFileSync('ps', ['-o', 'lstart=', '-p', String(pid)], { encoding: 'utf8', env }).trim() || null;
  } catch {
    return null;
  }
}

// Whether any process of the group carries the run's mark. False where there is no /proc.
function marked(pgid, mark) {
  if (bootId === null) return false;
  return pids().some((pid) => {
    if (procStat(pid)?.pgrp !== pgid) return false;
    try {
      return readFileSync(`/proc/${pid}/environ`, 'utf8').split('\0').includes(`${MARK}=${mark}`);
    } catch {
      return false;
    }
  });
}

function readState(s) {
  try {
    return JSON.parse(readFileSync(stateFile(s), 'utf8'));
  } catch {
    return null;
  }
}

// Whether the recorded group is still the one the run started:
//   'ours'    it is, and may be signalled;
//   'gone'    it no longer runs (a group with the same id is another one);
//   'unsure'  a group with that id is alive and nothing tells whose it is: never signalled, its record kept.
function ownership(state, name) {
  if (!state || !Number.isInteger(state.pgid) || state.pgid <= 1 || !alive(state.pgid, true)) return 'gone';
  if (marked(state.pgid, `${state.token}:${name}`)) return 'ours';
  if (state.version !== STATE_VERSION || !state.leaderStart) return 'unsure';
  if (bootId !== null && !state.leaderStart.startsWith(`${bootId}:`)) return 'gone';
  // Without a leader and a mark: the group may be what is left of ours, or a later one that took the id and lost its
  // own leader.
  const leader = processStart(state.pgid);
  if (leader === null) return 'unsure';
  return leader === state.leaderStart ? 'ours' : 'gone';
}

// The record of a service and what became of its group.
function recorded(s) {
  const state = readState(s);
  return { state, verdict: ownership(state, s.name) };
}

const unsure = (s, state) =>
  `the process group ${state.pgid} recorded for run ${state.token} is alive but cannot be confirmed as that run's; ` +
  `left alone. Ask the owner; do not stop it yourself. The owner's steps: list it with \`pgrep -lf -g ${state.pgid}\`; ` +
  `if it is this stack's, stop it with \`kill -- -${state.pgid}\`, otherwise delete ${rel(stateFile(s))}`;

async function answers(s) {
  try {
    const res = await fetch(s.url, { signal: AbortSignal.timeout(3000) });
    return s.healthy(res.status, await res.text());
  } catch {
    return false;
  }
}

function log(s) {
  return existsSync(logFile(s)) ? readFileSync(logFile(s), 'utf8') : '';
}

const lastIndex = (re, text) => Math.max(-1, ...[...text.matchAll(re)].map((m) => m.index));

// The log of a service this script started reports a failure after its last success.
const logFailed = (s) => lastIndex(s.failed, log(s)) > lastIndex(s.ready, log(s));

function tail(s, lines = 30) {
  return existsSync(logFile(s)) ? log(s).split('\n').slice(-lines).join('\n') : '(no log)';
}

// The inodes of the sockets listening on the port, from the text of /proc/net/tcp or tcp6.
function listeningInodes(table, port) {
  return table
    .split('\n')
    .map((line) => line.trim().split(/\s+/))
    .filter((f) => f[3] === '0A' && parseInt(f[1].split(':')[1], 16) === port)
    .map((f) => f[9]);
}

// Read from /proc rather than asked from lsof, which lists neither the socket nor the directory of a process whose
// command name has an unbalanced parenthesis, as `ng serve (mentorhub-web)` has once cut to 15 characters.
function procListener(port) {
  const sockets = new Set();
  for (const table of ['/proc/net/tcp', '/proc/net/tcp6']) {
    try {
      for (const inode of listeningInodes(readFileSync(table, 'utf8'), port)) sockets.add(`socket:[${inode}]`);
    } catch {
      // No IPv6.
    }
  }
  if (sockets.size === 0) return null;
  for (const pid of pids()) {
    try {
      if (!readdirSync(`/proc/${pid}/fd`).some((fd) => sockets.has(readLink(`/proc/${pid}/fd/${fd}`)))) continue;
    } catch {
      continue; // Another user's, or gone.
    }
    const cwd = cwdOf(pid);
    if (cwd) return { pid, cwd };
  }
  return null;
}

// The process listening on the service's port and its working directory, when the system can tell.
function listener(s) {
  if (bootId !== null) return procListener(s.port);
  try {
    const pid = execFileSync('lsof', ['-wnP', `-iTCP:${s.port}`, '-sTCP:LISTEN', '-t'], { encoding: 'utf8', stdio: ['ignore', 'pipe', 'ignore'] }).split('\n')[0].trim();
    const out = execFileSync('lsof', ['-wa', '-p', pid, '-d', 'cwd', '-Fn'], { encoding: 'utf8', stdio: ['ignore', 'pipe', 'ignore'] });
    const cwd = out.split('\n').find((l) => l.startsWith('n'))?.slice(1);
    return cwd ? { pid: Number(pid), cwd } : null;
  } catch {
    return null;
  }
}

// Where a running service comes from. Worktrees under .claude/worktrees/ lie inside this checkout's folder but are
// other checkouts. A deleted one (the system marks the directory "(deleted)") serves code nobody can be working on.
function origin(s) {
  const found = listener(s);
  if (found === null) return { kind: 'unknown', text: 'checkout unknown: check that it serves this checkout' };
  const cwd = found.cwd.replace(/ \(deleted\)$/, '');
  const worktrees = path.join(root, '.claude', 'worktrees') + path.sep;
  const inside = cwd === root || cwd.startsWith(root + path.sep);
  if (inside && !cwd.startsWith(worktrees)) return { kind: 'this', text: `runs from this checkout (${cwd})` };
  // The path exactly as the system gave it: a live folder whose name ends in " (deleted)" exists, a removed one does not.
  if (cwd.startsWith(worktrees) && !existsSync(found.cwd)) {
    return { kind: 'deleted', text: `runs from a deleted worktree, ${cwd}`, pid: found.pid, cwd };
  }
  return { kind: 'other', text: `runs from ANOTHER checkout, ${cwd}: it does not serve this checkout's code` };
}

function groupOf(pid) {
  try {
    return Number(execFileSync('ps', ['-o', 'pgid=', '-p', String(pid)], { encoding: 'utf8' }).trim()) || null;
  } catch {
    return null;
  }
}

function readLink(link) {
  try {
    return readlinkSync(link);
  } catch {
    return null;
  }
}

// The working directory of a process, as the kernel gives it: a removed one ends in " (deleted)".
function cwdOf(pid) {
  return readLink(`/proc/${pid}/cwd`);
}

// Stops a service left running by a deleted worktree, and waits until its port is free. Its whole process group only
// when every member runs from that worktree (a server started by stack.mjs or a terminal has a group of its own; one
// started from a script or an IDE may share the group with unrelated processes); otherwise the listener alone. Never
// group 0 or 1, nor this script's own group.
async function stopDeleted(s, { pid, cwd }) {
  const pgid = groupOf(pid);
  let members = [];
  try {
    members = execFileSync('ps', ['-o', 'pid=', '-g', String(pgid)], { encoding: 'utf8' }).split('\n').map((l) => l.trim()).filter(Boolean);
  } catch {
    // The group is gone, or ps cannot list it: signal the listener alone.
  }
  const fromWorktree = (p) => {
    const dir = cwdOf(p)?.replace(/ \(deleted\)$/, '');
    return dir !== undefined && (dir === cwd || dir.startsWith(cwd + path.sep));
  };
  const whole = pgid !== null && pgid > 1 && pgid !== groupOf(process.pid) && members.length > 0 && members.every(fromWorktree);
  const signal = (sig) => {
    try {
      process.kill(whole ? -pgid : pid, sig);
    } catch {
      // Already gone.
    }
  };
  signal('SIGTERM');
  for (let i = 0; i < 40 && listener(s) !== null; i++) await sleep(500);
  if (listener(s) !== null) signal('SIGKILL');
  for (let i = 0; i < 10 && listener(s) !== null; i++) await sleep(500);
  return listener(s) === null;
}

// Renames the previous log to <service>.<time it was last written>.log and deletes the oldest beyond KEPT_LOGS.
function keepPreviousLog(s) {
  if (existsSync(logFile(s))) {
    const time = statSync(logFile(s)).mtime.toISOString().replace(/[:.]/g, '-');
    renameSync(logFile(s), path.join(dir, `${s.name}.${time}.log`));
  }
  const earlier = readdirSync(dir)
    .filter((f) => f.startsWith(`${s.name}.`) && f.endsWith('.log') && f !== path.basename(logFile(s)))
    .sort();
  for (const f of earlier.slice(0, Math.max(0, earlier.length - KEPT_LOGS))) rmSync(path.join(dir, f), { force: true });
}

function launch(s, token) {
  mkdirSync(dir, { recursive: true });
  keepPreviousLog(s);
  const out = openSync(logFile(s), 'w');
  const env = { ...process.env, [MARK]: `${token}:${s.name}` };
  const child = spawn('sh', ['-c', s.command], { cwd: s.cwd, env, detached: true, stdio: ['ignore', out, out] });
  const state = { version: STATE_VERSION, pgid: child.pid, token, leaderStart: processStart(child.pid) };
  writeFileSync(stateFile(s), `${JSON.stringify(state)}\n`);
  child.unref();
  return child.pid;
}

function signalGroup(pgid, signal) {
  try {
    process.kill(-pgid, signal);
  } catch {
    // Already gone.
  }
}

// Stops the recorded group and forgets it once it no longer runs: 'stopped', 'gone' (it had already exited), or, with
// the record kept, 'unsure' (not signalled) or 'running' (it outlived SIGKILL).
async function stopGroup(s) {
  const { state, verdict } = recorded(s);
  if (verdict === 'unsure') return verdict;
  if (verdict === 'ours') {
    // Verified above, and the id cannot pass to another group while this one lives.
    const running = () => ownership(state, s.name) !== 'gone';
    signalGroup(state.pgid, 'SIGTERM');
    for (let i = 0; i < 40 && alive(state.pgid, true); i++) await sleep(500);
    if (running()) signalGroup(state.pgid, 'SIGKILL');
    for (let i = 0; i < 10 && alive(state.pgid, true); i++) await sleep(500);
    if (running()) return 'running';
  }
  rmSync(stateFile(s), { force: true });
  return verdict === 'ours' ? 'stopped' : 'gone';
}

// What `stop` and a failed `start` print for a service; false when its group may still run.
async function reportStop(s) {
  const state = readState(s);
  const result = await stopGroup(s);
  const text = {
    stopped: 'stopped',
    gone: 'had already exited',
    unsure: state && unsure(s, state),
    running: `the process group ${state?.pgid} still runs after SIGKILL; its record is kept, run \`stop\` again`,
  }[result];
  console.log(`${s.name}: ${text}`);
  return result === 'stopped' || result === 'gone';
}

// One `start` at a time: two would both launch a service that does not answer yet. A later one waits for the earlier
// one, then finds the services up and uses them.
async function acquireLock() {
  mkdirSync(dir, { recursive: true });
  const begin = Date.now();
  for (;;) {
    try {
      mkdirSync(lock);
      writeFileSync(path.join(lock, 'pid'), `${process.pid}\n`);
      process.on('exit', () => rmSync(lock, { recursive: true, force: true }));
      return;
    } catch {
      let holder = NaN;
      try {
        holder = Number(readFileSync(path.join(lock, 'pid'), 'utf8'));
      } catch {
        // Just created, the pid not written yet; or just removed.
      }
      let age = 0;
      try {
        age = Date.now() - statSync(lock).mtimeMs;
      } catch {
        continue; // Removed in between.
      }
      // A holder that died, or one killed before it wrote its pid.
      if ((Number.isInteger(holder) && holder > 0 && !alive(holder)) || (Number.isNaN(holder) && age > 10_000)) {
        rmSync(lock, { recursive: true, force: true });
        continue;
      }
      if (Date.now() - begin > LOCK_WAIT * 1000) {
        console.error(`Another \`start\` (pid ${holder}) has run for over ${LOCK_WAIT} s. A broken environment: report it with this output.`);
        process.exit(1);
      }
      await sleep(1000);
    }
  }
}

async function start() {
  await acquireLock();
  const token = randomBytes(3).toString('hex');
  const mine = [];
  const waiting = [];
  // Before anything is started: a new start would overwrite the record of a group that may still run.
  for (const s of SERVICES) {
    const { state, verdict } = recorded(s);
    if (verdict === 'unsure' && (!(await answers(s)) || origin(s).kind === 'deleted')) {
      console.error(`${s.name}: ${unsure(s, state)}, then run \`start\` again.`);
      process.exit(1);
    }
  }
  for (const s of SERVICES) {
    const found = recorded(s);
    const state = found.verdict === 'ours' ? found.state : null;
    if (state && logFailed(s)) {
      console.error(`${s.name}: started by run ${state.token}, but its last build failed. Last lines of ${rel(logFile(s))}:\n${tail(s)}`);
      process.exit(1);
    }
    const up = await answers(s);
    const from = !state && up ? origin(s) : null;
    if (from?.kind === 'deleted') {
      console.log(`${s.name}: ${from.text}; stopping it`);
      if (!(await stopDeleted(s, from))) {
        console.error(`${s.name}: could not stop the service of the deleted worktree on port ${s.port}. A broken environment: report it with this output.`);
        process.exit(1);
      }
    } else if (from?.kind === 'other') {
      console.error(`${s.name}: ${from.text}. Ask the owner to stop it, or to run against that checkout; do not stop it yourself.`);
      process.exit(1);
    }
    if (from?.kind !== 'deleted' && up) {
      console.log(`${s.name}: already running, ${state ? `started by run ${state.token}` : from.text}; ${s.url}`);
    } else if (state) {
      console.log(`${s.name}: started by run ${state.token}, still starting; log ${rel(logFile(s))}`);
      waiting.push(s);
    } else {
      console.log(`${s.name}: starting, process group ${launch(s, token)}; log ${rel(logFile(s))}`);
      mine.push(s);
      waiting.push(s);
    }
  }

  const begin = Date.now();
  while (waiting.length) {
    await sleep(2000);
    const elapsed = (Date.now() - begin) / 1000;
    for (const s of [...waiting]) {
      const reason =
        recorded(s).verdict === 'gone'
          ? 'the process exited'
          : logFailed(s)
            ? 'the log reports a failure'
            : (await answers(s))
              ? null
              : elapsed > s.limit
                ? `no answer within ${s.limit} s`
                : undefined;
      if (reason === null) {
        console.log(`${s.name}: up after ${Math.round(elapsed)} s; ${s.url}`);
        waiting.splice(waiting.indexOf(s), 1);
      } else if (reason) {
        console.error(`${s.name}: failed to start: ${reason}. Last lines of ${rel(logFile(s))}:\n${tail(s)}`);
        let stopped = true;
        for (const t of mine) stopped = (await reportStop(t)) && stopped;
        const outcome = stopped ? 'Stopped what this run started.' : 'Not all that this run started is stopped, see above.';
        console.error(`${outcome} A broken environment: report it with this output; do not work around it.`);
        process.exit(1);
      }
    }
  }
  console.log(
    mine.length
      ? `Stack is up. Run token: ${token}. When done, stop what this run started with \`node scripts/stack.mjs stop ${token}\`.`
      : 'Stack is up. This run started nothing, so it has nothing to stop.',
  );
}

async function status() {
  for (const s of SERVICES) {
    const up = await answers(s);
    const { state, verdict } = recorded(s);
    let who = up ? origin(s).text : null;
    if (verdict === 'ours') who = `started by run ${state.token} (process group ${state.pgid})`;
    if (verdict === 'unsure') who = [who, unsure(s, state)].filter(Boolean).join('; ');
    console.log(`${s.name}: ${up ? 'answers' : 'does not answer'}${who ? `, ${who}` : ''}; ${s.url}`);
  }
}

async function stop() {
  const token = process.argv[3];
  if (!token) {
    console.error('Usage: node scripts/stack.mjs stop <token>, the token `start` printed; `status` shows which run started what.');
    process.exit(2);
  }
  for (const s of SERVICES) {
    const state = readState(s);
    if (state?.token !== token) {
      console.log(`${s.name}: not started by run ${token}; left as it is`);
    } else if (!(await reportStop(s))) {
      process.exitCode = 1;
    }
  }
}

const commands = { start, status, stop };
const command = commands[process.argv[2]];
if (!command) {
  console.error('Usage: node scripts/stack.mjs start | status | stop <token>');
  process.exit(2);
}
await command();
