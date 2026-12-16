import { execFileSync } from 'node:child_process';
import { existsSync, readFileSync, statSync } from 'node:fs';
import path from 'node:path';

export const MIGRATION_DIR = 'backend/src/main/resources/db/migration/';

export function readInput() {
  return JSON.parse(readFileSync(0, 'utf8'));
}

function run(cmd, args, options = {}) {
  try {
    return execFileSync(cmd, args, { encoding: 'utf8', stdio: ['ignore', 'pipe', 'ignore'], timeout: 5000, ...options });
  } catch {
    return null;
  }
}

export function repoRoot(fromPath) {
  let dir = path.resolve(fromPath);
  while (!existsSync(dir) || !statSync(dir).isDirectory()) dir = path.dirname(dir);
  const root = run('git', ['-C', dir, 'rev-parse', '--show-toplevel']);
  return root ? root.trim() : null;
}

export function toPosix(p) {
  return p.replaceAll('\\', '/');
}

// A migration that is not in main yet belongs to its change and may be edited: the dev database is rebuilt from the
// migrations on every dev start, and tests use an empty database. One in main may have been applied elsewhere.
export function isMigrationInMain(root, rel) {
  if (!rel.startsWith(MIGRATION_DIR) || !rel.endsWith('.sql')) return false;
  return ['main', 'origin/main'].some((ref) => run('git', ['-C', root, 'cat-file', '-e', `${ref}:${rel}`]) !== null);
}

export const MIGRATION_IN_MAIN_REASON =
  'This Flyway migration is in main. Never modify, move or delete it without the project owner\'s word: ' +
  'a database outside the repository may have applied it, and Flyway validates checksums. ' +
  'Add a new migration V<next>__<description>.sql instead, or edit the migration of this change if it has one.';

// A detached HEAD (a rebase or a bisect in progress) is no branch, so it is not the default one.
export function onDefaultBranch(root) {
  const branch = run('git', ['-C', root, 'symbolic-ref', '--short', '-q', 'HEAD']);
  return branch !== null && branch.trim() === 'main';
}

// Whether the checkout at root belongs to the project of this session: its own folder or one of its worktrees.
// Another repository on the machine has its own rules about its default branch.
export function isThisProject(root) {
  const project = process.env.CLAUDE_PROJECT_DIR;
  if (!project) return true;
  const commonDir = (dir) => run('git', ['-C', dir, 'rev-parse', '--path-format=absolute', '--git-common-dir'])?.trim();
  const mine = commonDir(project);
  return !mine || commonDir(root) === mine;
}

export function isCommitted(root, rel) {
  return run('git', ['-C', root, 'cat-file', '-e', `HEAD:${rel}`]) !== null;
}

export const DEFAULT_BRANCH_REASON =
  'Nothing is changed on the default branch: every change starts with Choosing a path in docs/process.md ' +
  '(the /change skill), where the owner confirms the goal, the approach and the path, and the change gets its branch. ' +
  'Run that step first; do not just create a branch to get past this.';

export function deny(reason) {
  process.stdout.write(
    JSON.stringify({
      hookSpecificOutput: { hookEventName: 'PreToolUse', permissionDecision: 'deny', permissionDecisionReason: reason },
    }),
  );
  process.exit(0);
}

// The mockup session of the browser skill (.claude/skills/browser/SKILL.md): the one command that opens a mockup with
// local file access, and the commands that only look at the page afterwards. guard-bash.mjs holds every agent to them,
// guard-designer-bash.mjs holds ui-designer to nothing else.
export const MOCKUP_COMMAND =
  /\s-s=mockup (close|click|hover|press|mousewheel|resize|snapshot|find|screenshot|reload|set-color-scheme|console)(\s|$)/;

export function isMockupOpen(segment, root) {
  const repo = toPosix(root ?? '/nonexistent').replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
  return new RegExp(
    '^PLAYWRIGHT_MCP_ALLOW_UNRESTRICTED_FILE_ACCESS=true ~/\\.nvm/nvm-exec npx playwright-cli -s=mockup open file://' +
      repo +
      '/\\.screens/[\\w-]+/mockups/[\\w-]+\\.html --browser=chromium$',
  ).test(segment);
}

// The options a command of the mockup session may take, and where it may write: that session can read every local
// file, so its screenshots and snapshots stay in .screens/, and an option the list does not know is refused.
// `outputs` is the pattern a --filename must match, relative to frontend/.
const MOCKUP_OPTION = /^(-s=mockup|--filename=\S+|--full-page|--hires|--type=(png|jpeg|webp)|--depth=\d+|--boxes|--all|--clear)$/;
export const MOCKUP_OUTPUT = /^\.\.\/\.screens\/(?!.*\.\.)[\w./-]+$/;

export function mockupOptionsOk(segment, outputs = MOCKUP_OUTPUT) {
  const options = segment
    .replace(/"[^"]*"|'[^']*'/g, ' ')
    .split(/\s+/)
    .filter((t) => t.length > 1 && t.startsWith('-') && !/^-\d+(\.\d+)?$/.test(t));
  return options.every((o) => MOCKUP_OPTION.test(o) && (!o.startsWith('--filename=') || outputs.test(o.slice(11))));
}

// A tool call that looks into a dependency's artifacts: the work api-lookup exists for. Shared by the
// dependency-reads hook and the `inspections` count of agent-usage.mjs. Running a tool from node_modules/.bin is not one,
// nor is loading a library into a page to run it (cohort-end: manual-tester injected axe-core with addScriptTag, five
// calls counted as inspections), nor is leaving node_modules out of a search with find (mentor-student-eligible).
const DEPENDENCY_INSPECTION = /\bjavap\b|\bunzip -l\b|\bjar tf\b|dependency:build-classpath|\.m2\/repository|node_modules\/(?!\.bin\/)/;
const SEARCH_EXCLUSION = /(?:-not|\\?!)\s+-i?(?:path|name|wholename)\s+(['"]?)[^\s'";|&<>()]*node_modules[^\s'";|&<>()]*\1/g;
const SCRIPT_INJECTION = /addScriptTag\(\s*\{\s*path:\s*(['"`])[^'"`]*\1/g;

export function inspectsDependency(input) {
  return [input?.command, input?.file_path, input?.path, input?.pattern].some(
    (v) => typeof v === 'string' && DEPENDENCY_INSPECTION.test(v.replace(SCRIPT_INJECTION, '').replace(SEARCH_EXCLUSION, '')),
  );
}
