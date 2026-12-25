/* The platform the site states, read at build from this repository (scripts/gen-proof.mjs → lib/generated/proof.json): Java and
   Spring Boot, from the parent POM. Never typed in a page or a message. */

import data from "./generated/proof.json";

export interface Proof {
  platform: { java: string; springBoot: string; springBootMinor: string };
}

export const proof = (): Proof => data;
