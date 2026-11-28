// PostToolUse hook declared in the frontmatter of backend-dev and frontend-dev. A call that reads a dependency's
// artifacts (node_modules, ~/.m2, javap, jar tf, unzip -l) reminds the agent, once, to ask api-lookup instead: what it
// reads stays in its context for the rest of its work, and api-lookup answers for the exact versions with source lines
// (cohort-mentors: frontend-dev read the Spartan overlay source itself in a fix round, 8 such calls and no api-lookup).
// A reminder, not a block: without a tool to start a subagent (a cloud session) the agent puts the question in its report.
import { existsSync, readFileSync } from 'node:fs';
import path from 'node:path';
import { inspectsDependency, readInput } from './lib.mjs';

const MARK = '[dependency-reads hook]';
const AGENTS = new Set(['backend-dev', 'frontend-dev']);

try {
  remind(readInput());
} catch {
  // A reminder is not worth a failed tool call.
}
process.exit(0);

function remind(input) {
  if (!input.agent_id || !inspectsDependency(input.tool_input)) return;

  const base = path.join(path.dirname(input.transcript_path), input.session_id, 'subagents', `agent-${input.agent_id}`);
  // Only the agents that declare the hook: an api-lookup they start reads dependencies by design.
  const meta = `${base}.meta.json`;
  if (!existsSync(meta) || !AGENTS.has(JSON.parse(readFileSync(meta, 'utf8')).agentType)) return;

  // Each message is kept in the agent's transcript, so it is told only once. The definition quotes the mark too (its
  // snapshot is in the transcript), so only a line that carries a hook's message counts.
  const file = `${base}.jsonl`;
  if (existsSync(file) && readFileSync(file, 'utf8').split('\n').some((l) => l.includes('"hook_additional_context"') && l.includes(MARK))) return;

  const message = `${MARK} That call read a dependency's installed artifacts. Ask the \`api-lookup\` subagent instead, all your symbols and behaviors in one question: it answers for the exact versions with source lines, and what you read yourself stays in your context for the rest of your work. Without a tool to start a subagent, put the question under "API lookups" in your report, as your definition says. Go on with your task.`;
  process.stdout.write(JSON.stringify({ hookSpecificOutput: { hookEventName: 'PostToolUse', additionalContext: message } }));
}
