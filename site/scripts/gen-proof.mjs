#!/usr/bin/env node
/* The platform the site states: Java and Spring Boot, read from this repository's parent POM — never typed in a page, never read
   from another repository. Writes the git-ignored lib/generated/proof.json. A POM that does not say them stops the build.
   Usage: node scripts/gen-proof.mjs */

import { mkdirSync, readFileSync, writeFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const SITE = join(dirname(fileURLToPath(import.meta.url)), "..");

/** Java and Spring Boot, from the parent POM's properties. */
export function platformOf(pom) {
  const java = pom.match(/<java\.version>([^<]+)<\/java\.version>/)?.[1].trim();
  const springBoot = pom.match(/<spring-boot\.version>([^<]+)<\/spring-boot\.version>/)?.[1].trim();
  if (!java) throw new Error("gen-proof: the parent POM has no java.version");
  if (!springBoot) throw new Error("gen-proof: the parent POM has no spring-boot.version");
  return { java, springBoot, springBootMinor: springBoot.split(".").slice(0, 2).join(".") };
}

/** Reads the parent POM of `repository` (this checkout) and writes `out`. */
export function generate({ repository = join(SITE, ".."), out = join(SITE, "lib", "generated", "proof.json") } = {}) {
  const proof = { platform: platformOf(readFileSync(join(repository, "krizaka-parent", "pom.xml"), "utf8")) };
  mkdirSync(dirname(out), { recursive: true });
  writeFileSync(out, `${JSON.stringify(proof, null, 2)}\n`);
  return proof;
}

if (process.argv[1] === fileURLToPath(import.meta.url)) {
  const { platform } = generate();
  console.log(`gen-proof: Java ${platform.java}, Spring Boot ${platform.springBoot}`);
}
