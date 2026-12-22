import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";

/* /changelog at 390 px had a text column of ~20 px: the docs layout lays its main out with `justify-items: start`, so the
   changelog (a grid of minmax(0, 1fr) columns) shrank to its content. It must be stretched to the full column. */
const css = readFileSync(new URL("../app/globals.css", import.meta.url), "utf8");

test("the changelog is stretched to the docs column, never shrink-to-fit", () => {
  const rule = css.match(/\.kz-docs \[data-layout-main\] > \.kz-tpl-longform \{([^}]*)\}/)?.[1];
  assert.ok(rule, "a rule for the changelog inside the docs main");
  assert.match(rule, /justify-self:\s*stretch/);
  assert.match(rule, /width:\s*100%/);
  assert.match(rule, /min-width:\s*0/);
});
