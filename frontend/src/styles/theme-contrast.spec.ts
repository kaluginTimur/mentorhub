import { readFileSync } from 'node:fs';

/*
 * Contrast of theme tokens in the pairs the components put together, in both themes, computed from
 * tailwind.css. A new role of a token (a new text-on-background, boundary or focus ring in the
 * code) is one entry in PAIRS: its role, the foreground, the background layers and the threshold.
 */

const css = readFileSync(`${process.cwd()}/src/styles/tailwind.css`, 'utf8');

type Theme = 'light' | 'dark';

/** A token, with an optional alpha: `destructive`, `destructive/10`. */
type Paint = string;

interface Pair {
  /** What the pair is in the UI; it names the failure. */
  role: string;
  fg: Paint;
  /** The background layers, bottom first: a translucent token is painted over the one before it. */
  bg: Paint[];
  /** WCAG 1.4.3 text 4.5, 1.4.11 non-text 3. */
  min: 4.5 | 3;
  /** Only where the pair exists; both themes by default. */
  themes?: Theme[];
}

const TEXT = 4.5;
const NON_TEXT = 3;

const PAIRS: Pair[] = [
  // Body text on the page surfaces
  { role: 'body text on the page', fg: 'foreground', bg: ['background'], min: TEXT },
  { role: 'card text on a card', fg: 'card-foreground', bg: ['card'], min: TEXT },
  { role: 'popover text on a popover', fg: 'popover-foreground', bg: ['popover'], min: TEXT },
  { role: 'text on a hovered row or today cell', fg: 'foreground', bg: ['muted'], min: TEXT },
  { role: 'secondary text on the page', fg: 'muted-foreground', bg: ['background'], min: TEXT },
  { role: 'secondary text on a card', fg: 'muted-foreground', bg: ['card'], min: TEXT },
  { role: 'secondary text on a popover', fg: 'muted-foreground', bg: ['popover'], min: TEXT },
  { role: 'secondary text on a muted surface', fg: 'muted-foreground', bg: ['muted'], min: TEXT },
  {
    role: 'secondary text on a hovered muted row of a card',
    fg: 'muted-foreground',
    bg: ['card', 'muted/60'],
    min: TEXT,
  },

  // Buttons and badges
  {
    role: 'primary button label',
    fg: 'primary-foreground',
    bg: ['mh-primary-fill'],
    min: TEXT,
  },
  {
    role: 'primary button label, hovered',
    fg: 'primary-foreground',
    bg: ['mh-primary-hover'],
    min: TEXT,
  },
  {
    role: 'primary button label, pressed',
    fg: 'primary-foreground',
    bg: ['mh-primary-active'],
    min: TEXT,
  },
  { role: 'default badge, selected day', fg: 'primary-foreground', bg: ['primary'], min: TEXT },
  { role: 'secondary button or badge', fg: 'secondary-foreground', bg: ['secondary'], min: TEXT },
  { role: 'accent item (menu, selected row)', fg: 'accent-foreground', bg: ['accent'], min: TEXT },
  {
    role: 'highlight button or badge label',
    fg: 'mh-highlight-foreground',
    bg: ['mh-highlight'],
    min: TEXT,
  },
  {
    role: 'highlight button label, hovered',
    fg: 'mh-highlight-foreground',
    bg: ['card', 'mh-highlight/90'],
    min: TEXT,
  },
  {
    role: 'text on the label of a destructive-filled control',
    fg: 'destructive-foreground',
    bg: ['destructive'],
    min: TEXT,
  },

  // Destructive text
  { role: 'error text on the page', fg: 'destructive', bg: ['background'], min: TEXT },
  { role: 'error text on a card', fg: 'destructive', bg: ['card'], min: TEXT },
  { role: 'error text on a popover', fg: 'destructive', bg: ['popover'], min: TEXT },
  {
    role: 'error text in a tinted alert on a card',
    fg: 'destructive',
    bg: ['card', 'destructive/10'],
    min: TEXT,
    themes: ['light'],
  },
  {
    role: 'error text in a tinted alert on a card',
    fg: 'destructive',
    bg: ['card', 'destructive/15'],
    min: TEXT,
    themes: ['dark'],
  },
  {
    role: 'error text in a tinted alert on the page',
    fg: 'destructive',
    bg: ['background', 'destructive/10'],
    min: TEXT,
    themes: ['light'],
  },
  {
    role: 'error text in a destructive button or badge',
    fg: 'destructive',
    bg: ['background', 'destructive/20'],
    min: TEXT,
    themes: ['dark'],
  },
  {
    role: 'destructive button label, hovered, on a card',
    fg: 'mh-destructive-hover-foreground',
    bg: ['card', 'destructive/10'],
    min: TEXT,
    themes: ['light'],
  },
  {
    role: 'destructive button label, hovered, on a card',
    fg: 'mh-destructive-hover-foreground',
    bg: ['card', 'destructive/20'],
    min: TEXT,
    themes: ['dark'],
  },
  {
    role: 'destructive badge or button label, pressed or hovered, filled',
    fg: 'mh-destructive-hover-foreground',
    bg: ['background', 'destructive/25'],
    min: TEXT,
    themes: ['light'],
  },
  {
    role: 'destructive badge or button label, hovered, filled',
    fg: 'mh-destructive-hover-foreground',
    bg: ['background', 'destructive/35'],
    min: TEXT,
    themes: ['dark'],
  },

  // Links
  { role: 'link on the page', fg: 'mh-link', bg: ['background'], min: TEXT },
  { role: 'link on a card', fg: 'mh-link', bg: ['card'], min: TEXT },
  { role: 'link on a popover', fg: 'mh-link', bg: ['popover'], min: TEXT },
  { role: 'link, hovered, on the page', fg: 'mh-link-hover', bg: ['background'], min: TEXT },
  { role: 'link, hovered, on a card', fg: 'mh-link-hover', bg: ['card'], min: TEXT },
  {
    role: 'link in an open row of the mentors table',
    fg: 'mh-link',
    bg: ['card', 'primary/15'],
    min: TEXT,
    themes: ['light'],
  },

  // Status tones
  {
    role: 'success badge',
    fg: 'mh-success-soft-foreground',
    bg: ['card', 'mh-success-soft'],
    min: TEXT,
  },
  {
    role: 'warning badge',
    fg: 'mh-warning-soft-foreground',
    bg: ['card', 'mh-warning-soft'],
    min: TEXT,
  },
  {
    role: 'warning notice on the page',
    fg: 'mh-warning-soft-foreground',
    bg: ['background', 'mh-warning-soft'],
    min: TEXT,
  },
  {
    role: 'warning icon or text on a card',
    fg: 'mh-warning-soft-foreground',
    bg: ['card'],
    min: TEXT,
  },
  {
    role: 'warning icon or text on a popover',
    fg: 'mh-warning-soft-foreground',
    bg: ['popover'],
    min: TEXT,
  },
  {
    role: 'highlight notice icon',
    fg: 'mh-highlight-soft-foreground',
    bg: ['card', 'mh-highlight-soft'],
    min: TEXT,
  },
  {
    role: 'info badge',
    fg: 'mh-info-soft-foreground',
    bg: ['card', 'mh-info-soft'],
    min: TEXT,
  },

  // Selected rows of the mentors table and the track list
  {
    role: 'selected row text',
    fg: 'accent-foreground',
    bg: ['card', 'primary/15'],
    min: TEXT,
    themes: ['light'],
  },
  {
    role: 'selected row text',
    fg: 'foreground',
    bg: ['card', 'primary/22'],
    min: TEXT,
    themes: ['dark'],
  },

  // Top bar and hero
  { role: 'top bar text', fg: 'mh-topbar-foreground', bg: ['mh-topbar'], min: TEXT },
  { role: 'top bar secondary text', fg: 'mh-topbar-muted', bg: ['mh-topbar'], min: TEXT },
  {
    role: 'top bar text, hovered',
    fg: 'mh-topbar-foreground',
    bg: ['mh-topbar', 'mh-topbar-hover'],
    min: TEXT,
  },
  {
    role: 'top bar text, current page',
    fg: 'mh-topbar-foreground',
    bg: ['mh-topbar', 'mh-topbar-active'],
    min: TEXT,
  },
  { role: 'hero text, gradient start', fg: 'mh-hero-foreground', bg: ['mh-hero-start'], min: TEXT },
  { role: 'hero text, gradient end', fg: 'mh-hero-foreground', bg: ['mh-hero-end'], min: TEXT },

  // Non-text: boundaries and focus
  { role: 'field border on the page', fg: 'input', bg: ['background'], min: NON_TEXT },
  { role: 'field border on a card', fg: 'input', bg: ['card'], min: NON_TEXT },
  { role: 'field border on a popover', fg: 'input', bg: ['popover'], min: NON_TEXT },
  { role: 'focus ring on the page', fg: 'ring', bg: ['background'], min: NON_TEXT },
  { role: 'focus ring on a card', fg: 'ring', bg: ['card'], min: NON_TEXT },
  { role: 'focus ring on a popover', fg: 'ring', bg: ['popover'], min: NON_TEXT },
  { role: 'focus ring on the top bar', fg: 'mh-topbar-ring', bg: ['mh-topbar'], min: NON_TEXT },
  {
    role: 'checked checkbox, progress bar',
    fg: 'primary',
    bg: ['card'],
    min: NON_TEXT,
  },
  {
    role: 'progress bar on its track, on card',
    fg: 'primary',
    bg: ['card', 'mh-progress-track'],
    min: NON_TEXT,
  },
  {
    role: 'progress bar on its track, on background',
    fg: 'primary',
    bg: ['background', 'mh-progress-track'],
    min: NON_TEXT,
  },
  {
    role: 'progress bar on its track, on popover',
    fg: 'primary',
    bg: ['popover', 'mh-progress-track'],
    min: NON_TEXT,
  },
  { role: 'active status dot', fg: 'mh-success', bg: ['card'], min: NON_TEXT },
  { role: 'pending status dot', fg: 'mh-warning', bg: ['card'], min: NON_TEXT },
  { role: 'disabled status dot', fg: 'destructive', bg: ['card'], min: NON_TEXT },
  { role: 'new-item mark on the top bar', fg: 'mh-highlight', bg: ['mh-topbar'], min: NON_TEXT },
];

