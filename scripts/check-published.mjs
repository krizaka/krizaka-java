#!/usr/bin/env node
// Guard (ADR-021): a release is « released » only when every module is in our Maven repository (krizaka-internal#3345).
//
// release-please tags the release as soon as its pull request merges; the publication runs after it and can stop (a version
// whose upload stopped halfway is never announced: the next patch version replaces it). This script reads the reactor (root
// pom.xml, <module> recursively), drops the modules that do not ship (maven.deploy.skip=true) and asks the repository, without
// a key, for each artifact's versions. Any module missing the version: exit 1 and the list.
//
//   node scripts/check-published.mjs <vX.Y.Z>
//
// The repository's address is the one this build reads (.mvn/settings.xml). No published POM carries it.
import { existsSync, readFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const GROUP_FOLDER = "com/krizaka";
const TIMEOUT_MS = 30_000;

const tag = (re, xml) => re.exec(xml)?.[1]?.trim();

/** The XML without its comments, cut with indexOf (an unterminated comment drops the rest of the file). */
function withoutComments(xml) {
  let out = "";
  let at = 0;
  for (let open = xml.indexOf("<!--"); open !== -1; open = xml.indexOf("<!--", at)) {
    out += xml.slice(at, open);
    const close = xml.indexOf("-->", open + 4);
    if (close === -1) return out;
    at = close + 3;
  }
  return out + xml.slice(at);
}

/** [{ artifactId, dir }] of the modules that ship: the reactor walked from `root`, minus maven.deploy.skip=true. */
export function publishable(root, read = (p) => readFileSync(p, "utf8"), exists = existsSync) {
  const out = [];
  // A module inherits the skip only from the POM it names as its <parent> (the reactor root is not the parent of krizaka-parent).
  const walk = (dir, from) => {
    const file = join(dir, "pom.xml");
    if (!exists(file)) return;
    const xml = withoutComments(read(file));
    const own = tag(/<maven\.deploy\.skip>([^<]+)<\/maven\.deploy\.skip>/, xml);
    const parent = tag(/<parent>[\s\S]*?<artifactId>([^<]+)<\/artifactId>/, xml);
    const skip = own === undefined ? from?.artifactId === parent && from.skip : own === "true";
    const artifactId = tag(/<artifactId>([^<]+)<\/artifactId>/, xml.replace(/<parent>[\s\S]*?<\/parent>/, ""));
    if (!skip && artifactId) out.push({ artifactId, dir });
    for (const [, m] of xml.matchAll(/<module>([^<]+)<\/module>/g)) walk(join(dir, m.trim()), { artifactId, skip });
  };
  walk(root, undefined);
  return out;
}

/** The artifacts whose versions do not include `version`: [{ artifactId, why }]. */
export async function missing(artifacts, version, versionsOf) {
  const gaps = [];
  for (const { artifactId } of artifacts) {
    const versions = await versionsOf(artifactId);
    if (versions === null) gaps.push({ artifactId, why: "never published" });
    else if (!versions.includes(version)) gaps.push({ artifactId, why: `versions: ${versions.slice(-3).join(", ") || "none"}` });
  }
  return gaps;
}

/** The versions a Maven repository's maven-metadata.xml lists (empty when none). */
export function versionsFromMetadata(xml) {
  return [...xml.matchAll(/<version>([^<]+)<\/version>/g)].map((m) => m[1].trim());
}

/** The address of our repository, from the Maven settings of this build. */
export function repositoryUrl(settings) {
  const url = tag(/<id>krizaka-artifacts<\/id>\s*<url>([^<]+)<\/url>/, withoutComments(settings));
  if (!url) throw new Error(".mvn/settings.xml declares no repository krizaka-artifacts");
  return url;
}

/** Reads an artifact's versions in the repository at `url`; null when it has none (the store answers 403 for a missing file). */
export function versionsIn(url, get = fetch) {
  return async (artifactId) => {
    const answer = await get(`${url}${GROUP_FOLDER}/${artifactId}/maven-metadata.xml`, { cache: "no-store", signal: AbortSignal.timeout(TIMEOUT_MS) });
    if (answer.status === 403 || answer.status === 404) return null;
    if (!answer.ok) throw new Error(`${artifactId}: HTTP ${answer.status}`);
    return versionsFromMetadata(await answer.text());
  };
}

/** The lines to print and the exit code for the release `version`. */
export async function report(artifacts, version, versionsOf) {
  const gaps = await missing(artifacts, version, versionsOf);
  if (gaps.length === 0) return { code: 0, lines: [`v${version}: ${artifacts.length} modules are in our Maven repository`] };
  const lines = gaps.map(({ artifactId, why }) => `  - ${artifactId} (${why})`);
  return { code: 1, lines: [`v${version} is NOT published: ${gaps.length} of ${artifacts.length} modules missing`, ...lines] };
}

async function main(argv) {
  const version = argv.find((a) => /^v?\d+\.\d+\.\d+$/.test(a))?.replace(/^v/, "");
  if (!version) { console.error("usage: check-published.mjs <vX.Y.Z>"); return 2; }
  const root = join(dirname(fileURLToPath(import.meta.url)), "..");
  const url = repositoryUrl(readFileSync(join(root, ".mvn/settings.xml"), "utf8"));
  const { code, lines } = await report(publishable(root), version, versionsIn(url));
  (code === 0 ? console.log : console.error)(lines.join("\n"));
  return code;
}

if (process.argv[1] === fileURLToPath(import.meta.url)) process.exit(await main(process.argv.slice(2)));
