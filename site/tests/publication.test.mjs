import { test } from "node:test";
import assert from "node:assert/strict";
import { readdirSync, readFileSync } from "node:fs";
import { join } from "node:path";
import { homeContent } from "../lib/home.ts";
import { CLAIM, claimsWithoutVersion, listedVersions } from "./central-claims.mjs";

/* « Maven Central » is said only beside a version Maven Central lists (krizaka-internal#8133). This half reads the messages and the
   sources; built/publication.test.mjs reads what a visitor can fetch. */
const root = new URL("../", import.meta.url).pathname;
const read = (path) => readFileSync(join(root, path), "utf8");
const claims = (text) => text.match(CLAIM) !== null;

const strings = (value, path = "") => (typeof value === "string" ? [[path, value]] : Object.entries(value).flatMap(([key, inner]) => strings(inner, path ? `${path}.${key}` : key)));
const walk = (dir) =>
  readdirSync(join(root, dir), { withFileTypes: true }).flatMap((entry) => (entry.name === "generated" ? [] : entry.isDirectory() ? walk(`${dir}/${entry.name}`) : [`${dir}/${entry.name}`]));

/** The words that name Maven Central: the label of the BOM's version, the column of the modules' versions, and its note. */
const CLAIMING = ["home.facts.bom", "home.families.note", "home.families.published"];

const messages = (locale) => JSON.parse(read(`messages/${locale}.json`));
const { maven, bom } = JSON.parse(read("lib/generated/maven-versions.json"));
const { modules } = JSON.parse(read("lib/generated/building-blocks.json"));
const { platform } = JSON.parse(read("lib/generated/proof.json"));

/** What the home says, in the words of a language. */
const homeIn = (locale) =>
  homeContent(messages(locale).home, { bom, published: maven, artifacts: new Set(modules.map((module) => module.id)), repositoryVersion: "999.0.0", platform, license: "Apache-2.0" });

test("a Central claim gives the version Central lists", () => {
  for (const locale of ["en", "fr"]) {
    const claiming = strings(messages(locale)).filter(([, text]) => claims(text)).map(([key]) => key);
    assert.deepEqual(claiming.sort(), CLAIMING, `${locale}: the messages that name Maven Central`);
    const { facts, modules: table } = homeIn(locale);
    assert.deepEqual(facts.filter(({ term }) => claims(term)).map(({ details }) => details), [bom.version]);
    assert.ok(claims(table.columns.version) && claims(table.note));
    assert.deepEqual(table.rows.map((row) => row.version), table.rows.map((row) => maven[row.name] ?? null));
    assert.ok(table.rows.some((row) => row.version), "the column has a version");
  }
});

test("no source and no guide names Maven Central to a reader", () => {
  // A comment is not read by a visitor: the code without them.
  const code = (text) => text.replaceAll(/\/\*[\s\S]*?\*\/|^\s*\/\/.*$/gm, "").replaceAll(/\s\/\/\s.*$/gm, "");
  const files = ["app", "lib", "scripts", "content"].flatMap(walk).filter((file) => /\.(tsx?|mjs|mdx|json|css)$/.test(file));
  assert.ok(files.length > 60);
  assert.deepEqual(files.filter((file) => claims(file.endsWith(".mdx") ? read(file) : code(read(file)))), []);
});

test("a claim with no listed version beside it is refused", () => {
  const versions = new Set(["0.13.0"]);
  assert.deepEqual(claimsWithoutVersion("BOM on Maven Central: 0.13.0", versions), []);
  assert.equal(claimsWithoutVersion("Published on Maven Central.", versions).length, 1);
  assert.equal(claimsWithoutVersion("On Maven Central: 0.19.7", versions).length, 1, "a version Central does not list");
  assert.equal(claimsWithoutVersion(`0.13.0 ${"x".repeat(2000)} on maven  central`, versions).length, 1, "a version far from the claim");
  assert.ok(listedVersions().has(bom.version));
});
