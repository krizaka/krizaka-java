import { test } from "node:test";
import assert from "node:assert/strict";
import { existsSync, readFileSync } from "node:fs";
import { FAMILIES, FAMILY_IDS } from "../lib/families.ts";
import { homeContent } from "../lib/home.ts";

/* The home (app/en/page.tsx, app/fr/page.tsx): what it states is read from the POMs, Maven Central and the repositories —
   never typed — and every word is a message in both languages. */
const read = (p) => readFileSync(new URL(`../${p}`, import.meta.url), "utf8");
const json = (p) => JSON.parse(read(p));
const en = json("messages/en.json");
const fr = json("messages/fr.json");
const model = json("lib/generated/building-blocks.json");
const central = json("lib/generated/maven-versions.json").maven;
const ids = new Set(model.modules.map((m) => m.id));

const sources = (published = central) => ({ bom: json("lib/generated/maven-versions.json").bom, published, artifacts: ids, repositoryVersion: "9.9.9", platform: { java: "21", springBootMinor: "4.0" }, license: "Apache-2.0" });

test("every family names artifacts of the POMs; one that was never published states no version", () => {
  for (const id of FAMILY_IDS) for (const artifact of [FAMILIES[id].module, FAMILIES[id].starter].filter(Boolean)) assert.ok(ids.has(artifact), `${id}: ${artifact} is not an artifact of the POMs`);
  assert.deepEqual(homeContent(en.home, sources({ "krizaka-web": "1.2.3" })).modules.rows.map((row) => row.version), FAMILY_IDS.map((id) => (id === "web" ? "1.2.3" : null)));
  assert.throws(() => homeContent(en.home, { ...sources(), artifacts: new Set(["krizaka-web"]) }), /not an artifact of the POMs/);
});

test("a starter's module is the one the family says (the model's compile relation)", () => {
  for (const id of FAMILY_IDS.filter((i) => FAMILIES[i].starter)) {
    const { starter, module } = FAMILIES[id];
    assert.ok(model.dependencies.some((d) => d.from === starter && d.to === module && d.kind === "compile"), `${id}: ${starter} does not pull ${module}`);
  }
});

test("every family has its words in both languages: a hook of 90 characters at most, a guide that exists", () => {
  const guides = new Set(readdirGuides());
  for (const id of FAMILY_IDS) {
    for (const [lang, dict] of [["en", en], ["fr", fr]]) {
      const hook = dict.home.families.hooks[id];
      assert.ok(hook, `${lang}: home.families.hooks.${id}`);
      assert.ok(hook.length <= 90, `${lang}: the hook of ${id} has ${hook.length} characters`);
    }
    assert.ok(guides.has(FAMILIES[id].guide.slice(1)), `${id}: the guide ${FAMILIES[id].guide} does not exist`);
  }
});

test("no version, count or platform is typed in the home's messages or components", () => {
  const messages = JSON.stringify([en.home, fr.home]);
  assert.doesNotMatch(messages, /\b\d+\.\d+\.\d+\b/, "a version in a message");
  assert.doesNotMatch(messages, /Java 21|Spring Boot 4/, "the platform in a message: it comes from the parent POM");
  const code = ["app/components/Home.tsx", "app/components/ModuleRows.tsx", "lib/home.ts", "app/components/ProjectGenerator.tsx", "app/components/StartProject.tsx", "lib/project.ts"].map(read).join("\n");
  assert.doesNotMatch(code, /["'`>]\s*\d+\.\d+\.\d+/, "a version in a component");
});

/* Two sentences of the validated board were not true (krizaka-internal#8133): they say what the POMs hold. */
test("the home says of the BOM and of the starters what the POMs hold", () => {
  const thirdParties = [...read("../krizaka-bom/pom.xml").matchAll(/<groupId>([^<]+)<\/groupId>/g)].map(([, group]) => group).filter((group) => group !== "com.krizaka");
  assert.deepEqual(thirdParties, ["org.jspecify"], "the BOM manages one third-party entry, and none of Spring");
  assert.ok(en.home.pillars.bom.endsWith(" It never pins a Spring version you did not choose."), en.home.pillars.bom);
  assert.ok(fr.home.pillars.bom.endsWith(" Il n’impose jamais une version de Spring que vous n’avez pas choisie."), fr.home.pillars.bom);
  assert.doesNotMatch(en.home.pillars.bom + fr.home.pillars.bom, /third-party|tierce/);

  assert.deepEqual(FAMILY_IDS.filter((id) => FAMILIES[id].starter === null), ["testing"], "one family has no starter");
  assert.ok(en.home.families.lead.startsWith("Six families, each a library module, with its starter when it needs one. "), en.home.families.lead);
  assert.ok(fr.home.families.lead.startsWith("Six familles\u00a0: chacune est un module de bibliothèque, avec son starter quand il en faut un. "), fr.home.families.lead);
});

test("the home is the root of each language, and the former root article is /start", () => {
  assert.ok(existsSync(new URL("../app/en/page.tsx", import.meta.url)) && existsSync(new URL("../app/fr/page.tsx", import.meta.url)));
  assert.ok(existsSync(new URL("../content/docs/start.mdx", import.meta.url)) && existsSync(new URL("../content/docs/start.fr.mdx", import.meta.url)));
  assert.ok(!existsSync(new URL("../content/docs/index.mdx", import.meta.url)), "the docs have no index any more");
});

test("the sitemap lists the home and the former root article, in both languages", () => {
  const sitemap = read("app/sitemap.ts");
  assert.match(sitemap, /HOME = "\/"/);
  assert.match(sitemap, /LOCALES/);
});

function readdirGuides() {
  return JSON.parse(read("content/docs/meta.json")).pages.filter((p) => !p.startsWith("---"));
}
