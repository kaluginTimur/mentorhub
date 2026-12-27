#!/usr/bin/env node
// The figures of /usage-review, computed from the records in .claude/usage/ (written by agent-usage.mjs --record).
// Usage: node .claude/scripts/usage-summary.mjs [<change>...]
//   The weighted totals are counted from the recorded tokens, not read from the records, so a corrected price reaches old records.
//   Without changes it reads every record, in the order of their first entry.
// Per change: size (inserted lines, scenarios or the old features' acceptance criteria), the effort each agent type ran
// at, Opus, Sonnet and Haiku weighted totals, Opus per inserted line (also without the spec phase) and per scenario or
// criterion, Opus per phase, the
// coordinator's (main) calls and output per call; per agent type: runs, calls, average and largest last context, rebuild
// share (rebuild tokens at their write price over the weighted total), share of the change's Opus, inspections, and the
// 1-hour share of cache writes. A record with spawnedBy (the top-level agent type it works for) has its own row,
// `type>nested`, and is also counted in its type's row "with nested" figures.
// Then the range of each change-level figure over the changes given, with the change at each end, so that a review
// quotes ranges instead of recalling them.
import { existsSync, readdirSync, readFileSync } from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { CHECKED, weighRecord } from './usage-weights.mjs';

const dir = path.join(path.dirname(fileURLToPath(import.meta.url)), '..', 'usage');
const load = (change) =>
  readFileSync(path.join(dir, `${change}.jsonl`), 'utf8')
    .split('\n')
    .filter((l) => l.trim())
    .map((l) => JSON.parse(l))
    .map((l) => (l.type === 'agent' ? { ...l, ...weighRecord(l) } : l));

let changes = process.argv.slice(2);
if (!changes.length) {
  changes = readdirSync(dir)
    .filter((f) => f.endsWith('.jsonl'))
    .map((f) => f.slice(0, -6))
    .map((c) => [c, load(c).map((l) => l.recordedAt).sort()[0] ?? ''])
    .sort((a, b) => a[1].localeCompare(b[1]))
    .map(([c]) => c);
}
changes = changes.filter((c) => {
  if (existsSync(path.join(dir, `${c}.jsonl`))) return true;
  console.log(`no record for ${c}`);
  return false;
});

const M = (x) => (x / 1e6).toFixed(2) + 'M';
const K = (x) => Math.round(x / 1000) + 'k';
const pct = (a, b) => (b ? Math.round((100 * a) / b) + '%' : '-');
const isOpus = (a) => /opus/.test(a.model ?? '');

const summaries = [];
for (const change of changes) {
  const lines = load(change);
  const agents = lines.filter((l) => l.type === 'agent');
  const size = lines.filter((l) => l.type === 'size').at(-1) ?? {};
  const s = { change, lines: size.insertions ?? 0, units: size.scenarios ?? size.acs ?? 0, unit: size.scenarios != null ? 'scenarios' : 'acs' };
  s.opus = s.sonnet = s.haiku = s.other = s.mainCalls = s.mainOutput = 0;
  s.notes = agents.filter((a) => a.note).map((a) => `${a.agent} (${a.phase}, "${a.description}") ${a.note}`);
  s.phases = {};
  s.types = {};
  for (const a of agents) {
    const w = a.weighted ?? 0;
    if (isOpus(a)) {
      s.opus += w;
      s.phases[a.phase] = (s.phases[a.phase] ?? 0) + w;
    } else if (/sonnet/.test(a.model ?? '')) s.sonnet += w;
    else if (/haiku/.test(a.model ?? '')) s.haiku += w;
    else s.other += w;
    if (a.agent === 'main') {
      s.mainCalls += a.calls;
      s.mainOutput += a.output ?? 0;
    }
    const type = a.spawnedBy ? `${a.spawnedBy}>${a.agent}` : a.agent;
    const t = (s.types[type] ??= { runs: 0, calls: 0, context: 0, last: 0, weighted: 0, rebuild: 0, opus: 0, inspections: 0, w1h: 0, w5m: 0, models: new Set(), efforts: new Set() });
    t.runs++;
    t.calls += a.calls;
    t.context += (a.avgContext ?? 0) * a.calls;
    t.last = Math.max(t.last, a.lastContext ?? 0);
    t.weighted += w;
    t.rebuild += (a.write1h > a.write5m ? 2 : 1.25) * (a.rebuildTokens ?? 0);
    if (isOpus(a)) t.opus += w;
    t.inspections += a.inspections ?? 0;
    t.w1h += a.write1h ?? 0;
    t.w5m += a.write5m ?? 0;
    t.models.add(a.model);
    t.efforts.add(a.effort);
  }
  for (const [type, t] of Object.entries(s.types)) {
    if (!type.includes('>')) continue;
    const parent = (s.types[type.split('>')[0]] ??= { runs: 0, calls: 0, context: 0, last: 0, weighted: 0, rebuild: 0, opus: 0, inspections: 0, w1h: 0, w5m: 0, models: new Set(), efforts: new Set() });
    parent.nestedWeighted = (parent.nestedWeighted ?? 0) + t.weighted;
    parent.nestedOpus = (parent.nestedOpus ?? 0) + t.opus;
  }
  s.opusPerLine = s.lines ? s.opus / s.lines : null;
  s.opusPerLineWithoutSpec = s.lines ? (s.opus - (s.phases.spec ?? 0)) / s.lines : null;
  s.opusPerUnit = s.units ? s.opus / s.units : null;
  s.mainOutputPerCall = s.mainCalls ? s.mainOutput / s.mainCalls : null;
  s.mainShare = s.opus ? (s.types.main?.opus ?? 0) / s.opus : null;
  summaries.push(s);
}