// ---- the computation ----

type Rgb = [number, number, number];
interface Rgba {
  rgb: Rgb;
  alpha: number;
}

function declarations(selector: ':root' | '.dark'): Map<string, string> {
  const start = css.indexOf(`${selector} {`);
  if (start < 0) {
    throw new Error(`No ${selector} block in tailwind.css`);
  }
  const body = css.slice(css.indexOf('{', start) + 1, css.indexOf('\n}', start));
  const out = new Map<string, string>();
  for (const m of body.matchAll(/--([\w-]+)\s*:\s*([^;]+);/g)) {
    out.set(m[1], m[2].trim());
  }
  return out;
}

const light = declarations(':root');
const themeValues: Record<Theme, Map<string, string>> = {
  light,
  dark: new Map([...light, ...declarations('.dark')]),
};

function parseColor(value: string, token: string): Rgba {
  const hex = /^#([0-9a-f]{3}|[0-9a-f]{6})$/i.exec(value);
  if (hex) {
    const h = hex[1].length === 3 ? [...hex[1]].map((c) => c + c).join('') : hex[1];
    return {
      rgb: [0, 2, 4].map((i) => parseInt(h.slice(i, i + 2), 16)) as Rgb,
      alpha: 1,
    };
  }
  const rgba = /^rgba?\(\s*(\d+)\s*,\s*(\d+)\s*,\s*(\d+)\s*(?:,\s*([\d.]+)\s*)?\)$/.exec(value);
  if (rgba) {
    return { rgb: [+rgba[1], +rgba[2], +rgba[3]], alpha: rgba[4] === undefined ? 1 : +rgba[4] };
  }
  throw new Error(`Token --${token}: unsupported color "${value}"; add its format to parseColor`);
}

