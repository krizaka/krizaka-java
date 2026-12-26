import assert from "node:assert/strict";
import { readdirSync, readFileSync } from "node:fs";
import { join } from "node:path";
import test from "node:test";
import { missing, publishable, report, repositoryUrl, versionsFromMetadata, versionsIn } from "./check-published.mjs";

const file = (path) => readFileSync(new URL(`../${path}`, import.meta.url), "utf8");

const poms = {
  "r/pom.xml": `<project><parent><artifactId>krizaka-parent</artifactId></parent><artifactId>root</artifactId><properties><maven.deploy.skip>true</maven.deploy.skip></properties><modules><module>a</module><module>kit</module></modules></project>`,
  "r/a/pom.xml": `<project><parent><artifactId>root</artifactId></parent><artifactId>a</artifactId><properties><maven.deploy.skip>false</maven.deploy.skip></properties></project>`,
  "r/kit/pom.xml": `<project><artifactId>kit</artifactId><properties><maven.deploy.skip>false</maven.deploy.skip></properties><modules><module>web</module><module>svc</module></modules></project>`,
  "r/kit/web/pom.xml": `<project><artifactId>web</artifactId></project>`,
  "r/kit/svc/pom.xml": `<project><artifactId>svc</artifactId><properties><maven.deploy.skip>true</maven.deploy.skip></properties></project>`,
};
const read = (p) => poms[p];
const exists = (p) => p in poms;

test("the reactor is walked and the modules that do not ship are dropped", () => {
  assert.deepEqual(publishable("r", read, exists).map((m) => m.artifactId), ["a", "kit", "web"]);
});
test("a module that never reached the repository, or lacks the version, is reported", async () => {
  const versions = { a: ["0.6.0"], kit: ["0.5.1"], web: null };
  const gaps = await missing([{ artifactId: "a" }, { artifactId: "kit" }, { artifactId: "web" }], "0.6.0", async (id) => versions[id]);
  assert.deepEqual(gaps.map((g) => g.artifactId), ["kit", "web"]);
  assert.equal(gaps[1].why, "never published");
});
test("nothing is reported when every module has the version", async () => {
  assert.deepEqual(await missing([{ artifactId: "a" }], "0.6.0", async () => ["0.6.0", "0.5.1"]), []);
});

test("a release with a module missing from the repository is red and names it", async () => {
  const versions = { a: ["0.20.0"], kit: null };
  const red = await report([{ artifactId: "a" }, { artifactId: "kit" }], "0.20.0", async (id) => versions[id]);
  assert.equal(red.code, 1);
  assert.deepEqual(red.lines, ["v0.20.0 is NOT published: 1 of 2 modules missing", "  - kit (never published)"]);
  assert.equal((await report([{ artifactId: "a" }], "0.20.0", async () => ["0.20.0"])).code, 0);
});

/** The repository as an anonymous reader sees it: `answers` by address, 403 for the rest (a private bucket hides what it lacks). */
const repository = (answers) => async (url) => (url in answers ? new Response(answers[url].body, { status: answers[url].status ?? 200 }) : new Response("", { status: 403 }));

test("the versions are read at the public address; a missing file is « never published », a broken server is an error", async () => {
  const base = "https://example.invalid/maven/";
  const versions = versionsIn(base, repository({
    [`${base}com/krizaka/a/maven-metadata.xml`]: { body: "<metadata><versioning><versions><version>0.20.0</version></versions></versioning></metadata>" },
    [`${base}com/krizaka/down/maven-metadata.xml`]: { body: "", status: 503 },
  }));
  assert.deepEqual(await versions("a"), ["0.20.0"]);
  assert.equal(await versions("b"), null);
  await assert.rejects(versions("down"), /down: HTTP 503/);
});

test("a maven-metadata.xml gives the versions", () => {
  const xml = "<metadata><versioning><latest>0.12.0</latest><versions><version>0.1.0</version><version>0.2.0</version><version>0.12.0</version></versions></versioning></metadata>";
  assert.deepEqual(versionsFromMetadata(xml), ["0.1.0", "0.2.0", "0.12.0"]);
  assert.deepEqual(versionsFromMetadata("<metadata/>"), []);
});