console.log(`Weights as of ${CHECKED} (usage-weights.mjs), in each model's own input tokens: check them against the pricing page.`);
for (const s of summaries) {
  console.log(`\n## ${s.change}: ${s.lines} lines, ${s.units} ${s.unit}`);
  console.log(`Opus ${M(s.opus)}, Sonnet ${M(s.sonnet)}${s.haiku ? `, Haiku ${M(s.haiku)}` : ''}${s.other ? `, other models ${M(s.other)}` : ''}; Opus per line ${s.opusPerLine == null ? '-' : (s.opusPerLine / 1000).toFixed(2) + 'k'}, without spec ${s.opusPerLineWithoutSpec == null ? '-' : (s.opusPerLineWithoutSpec / 1000).toFixed(2) + 'k'}`);
  console.log(`Opus per ${s.unit === 'acs' ? 'criterion' : 'scenario'} ${s.opusPerUnit == null ? '-' : K(s.opusPerUnit)}; coordinator ${s.mainCalls} calls, output per call ${s.mainOutputPerCall == null ? '-' : Math.round(s.mainOutputPerCall)}`);
  console.log(`Opus by phase: ${Object.entries(s.phases).map(([p, w]) => `${p} ${M(w)}`).join(', ')}`);
  console.log('| Agent | Model | Effort | Runs | Calls | Avg context | Largest last | Weighted | With nested | Rebuild share | Opus share | Opus share with nested | Inspections | 1h writes |');
  console.log('|---|---|---|---|---|---|---|---|---|---|---|---|---|---|');
  for (const [type, t] of Object.entries(s.types).sort((a, b) => b[1].weighted - a[1].weighted)) {
    console.log(
      `| ${type} | ${[...t.models].join('/')} | ${[...t.efforts].join('/')} | ${t.runs} | ${t.calls} | ${t.calls ? K(t.context / t.calls) : '-'} | ${K(t.last)} | ${M(t.weighted)} | ${t.nestedWeighted ? M(t.weighted + t.nestedWeighted) : '-'} | ${pct(t.rebuild, t.weighted)} | ${pct(t.opus, s.opus)} | ${t.nestedWeighted ? pct(t.opus + t.nestedOpus, s.opus) : '-'} | ${t.inspections} | ${pct(t.w1h, t.w1h + t.w5m)} |`,
    );
  }
  for (const note of s.notes) console.log(`Note: ${note}`);
}

if (summaries.length > 1) {
  console.log(`\n## Ranges over ${summaries.map((s) => s.change).join(', ')}`);
  const range = (label, f, fmt) => {
    const v = summaries.filter((s) => f(s) != null).map((s) => [f(s), s.change]).sort((a, b) => a[0] - b[0]);
    if (v.length) console.log(`${label}: ${fmt(v[0][0])} (${v[0][1]}) to ${fmt(v.at(-1)[0])} (${v.at(-1)[1]})`);
  };
  range('Opus', (s) => s.opus, M);
  range('Sonnet', (s) => s.sonnet, M);
  range('Haiku', (s) => s.haiku || null, M);
  range('Opus per line', (s) => s.opusPerLine, (x) => (x / 1000).toFixed(2) + 'k');
  range('Opus per line without spec', (s) => s.opusPerLineWithoutSpec, (x) => (x / 1000).toFixed(2) + 'k');
  range('Opus per scenario or criterion', (s) => s.opusPerUnit, K);
  range('Coordinator calls', (s) => s.mainCalls || null, String);
  range('Coordinator output per call', (s) => s.mainOutputPerCall, (x) => String(Math.round(x)));
  range('Coordinator share of Opus', (s) => s.mainShare, (x) => Math.round(100 * x) + '%');
  for (const phase of ['spec', 'plan', 'implementation', 'review']) range(`Opus in ${phase}`, (s) => s.phases[phase] ?? null, M);
}
