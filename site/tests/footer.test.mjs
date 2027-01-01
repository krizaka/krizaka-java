import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync, readdirSync } from "node:fs";

/* One footer (SiteFoot): the library's SiteFooter, whose legal line, legal links and social accounts are @krizaka/org's. The built
   pages are read by built/register.test.mjs; this keeps a second footer, or a typed address, out of the sources. */
const read = (file) => readFileSync(new URL(`../${file}`, import.meta.url), "utf8");
const walk = (dir) => readdirSync(new URL(`../${dir}/`, import.meta.url), { withFileTypes: true }).flatMap((entry) => (entry.isDirectory() ? walk(`${dir}/${entry.name}`) : [`${dir}/${entry.name}`]));

test("the frame renders the footer once, after the page", () => {
  const frame = read("app/components/SiteRoot.tsx");
  assert.equal(frame.match(/<SiteFoot\b/g)?.length, 1);
  assert.ok(frame.indexOf("</Content>") < frame.indexOf("<SiteFoot"));
  assert.doesNotMatch(frame, /<DocsLayout/, "the sidebar belongs to the documentation, not to the home");
});

test("the legal line and the social accounts are the ones of @krizaka/org", () => {
  const footer = read("app/components/SiteFoot.tsx");
  for (const source of ["org.company.legalName", "org.company.city", "org.footer.legal", "org.links.social"]) assert.ok(footer.includes(source), source);
  assert.ok(!footer.includes("neq"), "the company's number stays on krizaka.com");
});

test("no second footer and no typed social account", () => {
  const offenders = walk("app")
    .filter((file) => /\.tsx?$/.test(file) && !file.endsWith("/SiteFoot.tsx"))
    .filter((file) => /<FamilyFooter\b|<SiteFooter\b|<footer\b|@krizaka\/ui\/site-footer/.test(read(file)));
  assert.deepEqual(offenders, []);
  assert.deepEqual(walk("app").filter((file) => /\.tsx?$/.test(file) && /instagram\.com|linkedin\.com|youtube\.com|facebook\.com|central\.sonatype|search\.maven\.org/.test(read(file))), []);
});
