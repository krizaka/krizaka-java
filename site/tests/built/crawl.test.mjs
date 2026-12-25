import { test } from "node:test";
import assert from "node:assert/strict";
import { brands, family } from "@krizaka/org";
import { addressOf, built, builtPages, central, former, isBuilt, LOCALES, SITE_URL, withSite, words } from "./built-site.mjs";

/* What a search engine, an assistant and a shared link read (krizaka-internal#8134). */

const ORGANIZATION = "https://www.krizaka.com/#organization";
const sentenceOf = (locale) => `${words(locale).home.hero.promise} ${words(locale).home.hero.result}`;
/** The addresses of the page of a slug, by the language a search engine is told. */
const alternatesOf = (slug) => ({ en: `${SITE_URL}${addressOf("en", slug)}`, fr: `${SITE_URL}${addressOf("fr", slug)}`, "x-default": `${SITE_URL}${addressOf("en", slug)}` });
const hreflangs = (markup) => Object.fromEntries([...markup.matchAll(/hreflang="([^"]+)" href="([^"]+)"/gi)].map(([, language, href]) => [language, href]));

test("the sitemap names both languages and the default", () => {
  const entries = [...built("sitemap.xml").matchAll(/<url>[\s\S]*?<\/url>/g)].map(([entry]) => ({ entry, at: /<loc>([^<]+)<\/loc>/.exec(entry)[1] }));
  const pages = builtPages().map(([file]) => file).filter((file) => /^(?:en|fr)\//.test(file));
  assert.deepEqual(entries.map(({ at }) => at).sort(), pages.map((file) => `${SITE_URL}/${file.replace(/index\.html$/, "")}`).sort(), "every page, and no redirect");
  for (const { entry, at } of entries) {
    const slug = new URL(at).pathname.split("/").slice(2).join("/").replace(/\/$/, "");
    assert.deepEqual(hreflangs(entry), alternatesOf(slug), at);
    assert.match(entry, /<lastmod>\d{4}-\d{2}-\d{2}/, at);
  }
});

const linksOf = (text) => [...text.matchAll(/\]\((https:\/\/[^)\s]+)\)/g)].map(([, href]) => href);
const PRODUCTS = brands.filter((brand) => brand.kind === "product").map((brand) => brand.commercialName);

test("llms.txt lists the pages and no product description", () => {
  const text = built("llms.txt");
  const links = linksOf(text);
  for (const path of former.pages) assert.ok(links.includes(`${SITE_URL}/en${path}`), path);
  const homes = new Map(family.map((member) => [member.urls.site, member.name]));
  for (const name of ["llms.txt", "llms-full.txt"]) {
    const read = built(name);
    assert.doesNotMatch(read, /\/\/dev\./, name);
    assert.doesNotMatch(read, /\]\(\//, `${name}: a link an assistant cannot follow`);
    for (const href of linksOf(read).filter((one) => one.startsWith(SITE_URL) && one !== SITE_URL)) {
      const { pathname } = new URL(href);
      assert.match(pathname, /^\/(?:en|fr)\/|^\/sitemap\.xml$/, `${name}: ${href}`);
      assert.ok(isBuilt(pathname.endsWith("/") ? `${pathname}index.html` : pathname), `${name}: ${href}`);
    }
    const naming = read.split("\n").filter((line) => PRODUCTS.some((product) => line.toLowerCase().includes(product.toLowerCase())));
    assert.equal(naming.length, PRODUCTS.length, `${name}: ${naming.join("\n")}`);
    for (const line of naming) {
      const [, label, href] = /^- \[([^\]]+)\]\(([^)]+)\)$/.exec(line) ?? [];
      assert.equal(homes.get(href), label, `${name}: « ${line} » is a name and its public address`);
    }
  }
  assert.ok(text.includes(sentenceOf("en")) && text.includes(words("en").home.hero.lead) && text.includes(central().bom.version), "it says what the home says");
  for (const name of ["Krizaka", "Krizaka UI"]) assert.equal(links.filter((href) => homes.get(href) === name).length, 1, name);
  assert.equal(links.filter((href) => href === "https://github.com/krizaka/krizaka-java").length, 1, "the source");
});