test("no published POM carries an address: a POM is for good, an address may move", () => {
  const root = new URL("..", import.meta.url).pathname;
  const shipped = publishable(root);
  assert.ok(shipped.some(({ artifactId }) => artifactId === "krizaka-parent"));
  for (const { artifactId, dir } of shipped) {
    assert.doesNotMatch(readFileSync(join(dir, "pom.xml"), "utf8"), /digitaloceanspaces|<repositories>|<pluginRepositories>|<distributionManagement>/, artifactId);
  }
});

test("this build declares our repository in one place, .mvn/settings.xml: releases only, a bad checksum fails", () => {
  const settings = file(".mvn/settings.xml");
  assert.match(repositoryUrl(settings), /^https:\/\/.+\/maven\/$/);
  assert.match(settings.replaceAll(/\s+/g, ""), /<releases><checksumPolicy>fail<\/checksumPolicy><\/releases><snapshots><enabled>false<\/enabled><\/snapshots>/);
  assert.match(settings, /<id>maven-default-http-blocker<\/id>/, "Maven's default this file replaces is kept");
  assert.match(file(".mvn/maven.config"), /^-gs\n\$\{session\.rootDirectory\}\/\.mvn\/settings\.xml$/m);
  assert.throws(() => repositoryUrl("<settings/>"), /declares no repository krizaka-artifacts/);
});

test("our repository is asked for com.krizaka and nothing else, in the syntax Maven 3.9 reads too (GitHub's dependency submission runs it)", () => {
  assert.match(file(".mvn/maven.config"), /^-Daether\.remoteRepositoryFilter\.groupId=true$/m);
  assert.match(file(".mvn/maven.config"), /^-Daether\.remoteRepositoryFilter\.groupId\.basedir=\$\{session\.rootDirectory\}\/\.mvn\/filters$/m);
  // Maven 3.9 knows no « everything but »: a filter on Central there refuses every plugin (krizaka-internal#8323).
  assert.deepEqual(readdirSync(new URL("../.mvn/filters", import.meta.url)), ["groupId-krizaka-artifacts.txt"]);
  assert.equal(file(".mvn/filters/groupId-krizaka-artifacts.txt"), "com.krizaka\n");
});

/** The jars no release carries yet: nothing to compare them with. Named here with their first release, taken out at the next one. */
const NEVER_RELEASED = [];

test("the binary-compatibility check fails when it finds no release to compare with, except for a new module named here", () => {
  const parent = file("krizaka-parent/pom.xml");
  assert.match(parent, /<japicmp\.skip>\$\{maven\.deploy\.skip\}<\/japicmp\.skip>/, "only a jar that is never deployed is not compared");
  assert.doesNotMatch(parent, /<\/oldVersion>|<goal>released-version</, "the latest release may have the version of the project: canary/compatibility/comparison.test.sh");
  assert.match(parent, /<japicmp\.neverReleased>false<\/japicmp\.neverReleased>/);
  assert.match(parent, /<ignoreMissingOldVersion>\$\{japicmp\.neverReleased\}<\/ignoreMissingOldVersion>/);
  const root = new URL("..", import.meta.url).pathname;
  const exempt = publishable(root).filter(({ dir }) => /<japicmp\.(neverReleased|skip)>true</.test(readFileSync(join(dir, "pom.xml"), "utf8")));
  assert.deepEqual(exempt.map(({ artifactId }) => artifactId), NEVER_RELEASED);
});

test("the workflow opens no issue (public repo: internal issues live in krizaka-internal)", () => {
  assert.doesNotMatch(file(".github/workflows/published-check.yml"), /gh issue|issues:\s*write/);
});

test("no script, workflow or POM of this repository names the GitHub Packages Maven registry", () => {
  for (const path of [".github/workflows/ci.yml", ".github/workflows/release-please.yml", ".github/workflows/published-check.yml", "krizaka-parent/pom.xml", "scripts/check-published.mjs"]) {
    assert.doesNotMatch(file(path), /maven\.pkg\.github\.com|registry: github|packages: read/, path);
  }
});

test("the scheduled check runs the script of the release it checks: a release from before our repository answers for itself", () => {
  const yml = file(".github/workflows/published-check.yml");
  assert.ok(yml.indexOf("git checkout") < yml.indexOf("node scripts/check-published.mjs"));
  assert.doesNotMatch(yml, /--registry/);
});
