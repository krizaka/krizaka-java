import { test } from "node:test";
import assert from "node:assert/strict";
import { createHash } from "node:crypto";
import { readdirSync, readFileSync } from "node:fs";
import { SHARE_SIZE, shareCard, shareImage } from "../lib/share.ts";

const read = (path) => readFileSync(new URL(`../${path}`, import.meta.url));
const words = (locale) => JSON.parse(read(`messages/${locale}.json`));

/** Every text of an element tree, in order. */
const textsOf = (node) => {
  if (typeof node === "string") return [node];
  if (Array.isArray(node)) return node.flatMap(textsOf);
  return node?.props ? textsOf(node.props.children) : [];
};
const sizeOf = (png) => ({ width: png.readUInt32BE(16), height: png.readUInt32BE(20) });

test("the share image says the promise in each language", async () => {
  const images = [];
  for (const locale of ["en", "fr"]) {
    const { site, home } = words(locale);
    const sentence = [home.hero.promise, home.hero.result];
    assert.deepEqual(textsOf(shareCard(site.name, sentence)), ["Krizaka Java", ...sentence, "java.krizaka.com"]);
    const png = Buffer.from(await shareImage(site.name, sentence).arrayBuffer());
    assert.equal(png.subarray(1, 4).toString(), "PNG");
    assert.deepEqual(sizeOf(png), SHARE_SIZE);
    images.push(png);
    // The route of the language gives its own words to the card.
    assert.match(read(`app/${locale}/share.png/route.ts`).toString(), new RegExp(`shareOf\\("${locale}"\\)`));
  }
  assert.notDeepEqual(images[0], images[1], "one image per language");
});

/* The Krizaka mark (krizaka-ui#1201) at the tag @krizaka/ui@5.12.0, packages/ui/src/marks/official/. */
const OFFICIAL = {
  "krizaka-light.svg": "",
  "krizaka-small-dark.svg": "",
  "krizaka-small-light.svg": "",
};
/** What scripts/draw-icons.mjs drew from krizaka-light.svg. */
const DRAWN = {
  "krizaka-180.png": "",
  "krizaka-192.png": "",
  "krizaka-512.png": "",
};

test("the icons are the official drawings", () => {
  assert.deepEqual(readdirSync(new URL("../public/marks/", import.meta.url)).sort(), [...Object.keys(OFFICIAL), ...Object.keys(DRAWN)].sort());
  for (const [file, sha256] of Object.entries({ ...OFFICIAL, ...DRAWN })) assert.equal(createHash("sha256").update(read(`public/marks/${file}`)).digest("hex"), sha256, file);
  for (const file of Object.keys(DRAWN)) {
    const side = Number(/\d+/.exec(file)[0]);
    assert.deepEqual(sizeOf(read(`public/marks/${file}`)), { width: side, height: side }, file);
  }
});
