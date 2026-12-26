import { test } from "node:test";
import assert from "node:assert/strict";
import { claimsWithoutVersion, listedVersions } from "../central-claims.mjs";
import { builtFiles } from "./built-site.mjs";

/* The built half of tests/publication.test.mjs (krizaka-internal#8133): every page, text, feed, index and script a visitor can fetch.
   It fails when nothing was built, so it never passes on an empty folder. */
const KINDS = [".html", ".txt", ".xml", ".json", ".js"];
/** Only the changelog may tell the past: what a release published, in the words of that day. */
const PAST = /(^|\/)changelog(\/|\.)/;

const SPOKEN = /\b(?:content|title|alt|aria-label)="([^"]*)"/g;
/** The text of a page with what its attributes say, without the names of its tags and classes. */
const textOf = (file, text) => (file.endsWith(".html") ? text.replaceAll(/<[^>]+>/g, (tag) => ` ${[...tag.matchAll(SPOKEN)].map(([, said]) => said).join(" ")} `) : text).replaceAll(/\s+/g, " ");

test("the built site claims only what Central lists", () => {
  const versions = listedVersions();
  const files = builtFiles(KINDS);
  for (const kind of KINDS) assert.ok(files.some(([file]) => file.endsWith(kind)), `no ${kind} file is built`);
  const found = files.filter(([file]) => !PAST.test(file)).flatMap(([file, text]) => claimsWithoutVersion(textOf(file, text), versions).map((claim) => `${file}: ${claim}`));
  assert.deepEqual(found, [], "a claim with no version Maven Central lists beside it");
  const home = files.find(([file]) => file === "en/index.html")[1];
  assert.match(textOf("en/index.html", home), /BOM on Maven Central \d+\.\d+\.\d+/, "the home does state its version");
});
