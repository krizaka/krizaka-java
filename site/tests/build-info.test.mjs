import assert from "node:assert/strict";
import { readFileSync, readdirSync } from "node:fs";
import { test } from "node:test";
import { buildInfo } from "../scripts/build-info.mjs";

const read = (f) => readFileSync(new URL(`../${f}`, import.meta.url), "utf8");
const sha = "0123456789abcdef0123456789abcdef01234567";

test("the build id is the commit, or « local » when none is bound", () => {
  assert.deepEqual(buildInfo(sha.toUpperCase()), { commit: sha });
  assert.deepEqual(buildInfo(undefined), { commit: "local" });
  assert.deepEqual(buildInfo("not-a-sha"), { commit: "local" });
});

test("the shared Pages workflow publishes the site under its custom domain and /build.json is served statically", () => {
  const site = readFileSync(new URL("../../.github/workflows/site.yml", import.meta.url), "utf8");
  assert.match(site, /uses: krizaka\/\.github\/\.github\/workflows\/pages-site\.yml@[0-9a-f]{40}/);
  assert.match(site, /cname: java\.krizaka\.com/);
  assert.equal(read("public/CNAME").trim(), "java.krizaka.com");
  assert.match(read("app/build.json/route.ts"), /dynamic = "force-static"/);
});

test("the post-deploy workflow waits for the pushed commit on the Pages copy, and the IndexNow key file is served", () => {
  const workflow = readFileSync(new URL("../../.github/workflows/post-deploy.yml", import.meta.url), "utf8");
  assert.match(workflow, /gh api "repos\/\$REPO\/pages\/builds\/latest"/);
  assert.match(workflow, /pages: read/);
  assert.doesNotMatch(workflow, /http:\/\//);
  assert.match(workflow, /EXPECT: \$\{\{ github\.sha \}\}/);
  const keys = readdirSync(new URL("../public/", import.meta.url)).filter((f) => /^[0-9a-f]{32}\.txt$/.test(f));
  assert.equal(keys.length, 1, "one IndexNow key file");
  assert.equal(read(`public/${keys[0]}`).trim(), keys[0].replace(".txt", ""));
});