function token(theme: Theme, name: string): Rgba {
  const value = themeValues[theme].get(name);
  if (value === undefined) {
    throw new Error(`Token --${name} is not defined in the ${theme} theme`);
  }
  const ref = /^var\(--([\w-]+)\)$/.exec(value);
  if (ref) {
    return token(theme, ref[1]);
  }
  return parseColor(value, name);
}

function paint(theme: Theme, spec: Paint): Rgba {
  const [name, percent] = spec.split('/');
  const color = token(theme, name);
  return percent === undefined ? color : { ...color, alpha: color.alpha * (+percent / 100) };
}

function over(top: Rgba, below: Rgb): Rgb {
  return top.rgb.map((c, i) => c * top.alpha + below[i] * (1 - top.alpha)) as Rgb;
}

function flatten(theme: Theme, layers: Paint[]): Rgb {
  const first = paint(theme, layers[0]);
  if (first.alpha < 1) {
    throw new Error(`The bottom layer ${layers[0]} must be opaque`);
  }
  return layers.slice(1).reduce((below, spec) => over(paint(theme, spec), below), first.rgb);
}

function luminance([r, g, b]: Rgb): number {
  const [lr, lg, lb] = [r, g, b].map((c) => {
    const s = c / 255;
    return s <= 0.03928 ? s / 12.92 : ((s + 0.055) / 1.055) ** 2.4;
  });
  return 0.2126 * lr + 0.7152 * lg + 0.0722 * lb;
}

function contrast(theme: Theme, pair: Pair): number {
  const background = flatten(theme, pair.bg);
  const foreground = over(paint(theme, pair.fg), background);
  const [a, b] = [luminance(foreground), luminance(background)].sort((x, y) => y - x);
  return (a + 0.05) / (b + 0.05);
}

describe('theme token contrast', () => {
  const cases = PAIRS.flatMap((pair) =>
    (pair.themes ?? (['light', 'dark'] as Theme[])).map((theme) => ({ pair, theme })),
  );

  it.each(cases)(
    '$theme: $pair.role ($pair.fg on $pair.bg) is at least $pair.min:1',
    ({ pair, theme }) => {
      const ratio = contrast(theme, pair);
      expect(
        ratio,
        `${theme} ${pair.role}: ${pair.fg} on ${pair.bg.join(' + ')} is ${ratio.toFixed(2)}:1, needs ${pair.min}:1`,
      ).toBeGreaterThanOrEqual(pair.min);
    },
  );
});
