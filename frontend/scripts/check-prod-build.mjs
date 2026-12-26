// Fails when the production build is missing or contains a development tool: the failure switch or a screen prototype.
import { readdirSync, readFileSync, statSync } from 'node:fs';
import { join } from 'node:path';

const dir = 'dist/mentorhub-web';
const needles = ['failure-switch', 'dev/prototypes'];

function* files(d) {
  for (const name of readdirSync(d)) {
    const p = join(d, name);
    if (statSync(p).isDirectory()) yield* files(p);
    else yield p;
  }
}

let found = [];
try {
  for (const f of files(dir)) {
    const content = readFileSync(f);
    for (const needle of needles) if (content.includes(needle)) found.push(`${f} (${needle})`);
  }
} catch (e) {
  console.error(`Cannot read ${dir}: ${e.message}`);
  process.exit(1);
}
if (found.length) {
  console.error(`The production build contains a development tool string:\n${found.join('\n')}`);
  process.exit(1);
}
