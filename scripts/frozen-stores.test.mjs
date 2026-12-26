// The frozen stores after a build are the committed ones (krizaka-internal#5099), read in a real git repository.
import { after, test } from "node:test";
import assert from "node:assert/strict";
import { execFileSync, spawnSync } from "node:child_process";
import { mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { fileURLToPath } from "node:url";
import { changedStores, whatToDo } from "./frozen-stores.mjs";

const script = fileURLToPath(new URL("./frozen-stores.mjs", import.meta.url));
const root = mkdtempSync(join(tmpdir(), "frozen-stores-"));
after(() => rmSync(root, { recursive: true, force: true }));

const store = "kit/web/archunit_store/rule-one";
mkdirSync(join(root, "kit/web/archunit_store"), { recursive: true });
writeFileSync(join(root, store), "violation one\nviolation two\n");
writeFileSync(join(root, "README.md"), "before\n");
execFileSync("/usr/bin/git", ["init", "-q"], { cwd: root });
execFileSync("/usr/bin/git", ["add", "."], { cwd: root });

const run = () => spawnSync(process.execPath, [script], { cwd: root, encoding: "utf8" });

test("a build that leaves the stores as committed passes, whatever else it writes", () => {
  writeFileSync(join(root, "README.md"), "after\n");
  assert.deepEqual(changedStores(root), []);
  assert.equal(whatToDo([]), "");
  assert.equal(run().status, 0);
});

test("a violation repaired in the build but still in the committed store fails, and the message names the file and the fix", () => {
  writeFileSync(join(root, store), "violation one\n");
  assert.deepEqual(changedStores(root), [store]);
  const { status, stderr } = run();
  assert.equal(status, 1);
  assert.equal(stderr.trim(), whatToDo([store]));
  assert.ok(stderr.includes(store));
  assert.ok(stderr.includes("frozenLines"));
});

test("CI compares the stores after the Maven build", () => {
  const ci = readFileSync(new URL("../.github/workflows/ci.yml", import.meta.url), "utf8");
  assert.match(ci, /\n {6}extra-coverage-command: node --test [^\n]* && node scripts\/frozen-stores\.mjs\n/);
});
