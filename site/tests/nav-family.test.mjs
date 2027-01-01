import { test } from "node:test";
import assert from "node:assert/strict";
import { existsSync, readFileSync } from "node:fs";
import { org } from "@krizaka/org";

const read = (file) => readFileSync(new URL(`../${file}`, import.meta.url), "utf8");

test("the bar links this site and its source only: the family is in the footer", () => {
  const bar = read("app/components/SiteBar.tsx");
  assert.doesNotMatch(bar, /NavBar\.Family|KRIZAKA_URL|UI_URL|OPEN_SOURCE_URL|GITHUB_ORG_URL|https?:\/\//);
  for (const part of ["Brand", "Repo", "Language", "Mobile", "MobilePreferences"]) assert.match(bar, new RegExp(`<NavBar\\.${part}\\b`), part);
  assert.match(read("app/components/SiteFoot.tsx"), /current="java"/);
});

test("the footer is the one every site shares: this site draws no family of its own", () => {
  const foot = read("app/components/SiteFoot.tsx");
  assert.match(foot, /siteFooterConfig\(org, \{/);
  assert.doesNotMatch(foot, /https?:\/\/|className|social|legal:/);
  assert.doesNotMatch(read("app/globals.css"), /kz-site-foot/);
  for (const own of ["app/components/FamilyStrip.tsx", "lib/family.ts"]) assert.equal(existsSync(new URL(`../${own}`, import.meta.url)), false, own);
  assert.equal(org.family.find((member) => member.id === "java").url, "https://java.krizaka.com");
});
