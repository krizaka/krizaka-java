import { test } from "node:test";
import assert from "node:assert/strict";
import { existsSync } from "node:fs";
import { brands } from "@krizaka/org";
import { FAMILIES, FAMILY_IDS } from "../../lib/families.ts";
import { addressOf, builtPages, central, LOCALES, withSite, words } from "./built-site.mjs";

/* The home as a visitor reads it (krizaka-internal#8133), against the messages and what Maven Central listed at the build. */

test("the first screen holds the title, the lead, the state and the button", () =>
  withSite(async (open) => {
    for (const locale of LOCALES) {
      const { hero } = words(locale).home;
      for (const [width, height] of [[360, 780], [1440, 900]]) {
        const page = await open({ path: addressOf(locale), width, height });
        const promise = page.getByRole("heading", { level: 1 });
        assert.equal((await promise.textContent()).replaceAll(/\s+/g, " "), `${hero.promise} ${hero.result}`);
        const shown = {
          title: promise,
          lead: page.getByText(hero.lead, { exact: true }),
          state: page.locator("[data-state-of-the-library]").first(),
          button: page.getByRole("link", { name: hero.action }).first(),
        };
        assert.match(await shown.state.textContent(), new RegExp(central().bom.version.replaceAll(".", "\\.")));
        assert.equal(await shown.button.getAttribute("href"), addressOf(locale, "start"));
        for (const [name, element] of Object.entries(shown)) {
          const box = await element.boundingBox();
          assert.ok(box.y >= 0 && box.y + box.height <= height && box.x >= 0 && box.x + box.width <= width, `${locale} ${width}×${height}: the ${name} is at ${JSON.stringify(box)}`);
        }
      }
    }
  }));

test("the install lines import the version Central lists", () =>
  withSite(async (open) => {
    const { version } = central().bom;
    for (const locale of LOCALES) {
      const { project, facts } = words(locale).home;
      const page = await open({ path: addressOf(locale) });
      const install = page.locator("[data-block=install]");
      const lines = async () => (await install.locator("pre:visible").textContent()).replaceAll(/\s+/g, " ");
      assert.match(await lines(), new RegExp(`<artifactId>krizaka-bom</artifactId> <version>${version}</version> <type>pom</type> <scope>import</scope>`));
      await install.getByRole("tab", { name: project.gradle }).click();
      assert.ok((await lines()).includes(`platform("com.krizaka:krizaka-bom:${version}")`), `${locale}: ${await lines()}`);
      const stated = await install.locator("dl > div").evaluateAll((pairs) => pairs.map((pair) => [...pair.children].map((one) => one.textContent)));
      assert.deepEqual(stated[0], [facts.bom, version]);
      assert.deepEqual(stated.map(([term]) => term), [facts.bom, facts.java, facts.boot, facts.license]);
    }
  }));

test("the six modules have their guide and their version", () =>
  withSite(async (open) => {
    const { maven } = central();
    for (const locale of LOCALES) {
      for (const [width, shown, row] of [[1440, "table", "tbody tr"], [390, "phone", ":scope > div"]]) {
        const page = await open({ path: addressOf(locale), width });
        const drawings = page.locator("[data-rows]:visible");
        assert.deepEqual(await drawings.evaluateAll((all) => all.map((one) => one.dataset.rows)), [shown], `${width}: the rows are read once`);
        const rows = await drawings.locator(row).evaluateAll((all) =>
          all.map((one) => ({ name: one.querySelector("a").textContent, guide: new URL(one.querySelector("a").href).pathname, text: one.textContent })),
        );
        assert.deepEqual(rows.map(({ name }) => name), FAMILY_IDS.map((id) => FAMILIES[id].module));
        for (const [index, { name, guide, text }] of rows.entries()) {
          const id = FAMILY_IDS[index];
          assert.equal(guide, addressOf(locale, FAMILIES[id].guide.slice(1)), name);
          assert.ok(existsSync(new URL(`../../out${guide}index.html`, import.meta.url)), `${name}: ${guide} is not built`);
          assert.ok(text.includes(words(locale).home.families.hooks[id]), name);
          assert.ok(text.endsWith(maven[name]), `${name}: ${text}`);
        }
      }
    }
  }));

const PRODUCTS = brands.filter((brand) => brand.kind === "product").map((brand) => brand.commercialName);

/** What a page says apart from the family strip, in its text and its attributes: read by the browser's own parser, without scripts. */
const saidOutsideTheStrip = (page, html) =>
  page.evaluate((source) => {
    const parsed = new DOMParser().parseFromString(source, "text/html");
    for (const left of parsed.querySelectorAll("script, [data-family-strip]")) left.remove();
    return parsed.documentElement.outerHTML.toLowerCase();
  }, html);

test("no product is named outside the family strip", () =>
  withSite(async (open) => {
    assert.ok(PRODUCTS.includes("Sovkora") && PRODUCTS.includes("Verikora"));
    const page = await open({});
    const sample = await saidOutsideTheStrip(page, '<p title="Kridoc">a</p><nav data-family-strip="">Sovkora</nav>');
    assert.ok(sample.includes("kridoc") && !sample.includes("sovkora"));
    // The changelog tells what each release did, in the words of that day.
    for (const [file, html] of builtPages().filter(([name]) => !/(^|\/)changelog\//.test(name))) {
      const said = await saidOutsideTheStrip(page, html);
      assert.deepEqual(PRODUCTS.filter((name) => said.includes(name.toLowerCase())), [], file);
    }
  }));
