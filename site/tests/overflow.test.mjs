import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { PAGES, THEMES, WIDTHS } from "../scripts/check-overflow.mjs";

/* The overflow check runs in CI against the built site (.github/workflows/site.yml). This guards the check itself: it must
   keep covering the narrowest phone to a wide desktop, the home in both languages and both themes, and CI must keep running it. */
test("the check covers 320 to 1440 px and both languages", () => {
  assert.deepEqual([Math.min(...WIDTHS), Math.max(...WIDTHS)], [320, 1440]);
  for (const width of [360, 390, 768, 1024]) assert.ok(WIDTHS.includes(width), `${width}px`);
  assert.deepEqual([...THEMES].sort(), ["dark", "light"]);
  assert.ok(PAGES.includes("/en/") && PAGES.includes("/fr/"));
  assert.ok(PAGES.includes("/en/start/") && PAGES.includes("/fr/start/"));
});

test("CI builds the site, then runs the overflow check on it", () => {
  const ci = readFileSync(new URL("../../.github/workflows/site.yml", import.meta.url), "utf8");
  assert.ok(ci.indexOf("npm run build") < ci.indexOf("scripts/check-overflow.mjs"));
  assert.match(ci, /out\/en\/start\/index\.html/);
});

test("CI installs a browser, then runs the tests of the built site after the build", () => {
  const ci = readFileSync(new URL("../../.github/workflows/site.yml", import.meta.url), "utf8");
  const [unit, build, browser, built] = ["run: npm test\n", "run: npm run build", "playwright install", "npm run test:built"].map((step) => ci.indexOf(step));
  assert.ok(unit > 0 && unit < build && build < built && browser > 0 && browser < built);
  assert.doesNotMatch(ci, /check-hero/);
});