/** The JSON-LD nodes of a built page. */
const nodesOf = (file) => [...built(file).matchAll(/<script type="application\/ld\+json">([\s\S]*?)<\/script>/g)].map(([, json]) => JSON.parse(json));

test("the structured data leads back to Krizaka", () => {
  const home = `${SITE_URL}${addressOf("en")}`;
  for (const locale of LOCALES) {
    const nodes = nodesOf(`${locale}/index.html`);
    assert.deepEqual(nodes.map((node) => node["@type"]), ["WebPage", "WebSite", "SoftwareSourceCode"]);
    for (const node of nodes) assert.equal(node.publisher["@id"], ORGANIZATION);
    const [page, site, source] = nodes;
    // The site and its source are one thing in both languages: one `@id` has one address, the default language's.
    assert.deepEqual([page.url, site.url, source.url], [`${SITE_URL}${addressOf(locale)}`, home, home]);
    assert.deepEqual([page.name, page.description], [sentenceOf(locale), words(locale).home.hero.lead]);
    assert.equal(source.codeRepository, "https://github.com/krizaka/krizaka-java");
    const [crumbs, article] = nodesOf(`${locale}/start/index.html`);
    assert.deepEqual(crumbs.itemListElement.map(({ item }) => item), [addressOf(locale), addressOf(locale, "start")].map((path) => `${SITE_URL}${path}`));
    assert.equal(article.publisher["@id"], ORGANIZATION);
  }
});

/** What the head of a page tells, read by the browser. */
const headOf = (page) =>
  page.evaluate(() => {
    const content = (selector) => document.head.querySelector(selector)?.getAttribute("content");
    const pathsOf = (rel) => [...document.head.querySelectorAll(`link[rel="${rel}"]`)].map((link) => [link.media, new URL(link.href).pathname]);
    return {
      title: document.title,
      shared: content('meta[property="og:title"]'),
      description: content('meta[name="description"]'),
      canonical: document.head.querySelector('link[rel="canonical"]')?.href,
      image: content('meta[property="og:image"]'),
      card: content('meta[name="twitter:image"]'),
      alternates: Object.fromEntries([...document.head.querySelectorAll('link[rel="alternate"][hreflang]')].map((link) => [link.hreflang, link.href])),
      icons: pathsOf("icon"),
      apple: pathsOf("apple-touch-icon"),
    };
  });

const ICONS = {
  icons: ["light", "dark"].map((scheme) => [`(prefers-color-scheme: ${scheme})`, `/marks/krizaka-small-${scheme}.svg`]),
  apple: [["", "/marks/krizaka-180.png"]],
};

test("the title is the promise of the home", () =>
  withSite(async (open) => {
    for (const locale of LOCALES) {
      const image = `${SITE_URL}/${locale}/share.png`;
      const page = await open({ path: addressOf(locale) });
      const title = (await page.locator("h1").textContent()).replaceAll(/\s+/g, " ");
      assert.equal(title, sentenceOf(locale));
      assert.deepEqual(await headOf(page), { title, shared: title, description: words(locale).home.hero.lead, canonical: `${SITE_URL}${addressOf(locale)}`, image, card: image, alternates: alternatesOf(""), ...ICONS });
      const guide = await headOf(await open({ path: addressOf(locale, "messaging") }));
      assert.deepEqual([guide.image, guide.canonical, guide.alternates], [image, `${SITE_URL}${addressOf(locale, "messaging")}`, alternatesOf("messaging")], "a guide is shared with the same image");
    }
    const { icons, apple } = await headOf(await open({ path: "/no-such-page/" }));
    assert.deepEqual({ icons, apple }, ICONS, "the 404 wears the same icons");
  }));

test("the manifest installs the English home with the official mark", () => {
  const manifest = JSON.parse(built("manifest.webmanifest"));
  assert.equal(manifest.start_url, addressOf("en"));
  assert.deepEqual(manifest.icons.map(({ src, sizes }) => [src, sizes]), [["/marks/krizaka-192.png", "192x192"], ["/marks/krizaka-512.png", "512x512"]]);
  for (const { src } of manifest.icons) assert.ok(isBuilt(src), src);
});
