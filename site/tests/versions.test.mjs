import { test } from "node:test";
import assert from "node:assert/strict";
import { mkdirSync, writeFileSync, existsSync, readFileSync } from "node:fs";
import { readdirSync } from "node:fs";
import { remarkVersions } from "../lib/remark-versions.ts";

/* the version the POMs declare, read as lib/model.ts does (that module is not loadable by node: extensionless imports) */
const blocks = JSON.parse(readFileSync(new URL("../lib/generated/building-blocks.json", import.meta.url), "utf8"));
const repositoryVersion = (id) => blocks.modules.find((m) => m.id === id).version;

const file = new URL("../lib/generated/maven-versions.json", import.meta.url);
if (!existsSync(file)) {
  mkdirSync(new URL("../lib/generated/", import.meta.url), { recursive: true });
  writeFileSync(file, JSON.stringify({ maven: { "krizaka-bom": repositoryVersion("krizaka-bom"), "krizaka-users-client": repositoryVersion("krizaka-bom") } }));
}
const known = JSON.parse(readFileSync(file, "utf8")).maven;

const tree = (value) => ({ type: "root", children: [{ type: "paragraph", children: [{ type: "text", value }, { type: "inlineCode", value }] }, { type: "code", value }] });

test("a version token becomes the release Maven Central lists, in text, inline code and code blocks", () => {
  const t = tree("<version>%krizaka-bom%</version>");
  remarkVersions()(t, { path: "page.mdx" });
  const expected = `<version>${known["krizaka-bom"]}</version>`;
  assert.equal(t.children[0].children[0].value, expected);
  assert.equal(t.children[0].children[1].value, expected);
  assert.equal(t.children[1].value, expected);
});

test("a token for an artifact Central does not list fails the build", () => {
  assert.throws(() => remarkVersions()(tree("%krizaka-nope%"), { path: "page.mdx" }), /krizaka-nope/);
});

test("a percent sign in prose is left alone", () => {
  const t = tree("10 % trace sampling and 5 % more");
  remarkVersions()(t, {});
  assert.equal(t.children[1].value, "10 % trace sampling and 5 % more");
});

test("no rendered BOM version differs from the repository's own: every page that states the BOM says repositoryVersion", () => {
  const expected = repositoryVersion("krizaka-bom");
  assert.equal(known["krizaka-bom"], expected, "the registry read must give the version the POMs declare (the generator reads our repository, not Central)");
  const dir = new URL("../content/docs/", import.meta.url);
  const pages = readdirSync(dir).filter((f) => f.endsWith(".mdx"));
  const stating = pages.filter((f) => readFileSync(new URL(f, dir), "utf8").includes("%krizaka-bom%"));
  assert.ok(stating.length >= 1, "the pages that state the BOM version");
  const published = JSON.parse(readFileSync(file, "utf8")).bom; // what the home and /start render ("one BOM: krizaka-bom <v>")
  if (published) assert.equal(published.version, expected, "the BOM snippet of the home and /start");
  for (const f of stating) {
    const tokens = readFileSync(new URL(f, dir), "utf8").match(/^.*%krizaka-bom%.*$/gm);
    const t = tree(tokens.join("\n"));
    remarkVersions()(t, { path: f });
    for (const line of t.children[1].value.split("\n")) assert.ok(line.includes(expected) && !line.includes("%krizaka-bom%"), `${f}: ${line}`);
  }
  assert.doesNotMatch(readdirSync(dir).map((f) => readFileSync(new URL(f, dir), "utf8")).join("\n"), /\b0\.13\.0\b/, "no typed 0.13.0");
});
