import { test } from "node:test";
import assert from "node:assert/strict";
import { addressOf, built, builtFiles, former, isBuilt, LOCALES, SITE_URL, withSite, words } from "./built-site.mjs";

/* Both languages have a prefix (krizaka-internal#8134), and every address that answered before still does: tests/former-addresses.json
   is what the site had on 2026-12-25. */

const NOT_FOUND = ["404.html", "404/index.html", "_not-found/index.html"];
const now = (path) => `/en${path}`;
const addressAt = (page) => page.evaluate(() => location.pathname + location.search + location.hash);
const langOf = (page) => page.evaluate(() => document.documentElement.lang);

test("every page has its language in its address", () => {
  const redirects = former.pages.map((path) => `${path.slice(1)}index.html`);
  const files = builtFiles([".html"]).map(([file]) => file);
  const outside = files.filter((file) => !/^(?:en|fr)\//.test(file));
  assert.deepEqual(outside.sort(), [...NOT_FOUND, ...redirects].sort());
  const pagesIn = (locale) => files.filter((file) => file.startsWith(`${locale}/`)).map((file) => file.slice(locale.length + 1));
  assert.ok(pagesIn("en").length >= former.pages.length);
  assert.deepEqual(pagesIn("en"), pagesIn("fr"), "the same pages in both languages");
  for (const locale of LOCALES) for (const page of pagesIn(locale)) assert.match(built(`${locale}/${page}`), new RegExp(`<html lang="${locale}"`), page);
});

test("every former address leads to the same page", () =>
  withSite(async (open) => {
    for (const path of former.pages) {
      const page = await open({ path });
      await page.waitForURL((url) => url.pathname === now(path));
      assert.equal(await langOf(page), "en", path);
      assert.equal(await page.locator("h1").count(), 1, path);
      await page.context().close();
      // A search engine passes the rank of the old address on: the new one is canonical, and nothing says noindex.
      const redirect = built(`${path.slice(1)}index.html`);
      assert.ok(redirect.includes(`<link rel="canonical" href="${SITE_URL}${now(path)}">`), path);
      assert.ok(redirect.includes(`<a href="${now(path)}">`), path);
      assert.doesNotMatch(redirect, /noindex/, path);
      assert.ok(isBuilt(`fr${path}index.html`), `/fr${path} has not moved`);
    }
    const still = await open({ path: "/start/", javaScriptEnabled: false });
    await still.waitForURL("**/en/start/");
  }));

test("every former file still answers", () => {
  for (const [path, copied] of Object.entries(former.files)) assert.ok(built(path, null).equals(built(copied, null)), `${path} is ${copied}`);
});

test("a redirect keeps the anchor", () =>
  withSite(async (open) => {
    for (const path of ["/#modules", "/messaging/#the-envelope"]) {
      const page = await open({ path });
      await page.waitForURL((url) => url.pathname.startsWith("/en/"));
      assert.equal(await addressAt(page), now(path));
      assert.equal(await page.locator(new URL(path, SITE_URL).hash).count(), 1, `${path}: the anchor is on the page`);
    }
  }));

test("a redirect keeps the query", () =>
  withSite(async (open) => {
    for (const path of ["/start/?utm_source=krizaka", "/?a=1&b=2#modules"]) {
      const page = await open({ path });
      await page.waitForURL((url) => url.pathname.startsWith("/en/"));
      assert.equal(await addressAt(page), now(path));
    }
  }));

test("the former feed still answers", () => {
  const feed = built("changelog/feed.xml");
  assert.equal(feed, built("en/changelog/feed.xml"));
  assert.match(feed, /<language>en/);
  assert.ok(feed.includes(`${SITE_URL}/en/changelog/`), "it names the page where it is now");
  const outsideGuids = feed.replaceAll(/<guid[^>]*>[^<]*<\/guid>/g, "");
  assert.ok(!outsideGuids.includes(`${SITE_URL}/changelog/`), "only the entries' identifiers keep the former address");
});

/* A feed reader knows an entry by its guid: a new one would show every release again. */
test("the entries of the English feed keep their former guid and lead to the new address", () => {
  for (const [file, link, guid] of [["en/changelog/feed.xml", "/en/changelog/", "/changelog/"], ["fr/changelog/feed.xml", "/fr/changelog/", "/fr/changelog/"]]) {
    const entries = [...built(file).matchAll(/<link>([^<]*)<\/link><guid isPermaLink="true">([^<]*)<\/guid>/g)].map(([, ...pair]) => pair);
    assert.ok(entries.length > 0 && entries.length === built(file).split("<item>").length - 1, file);
    for (const [at, id] of entries) {
      const { hash } = new URL(at);
      assert.match(hash, /^#krizaka-java-\d+-\d+-\d+$/, file);
      assert.deepEqual([at, id], [`${SITE_URL}${link}${hash}`, `${SITE_URL}${guid}${hash}`], file);
    }
  }
});

test("the language switch keeps the page", () =>
  withSite(async (open) => {
    for (const [from, to] of [["en", "fr"], ["fr", "en"]]) {
      for (const slug of ["messaging", "changelog", ""]) {
        const page = await open({ path: addressOf(from, slug) });
        await page.locator(`.kz-site-bar button[aria-label^="${words(from).bar.language}"]:visible`).click();
        await page.locator(`.kz-site-bar a[href="${addressOf(to, slug)}"]:visible`).first().click();
        await page.waitForURL((url) => url.pathname === addressOf(to, slug));
        await page.waitForFunction((lang) => document.documentElement.lang === lang, to);
        assert.equal(await page.locator("h1").count(), 1);
      }
    }
  }));

test("a link between guides stays in the language, at the page itself", () => {
  for (const locale of LOCALES) {
    const pages = builtFiles([".html"]).filter(([name]) => name.startsWith(`${locale}/`));
    assert.ok(pages.length >= former.pages.length, locale);
    for (const [file, html] of pages) {
      const links = [...html.matchAll(/<a\b[^>]*?\shref="(\/(?!\/)[^"#]*)/g)].map(([, href]) => href);
      assert.ok(links.length > 0, file);
      const wrong = links.filter((href) => !/^\/(?:en|fr)\//.test(href) || !isBuilt(href.endsWith("/") ? `${href}index.html` : href));
      assert.deepEqual(wrong, [], file);
      const article = html.slice(html.indexOf("<article"), html.indexOf("</article>"));
      const strayed = [...article.matchAll(/\shref="(\/[^"]*)"/g)].map(([, href]) => href).filter((href) => !href.startsWith(`/${locale}/`));
      assert.deepEqual(strayed, [], `${file}: a guide links to the other language`);
    }
  }
});
