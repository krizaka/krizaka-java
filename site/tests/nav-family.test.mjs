import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { family } from "@krizaka/org";

const read = (file) => readFileSync(new URL(`../${file}`, import.meta.url), "utf8");

test("the bar links this site and its source only: the family is in the footer", () => {
  const bar = read("app/components/SiteBar.tsx");
  assert.doesNotMatch(bar, /NavBar\.Family|KRIZAKA_URL|UI_URL|OPEN_SOURCE_URL|GITHUB_ORG_URL|https?:\/\//);
  for (const part of ["Brand", "Repo", "Language", "Mobile", "MobilePreferences"]) assert.match(bar, new RegExp(`<NavBar\\.${part}\\b`), part);
  assert.match(read("app/components/SiteFoot.tsx"), /current="java"/);
});

test("the strip reads the family table of @krizaka/org: no typed member, no typed address", () => {
  const strip = read("app/components/FamilyStrip.tsx") + read("lib/family.ts");
  assert.match(strip, /import \{ family \} from "@krizaka\/org"/);
  assert.doesNotMatch(strip, /https?:\/\//);
  const shown = family.filter((member) => ["krizaka", "sovkora", "verikora", "folioviv", "kridoc", "agents"].includes(member.id) || ["blog", "library"].includes(member.kind));
  assert.equal(shown.length, 11);
  for (const { id, urls } of shown) assert.match(urls.site ?? "", /^https:\/\//, id);
  assert.equal(family.find((member) => member.id === "java").urls.site, "https://java.krizaka.com");
});
