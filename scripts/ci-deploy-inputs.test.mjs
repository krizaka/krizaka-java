// Where a release goes (krizaka-internal#3345, #8323): release-please.yml publishes it to our own Maven repository, from main;
// ci.yml verifies and publishes nothing; nothing goes to Maven Central.
import test from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";

const ci = readFileSync(new URL("../.github/workflows/ci.yml", import.meta.url), "utf8");
const release = readFileSync(new URL("../.github/workflows/release-please.yml", import.meta.url), "utf8");

/** The text of one job of release-please.yml, from its id to the next one. */
const job = (id) => release.split(`\n  ${id}:\n`)[1].split(/\n {2}[a-z][a-z-]*:\n/)[0];

test("a release is published to our repository from the run on main, and never to Maven Central", () => {
  assert.match(release, /on:\n {2}push:\n {4}branches: \[main\]\n/);
  const publish = job("publish");
  assert.match(publish, /if: needs\.release-please\.outputs\.release_created == 'true'/);
  assert.match(publish, /uses: krizaka\/\.github\/\.github\/workflows\/maven\.yml@[0-9a-f]{40} # main/);
  assert.match(publish, /\n {6}registry: artifact-repository\n/);
  assert.match(publish, /\n {6}release-tag: \$\{\{ needs\.release-please\.outputs\.tag_name \}\}\n/);
  for (const text of [ci, release]) assert.doesNotMatch(text, /registry:[^\n#]*central|MAVEN_CENTRAL_/);
});

test("the publish job passes the signing pair and the publish key by name, never every secret", () => {
  for (const secret of ["MAVEN_GPG_KEY", "MAVEN_GPG_PASSPHRASE", "MAVEN_PUBLISH_KEY_ID", "MAVEN_PUBLISH_SECRET"]) {
    assert.match(job("publish"), new RegExp(String.raw`\n {6}${secret}: \$\{\{ secrets\.${secret} \}\}`));
  }
  assert.doesNotMatch(release, /secrets: inherit/);
});

test("no POM keeps a way to Maven Central: a published POM is for good", () => {
  for (const module of ["parent", "service-kit", "users", "billing"]) {
    const pom = readFileSync(new URL(`../krizaka-${module}/pom.xml`, import.meta.url), "utf8");
    assert.doesNotMatch(pom, /central-publishing|registry-central|<central\./, module);
  }
});

test("the canary job runs the compatibility check on a real build", () => {
  assert.match(ci, /\n {2}canary:[\s\S]*?run: bash canary\/compatibility\/comparison\.test\.sh\n/);
});

test("ci.yml publishes nothing: no tag trigger, registry none, no signing or publish secret", () => {
  assert.match(ci, /\n {6}registry: none\b/);
  assert.doesNotMatch(ci, /\n {4}tags:|MAVEN_(GPG|PUBLISH)_/);
  assert.doesNotMatch(release, /gh workflow run/, "the release run publishes itself: no second run on the tag");
});

test("nothing is left of the GitHub Packages republish (no deploy plan, no packages permission, no publish token)", () => {
  assert.doesNotMatch(ci, /deploy-plan|deploy-modules|deploy-repository|packages: (read|write)|MAVEN_PUBLISH_TOKEN/);
  assert.doesNotMatch(release, /packages: read|MAVEN_PUBLISH_TOKEN/);
});

test("once published, the release run checks that every module of the tag is in the repository", () => {
  const published = job("published");
  assert.match(published, /needs: \[release-please, publish\]/);
  assert.match(published, /ref: \$\{\{ needs\.release-please\.outputs\.tag_name \}\}/);
  assert.match(published, /node scripts\/check-published\.mjs "\$TAG"/);
});

test("the plugin the signing job runs to read the version is pinned: nothing newer runs beside the key", () => {
  const parent = readFileSync(new URL("../krizaka-parent/pom.xml", import.meta.url), "utf8");
  const managed = parent.slice(parent.indexOf("<pluginManagement>"), parent.indexOf("</pluginManagement>"));
  assert.match(managed, /<artifactId>maven-help-plugin<\/artifactId>\s*<version>\d+\.\d+\.\d+<\/version>/);
});

test("the docs quote the names the upload prints when the publish key is missing (krizaka-internal#8447)", () => {
  const readme = readFileSync(new URL("../README.md", import.meta.url), "utf8");
  const printed = "« not set: ARTIFACT_REPOSITORY_ACCESS_KEY_ID, ARTIFACT_REPOSITORY_SECRET_ACCESS_KEY »";
  for (const text of [readme, release]) {
    const flat = text.replaceAll(/\n#?\s*/g, " ");
    assert.ok(flat.includes(printed));
    assert.doesNotMatch(flat, /not set: MAVEN_/);
  }
});

test("a deliberate break frees the classes a module names, none by default, and the canary proves it on a real build (krizaka-internal#8447)", () => {
  const parent = readFileSync(new URL("../krizaka-parent/pom.xml", import.meta.url), "utf8");
  assert.match(parent, /<japicmp\.deliberateBreaks\/>/);
  assert.match(parent, /<excludes>\s*<exclude>\$\{japicmp\.deliberateBreaks\}<\/exclude>\s*<\/excludes>/);
  const canary = readFileSync(new URL("../canary/compatibility/comparison.test.sh", import.meta.url), "utf8");
  assert.match(canary, /\naccepted "a class named as a deliberate break may change" /);
  assert.match(canary, /\nrefused "a deliberate break frees the class it names, and no other" "METHOD_REMOVED" /);
});
