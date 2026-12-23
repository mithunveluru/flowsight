import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";

// Browser checks cannot measure text over a gradient, so the glass is measured here: every text colour
// on the worst blend of a translucent fill over each pool of page light.
const css = readFileSync(new URL("../../../app/tokens.css", import.meta.url), "utf8");
const at = css.indexOf("\n.dark {");
const read = (block) => Object.fromEntries([...block.matchAll(/--([\w-]+):\s*([^;]+);/g)].map((m) => [m[1], m[2].trim()]));
const light = read(css.slice(0, at));
const themes = { light, dark: { ...light, ...read(css.slice(at)) } };

function rgb(theme, name) {
  let v = theme[name];
  while (v.startsWith("var(")) v = theme[v.slice(6, -1)];
  const [h, s, l] = v.split(/\s+/).map(parseFloat);
  const a = (s / 100) * Math.min(l / 100, 1 - l / 100);
  return [0, 8, 4].map((n) => {
    const k = (n + h / 30) % 12;
    return 255 * (l / 100 - a * Math.max(-1, Math.min(k - 3, 9 - k, 1)));
  });
}
const fills = (value) => [...value.matchAll(/rgb\((\d+) (\d+) (\d+)(?: \/ ([\d.]+))?\)/g)].map((m) => ({ c: [+m[1], +m[2], +m[3]], a: m[4] ? +m[4] : 1 }));
const over = (f, under) => under.map((u, i) => f.c[i] * f.a + u * (1 - f.a));
const lum = (c) => c.map((v) => v / 255).map((v) => (v <= 0.04045 ? v / 12.92 : ((v + 0.055) / 1.055) ** 2.4)).reduce((t, v, i) => t + v * [0.2126, 0.7152, 0.0722][i], 0);
const contrast = (a, b) => {
  const [hi, lo] = [lum(a), lum(b)].sort((x, y) => y - x);
  return (hi + 0.05) / (lo + 0.05);
};

for (const [name, theme] of Object.entries(themes)) {
  test(`text on glass keeps 4.5:1 in the ${name} theme`, () => {
    const bases = ["page", "aura-1", "aura-2", "aura-3", "aura-4"].map((n) => rgb(theme, n));
    const surfaces = [
      ...bases,
      ...["glass-fill", "glass-tint", "glass-bar", "glass-pop"].flatMap((g) => fills(theme[g]).flatMap((f) => bases.map((b) => over(f, b)))),
      ...["canvas", "chrome", "band-blue"].map((n) => rgb(theme, n)),
    ];
    const wells = fills(theme["glass-fill"]).flatMap((f) => bases.map((b) => over(fills(theme["glass-well"])[0], over(f, b))));
    for (const text of ["ink", "ink-lead", "ink-body", "ink-list", "ink-meta", "ink-nav", "primary"]) {
      const worst = Math.min(...[...surfaces, ...wells].map((s) => contrast(rgb(theme, text), s)));
      assert.ok(worst >= 4.5, `${text} is ${worst.toFixed(2)}:1`);
    }
    assert.ok(contrast(rgb(theme, "primary-foreground"), rgb(theme, "primary")) >= 4.5);
  });
}
