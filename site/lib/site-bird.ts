/* The bird of this site, read from the organisation's JSON (sites[java].mascot): never typed here, never another site's. */

import org from "@krizaka/org/org.json";

import type { MascotBird } from "@krizaka/ui/mascots";

export function siteBird(): MascotBird {
  const site = org.sites.find((s) => s.id === "java");
  if (!site?.mascot) throw new Error("site-bird: @krizaka/org has no mascot for the java site");
  return site.mascot.bird as MascotBird;
}
