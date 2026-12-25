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
  "krizaka-light.svg": "ae5cc82a6053c9dc1dac1689163369c4807aedc72e96348f4a38dd1da0be9362",
  "krizaka-small-dark.svg": "704088d38cbeb12724e9463bf3fa0c7d5fa5922a24e1374359f8ef2f30163af3",
  "krizaka-small-light.svg": "37fb5b1a6b2ff1cd5bbd0bd23e119079617c7425fffc2c94ff5d2d7caf5ebee0",
};
/** What scripts/draw-icons.mjs drew from krizaka-light.svg. */
const DRAWN = {
  "krizaka-180.png": "2f47caf324208dea7beb012997ce4a2e7cff6e551f56fc029432e2ae439c1a8c",
  "krizaka-192.png": "f0cfa286ca87e78524e2fd6b0e98dc5842c034fa7ebd23f355eeeae1edc2c73e",
  "krizaka-512.png": "82723ec4ee1d478a6c420427915332a49949cc113c6d19726166045f70b2e2c7",
};

test("the icons are the official drawings", () => {
  assert.deepEqual(readdirSync(new URL("../public/marks/", import.meta.url)).sort(), [...Object.keys(OFFICIAL), ...Object.keys(DRAWN)].sort());
  for (const [file, sha256] of Object.entries({ ...OFFICIAL, ...DRAWN })) assert.equal(createHash("sha256").update(read(`public/marks/${file}`)).digest("hex"), sha256, file);
  for (const file of Object.keys(DRAWN)) {
    const side = Number(/\d+/.exec(file)[0]);
    assert.deepEqual(sizeOf(read(`public/marks/${file}`)), { width: side, height: side }, file);
  }
});
