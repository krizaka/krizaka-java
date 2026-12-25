import { test } from "node:test";
import assert from "node:assert/strict";
import { existsSync, mkdtempSync, readdirSync, readFileSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { checkContent, checkNames, productNamedIn } from "../scripts/check-content.mjs";
import { publicationTarget } from "../lib/publication.ts";

const page = (body, title = "T") => `---\ntitle: ${title}\ndescription: D\n---\n\n${body}\n`;
function fixture(files) {
  const dir = mkdtempSync(join(tmpdir(), "kz-java-content-"));
  for (const [name, content] of Object.entries(files)) writeFileSync(join(dir, name), content);
  return dir;
}
const meta = (pages) => JSON.stringify({ pages });

test("the real content is in both languages and consistent", () => {
  assert.deepEqual(checkContent(), []);
});

test("a page without its French twin is refused", () => {
  const dir = fixture({ "index.mdx": page("x"), "meta.json": meta(["index"]), "meta.fr.json": meta(["index"]) });
  assert.match(checkContent(dir).join("\n"), /no French page/);
});

test("a page missing from a meta file is refused", () => {
  const dir = fixture({ "index.mdx": page("x"), "index.fr.mdx": page("x"), "meta.json": meta([]), "meta.fr.json": meta(["index"]) });
  assert.match(checkContent(dir).join("\n"), /meta\.json \(en\) does not list index/);
});

test("a French page that drops a code block, a token or a link is refused", () => {
  const en = page("[a](/web) `%krizaka-bom%`\n\n```xml\n<a/>\n```\n\n<PendingRelease />");
  const dir = fixture({ "index.mdx": en, "index.fr.mdx": page("[a](/security)"), "meta.json": meta(["index"]), "meta.fr.json": meta(["index"]) });
  const out = checkContent(dir).join("\n");
  assert.match(out, /fences/);
  assert.match(out, /components/);
  assert.match(out, /links/);
});

test("a page without a description is refused", () => {
  const dir = fixture({ "index.mdx": "---\ntitle: T\n---\n\nx", "index.fr.mdx": page("x"), "meta.json": meta(["index"]), "meta.fr.json": meta(["index"]) });
  assert.match(checkContent(dir).join("\n"), /no description/);
});

const read = (p) => readFileSync(new URL(`../${p}`, import.meta.url), "utf8");
const guides = () => readdirSync(new URL("../content/docs/", import.meta.url)).filter((f) => f.endsWith(".mdx"));

test("no guide names a product", () => {
  assert.deepEqual(checkNames(), []);
  // The /map guide prints each artifact's POM description.
  const { modules } = JSON.parse(read("lib/generated/building-blocks.json"));
  assert.deepEqual(modules.filter((m) => productNamedIn(m.description ?? "")).map((m) => m.id), []);
});

test("a guide that names a product is refused", () => {
  const dir = fixture({ "index.mdx": page("Used by Sovkora."), "index.fr.mdx": page("[x](https://www.krizaka.com/docs/verikora)"), "meta.json": meta(["index"]), "meta.fr.json": meta(["index"]) });
  const out = checkContent(dir).join("\n");
  assert.match(out, /index\.mdx: names a product \(Sovkora\)/);
  assert.match(out, /index\.fr\.mdx: names a product \(Verikora\)/);
});

test("a message of the guides that names a product is refused, the home's proof section apart", () => {
  const messages = fixture({ "en.json": JSON.stringify({ features: { note: "From Folioviv." }, home: { proof: { title: "Sovkora" } } }), "fr.json": JSON.stringify({ map: { note: "Kridoc" } }) });
  const dir = fixture({});
  assert.deepEqual(checkNames(dir, messages), ["messages/en.json features.note: names a product (Folioviv)", "messages/fr.json map.note: names a product (Kridoc)"]);
});

/* A public release is not « our Maven repository »: while ci.yml deploys nowhere (krizaka-internal#3345), no text says builds
   go to one. `home.specimen.repository` leaves with the old home (krizaka-internal#8133). */
test("no page claims a repository the build does not publish to", () => {
  if (publicationTarget(read("../.github/workflows/ci.yml")) !== "none") return;
  const claim = /maven repository|d[ée]p[ôo]t maven/i;
  const texts = guides().map((f) => [f, read(`content/docs/${f}`)]);
  for (const locale of ["en", "fr"]) {
    const messages = JSON.parse(read(`messages/${locale}.json`));
    delete messages.home.specimen.repository;
    texts.push([`messages/${locale}.json`, JSON.stringify(messages)]);
  }
  for (const source of ["scripts/postbuild.mjs", "lib/model.ts"]) texts.push([source, read(source)]);
  assert.deepEqual(texts.filter(([, text]) => claim.test(text)).map(([name]) => name), []);
});

test("the billing guide links to the module where it lives", () => {
  const folder = "https://github.com/krizaka/krizaka-java/tree/main/krizaka-billing";
  assert.ok(existsSync(new URL("../../krizaka-billing/", import.meta.url)));
  for (const file of ["content/docs/billing.mdx", "content/docs/billing.fr.mdx"]) {
    assert.equal(read(file).split(`](${folder})`).length - 1, 2, `${file}: the two source links`);
    assert.doesNotMatch(read(file), /github\.com\/krizaka\/krizaka-billing/, file);
  }
});
