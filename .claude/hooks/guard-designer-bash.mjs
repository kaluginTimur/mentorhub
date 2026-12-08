// PreToolUse hook of `ui-designer` on Bash: it has the shell only to look at its own mockup in the mockup session of the
// browser skill, so it runs nothing else. guard-bash.mjs still applies on top. Accepted, joined only by `&&`:
//   mkdir -p <repo>/.screens/<change>/mockups/shots
//   node <repo>/scripts/mockup-contrast.mjs <repo>/.screens/<change>/mockups/<screen>.html
//   cd <repo>/frontend, then
//   the open command of the browser skill, exactly (isMockupOpen), or
//   ~/.nvm/nvm-exec npx playwright-cli -s=mockup <a command of MOCKUP_COMMAND> ..., with the options of
//   mockupOptionsOk and any --filename inside ../.screens/<change>/mockups/shots/
// An unknown form is refused, never parsed.
import { MOCKUP_COMMAND, deny, isMockupOpen, mockupOptionsOk, readInput, repoRoot, toPosix } from './lib.mjs';

const input = readInput();
const command = input.tool_input?.command ?? '';
const root = toPosix(repoRoot(input.cwd ?? process.cwd()) ?? process.env.CLAUDE_PROJECT_DIR ?? '/nonexistent');
const repo = root.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');

const ONLY =
  'ui-designer runs only the commands of "Look at it" in its definition: `mkdir -p <repo>/.screens/<change>/mockups/shots`, ' +
  '`node <repo>/scripts/mockup-contrast.mjs <repo>/.screens/<change>/mockups/<screen>.html`, ' +
  'and `cd <repo>/frontend && ` followed by the open command of the browser skill or a command of the mockup session, ' +
  'with its options as written there and screenshots and snapshots into `../.screens/<change>/mockups/shots/`. ' +
  'Find and read files with the Glob, Grep and Read tools, never the shell: the existing screens in ' +
  '`frontend/src/app/` included. A refusal means the command is not allowed: do not rephrase it in the shell; ' +
  'say in your report what you could not check.';

if (input.tool_input?.run_in_background === true || /[;|<>$`\\\n&]/.test(command.replace(/&&/g, ''))) {
  deny(`Blocked: \`${command}\`. ${ONLY}`);
}

const CD = new RegExp(`^cd ${repo}/frontend$`);
const MKDIR = new RegExp(`^mkdir -p ${repo}/\\.screens/[\\w-]+/mockups/shots$`);
const CONTRAST = new RegExp(`^node ${repo}/scripts/mockup-contrast\\.mjs ${repo}/\\.screens/[\\w-]+/mockups/[\\w-]+\\.html$`);
const LOOK = /^~\/\.nvm\/nvm-exec npx playwright-cli -s=mockup \S+/;
const SHOTS = /^\.\.\/\.screens\/[\w-]+\/mockups\/shots\/[\w.-]+\.(png|md)$/;

// A playwright-cli command runs from frontend/, where `../.screens/` is the repository's: it follows `cd` in the
// same command.
let inFrontend = false;
for (const raw of command.split('&&')) {
  const s = raw.replace(/\s+/g, ' ').trim();
  if (CD.test(s)) {
    inFrontend = true;
    continue;
  }
  if (MKDIR.test(s) || CONTRAST.test(s)) continue;
  const open = isMockupOpen(s, root);
  const look =
    LOOK.test(s) &&
    MOCKUP_COMMAND.test(` ${s.slice(s.indexOf('-s=mockup'))}`) &&
    !/\bfile:|--config\b/i.test(s) &&
    mockupOptionsOk(s, SHOTS);
  if (!inFrontend || !(open || look)) deny(`Blocked: \`${s}\`. ${ONLY}`);
}
