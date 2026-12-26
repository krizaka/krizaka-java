import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { linesOf, TEST } from "../scripts/gen-example.mjs";

/* The example of the home is a test's own lines (krizaka-internal#8133): read at build from the test's file, linked at the commit being
   built, never copied by hand. */
const read = (path) => readFileSync(new URL(`../${path}`, import.meta.url), "utf8");
const example = JSON.parse(read("lib/generated/example.json"));

test("the example is the test's own lines", () => {
  const file = read(`../${TEST.path}`).split("\n");
  const shown = example.code.split("\n");
  const own = file.slice(example.first - 1, example.last);
  assert.deepEqual(own.map((line) => line.trim()), shown.map((line) => line.trim()));
  assert.equal(file[example.first - 2].trim(), `void ${TEST.method}() {`, "from the first line of the method");
  assert.equal(file[example.last].trim(), "}", "to its last one");
  assert.match(example.code, /^Cursor cursor = Cursor\.first\(2\);/);
  assert.match(example.code, /assertThat\(page\.hasNext\(\)\)\.isTrue\(\);/);
  // The link leads to those lines at the commit being built.
  assert.match(example.commit, /^[0-9a-f]{40}$/);
  assert.match(read("app/components/Home.tsx"), /\/blob\/\$\{example\.commit\}\/\$\{example\.path\}#L\$\{example\.first\}-L\$\{example\.last\}/);
  assert.doesNotMatch(read("app/components/Home.tsx") + read("messages/en.json"), /Cursor\.first/, "no copy of the lines");
});

test("a test that moves, ends nowhere or is empty stops the build", () => {
  const source = "class T {\n  @Test\n  void kept() {\n    int a = 1;\n\n    use(a);\n  }\n  void empty() {\n  }\n  void open() {\n";
  assert.deepEqual(linesOf(source, "kept"), { code: "int a = 1;\n\nuse(a);", first: 4, last: 6 });
  assert.throws(() => linesOf(source, "renamed"), /moved or was renamed/);
  assert.throws(() => linesOf(source, "empty"), /is empty/);
  assert.throws(() => linesOf(source, "open"), /does not end/);
});
