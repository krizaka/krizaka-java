/* A sentence that names Maven Central gives a version Maven Central lists (krizaka-internal#8133): the rule, shared by the check of
   the sources (publication.test.mjs) and the one of the built site (built/publication.test.mjs). */
import { readFileSync } from "node:fs";

export const CLAIM = /maven\s+central/gi;

/** Every version Maven Central listed at the last `npm run gen`. */
export function listedVersions() {
  const { maven, bom } = JSON.parse(readFileSync(new URL("../lib/generated/maven-versions.json", import.meta.url), "utf8"));
  return new Set([bom.version, ...Object.values(maven)]);
}

/** How far from the claim, in characters of text, its version may stand: the header of a table names Central for the rows under it. */
const REACH = 600;

/** The claims of a text with no listed version beside them, each with the words around it. */
export function claimsWithoutVersion(text, versions) {
  return [...text.matchAll(CLAIM)]
    .filter(({ index }) => {
      const beside = text.slice(Math.max(0, index - REACH), index + REACH);
      return ![...beside.matchAll(/\b\d+\.\d+\.\d+\b/g)].some(([version]) => versions.has(version));
    })
    .map(({ index }) => text.slice(Math.max(0, index - 40), index + 40));
}
