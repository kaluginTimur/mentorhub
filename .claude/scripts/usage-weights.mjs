// What a token weighs, per model, in units of that model's base input price: the one place that agent-usage.mjs and
// usage-summary.mjs take it from. A weighted token of one model is therefore not worth one of another model.
// From https://platform.claude.com/docs/en/about-claude/pricing. When a price or a model changes, correct the table and
// CHECKED: the summary counts the old records again from their tokens, except the parts a record holds only as an amount:
// `surcharge`, and `weighted` of an agent that ran on models of different weights. Until 2026-12-27 every read weighed 0.1.
export const CHECKED = '2026-12-27';

const WRITE_5M = 1.25;
const WRITE_1H = 2;
const MODELS = {
  'fable-5-2': { read: 0.025 },
  'opus-5-6': { read: 0.05 },
  'opus-5-5': { read: 0.05 },
  'sonnet-5-6': { read: 0.05 },
  'sonnet-5-5': { read: 0.05 },
  // A request whose whole prompt, cached or not, is over 100k tokens costs five times as much.
  'haiku-5-5': { read: 0.1, longPrompt: { over: 100_000, times: 5 } },
};

function pricesOf(model) {
  const prices = MODELS[model];
  if (!prices) throw new Error(`no weights for the model "${model}": add it to .claude/scripts/usage-weights.mjs from the pricing page`);
  return prices;
}

const weigh = (read, t) => t.input + read * t.read + WRITE_5M * t.write5m + WRITE_1H * t.write1h;

/** The weight of one request, and the part of it that a long prompt adds. */
export function weighCall(model, tokens) {
  const { read, longPrompt } = pricesOf(model);
  const base = weigh(read, tokens);
  const prompt = tokens.input + tokens.read + tokens.write5m + tokens.write1h;
  const surcharge = longPrompt && prompt > longPrompt.over ? base * (longPrompt.times - 1) : 0;
  return { weighted: base + surcharge, surcharge };
}

/**
 * The weight of a recorded agent, and a note when the record cannot give it exactly. It never throws on a record that
 * agent-usage.mjs can write: one such record would stop the summary of every change.
 */
export function weighRecord(record) {
  if (!record.model && !(record.input + record.read + record.write5m + record.write1h)) return { weighted: 0 };
  const prices = record.model.split(',').map(pricesOf);
  if (new Set(prices.map((p) => p.read)).size > 1) {
    return { weighted: record.weighted, note: `mixes models of different weights (${record.model}): the weight stored when it was recorded` };
  }
  const weighted = Math.round(weigh(prices[0].read, record) + (record.surcharge ?? 0));
  const over = Math.max(...prices.map((p) => p.longPrompt?.over ?? 0));
  if (over && record.surcharge === undefined && Math.max(record.avgContext ?? 0, record.lastContext ?? 0) > over) {
    return { weighted, note: `had prompts over ${over / 1000}k, recorded before their price was counted: undercounted` };
  }
  return { weighted };
}
