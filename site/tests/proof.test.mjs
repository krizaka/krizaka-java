import { test } from "node:test";
import assert from "node:assert/strict";
import { mkdirSync, mkdtempSync, readFileSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { generate, platformOf } from "../scripts/gen-proof.mjs";

const read = (path) => readFileSync(new URL(`../${path}`, import.meta.url), "utf8");
const POM = "<properties><java.version>21</java.version><spring-boot.version>4.0.8</spring-boot.version></properties>";

test("the platform is read from this repository only", () => {
  const repository = mkdtempSync(join(tmpdir(), "kz-java-proof-"));
  const out = join(repository, "generated", "proof.json");
  mkdirSync(join(repository, "krizaka-parent"));
  writeFileSync(join(repository, "krizaka-parent", "pom.xml"), POM);
  // The parent POM of the given checkout is all it needs, and the platform is all it writes.
  assert.deepEqual(generate({ repository, out }), { platform: { java: "21", springBoot: "4.0.8", springBootMinor: "4.0" } });
  assert.deepEqual(JSON.parse(readFileSync(out, "utf8")), { platform: { java: "21", springBoot: "4.0.8", springBootMinor: "4.0" } });
  // Nothing in the generation of the site clones, or asks a token for, a repository.
  const scripts = [...JSON.parse(read("package.json")).scripts.gen.matchAll(/scripts\/[\w-]+\.mjs/g)].map(([script]) => script);
  assert.ok(scripts.includes("scripts/gen-proof.mjs") && scripts.includes("scripts/gen-example.mjs"));
  for (const script of scripts) assert.doesNotMatch(read(script), /"clone"|git clone|GH_TOKEN|GITHUB_TOKEN|\bgh\b\s+(?:api|repo)/, script);
});

test("the site states the platform of the parent POM", () => {
  const { platform } = JSON.parse(read("lib/generated/proof.json"));
  assert.deepEqual(platform, platformOf(read("../krizaka-parent/pom.xml")));
});

test("a parent POM that does not say its platform stops the build", () => {
  assert.throws(() => platformOf("<properties/>"), /java\.version/);
  assert.throws(() => platformOf("<java.version>21</java.version>"), /spring-boot\.version/);
});
