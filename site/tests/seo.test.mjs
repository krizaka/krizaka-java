import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { homeOf, marked, plain } from "../lib/family.ts";
import { REPOSITORY_URL } from "../lib/site.ts";

const read = (p) => readFileSync(new URL(`../${p}`, import.meta.url), "utf8");

test("robots.ts welcomes the AI crawlers of the Krizaka family", () => {
  const robots = read("app/robots.ts");
  for (const bot of ["GPTBot", "ClaudeBot", "PerplexityBot", "Google-Extended", "CCBot", "OAI-SearchBot", "Claude-SearchBot"]) assert.ok(robots.includes(`"${bot}"`), bot);
  assert.match(robots, /sitemap: `\$\{SITE_URL\}\/sitemap\.xml`/);
});

test("every JSON-LD node leads back to the Krizaka Organization and the home declares the source code", () => {
  const seo = read("lib/seo.ts");
  assert.match(seo, /ORG_ID = `\$\{KRIZAKA_URL\}\/#organization`/);
  assert.match(seo, /"@type": "SoftwareSourceCode"/);
  assert.match(seo, /"@type": "WebSite"/);
  assert.ok((seo.match(/publisher: ORG/g) ?? []).length >= 3);
});

test("every page names the share image of its language, and the sitemap is dated by the build", () => {
  assert.match(read("lib/seo.ts"), /images: \[image\]/);
  for (const locale of ["en", "fr"]) assert.match(read(`app/${locale}/share.png/route.ts`), /force-static/);
  assert.match(read("app/sitemap.ts"), /lastModified/);
});

test("llms.txt points back to the company, to Krizaka UI and to the source", () => {
  const homes = [...marked, ...plain].map(homeOf);
  for (const url of ["https://www.krizaka.com", "https://ui.krizaka.com"]) assert.ok(homes.includes(url), url);
  assert.equal(REPOSITORY_URL, "https://github.com/krizaka/krizaka-java");
  assert.match(read("scripts/postbuild.mjs"), /\[\.\.\.marked, \.\.\.unmarked\]\.map[^\n]*\(\$\{REPOSITORY_URL\}\)/);
});

/* The built files are read by built/crawl.test.mjs. */
test("llms.txt and the redirects type no address: they read the one place that knows it", () => {
  assert.doesNotMatch(read("scripts/postbuild.mjs"), /https?:\/\//);
});

test("the changelog pages carry JSON-LD back to the Organization (the SEO family check refuses a page without)", () => {
  const view = read("app/components/ChangelogView.tsx");
  assert.match(view, /application\/ld\+json/);
  assert.match(view, /articleJsonLd\(locale, "\/changelog"/);
});
