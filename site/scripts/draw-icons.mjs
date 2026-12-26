#!/usr/bin/env node
/* Draws the PNG files of public/marks/ from the official krizaka-light.svg, for what reads no SVG: Apple's home screen and the
   manifest. The mark stands on the light ground, since both show a transparent image on a ground of their own. Run it by hand when
   the official drawing changes, then write the new hashes in tests/share.test.mjs. Usage, in site/: node scripts/draw-icons.mjs */
import { writeFileSync } from "node:fs";
import { ImageResponse } from "next/og.js";
import { createElement } from "react";
import { lightColours, markSource } from "../lib/share.ts";

const SIDES = [180, 192, 512];
/** The part of the side the mark takes: Android may cut a circle out of the square. */
const MARK = 0.78;

for (const side of SIDES) {
  const mark = createElement("img", { src: markSource(), width: side * MARK, height: side * MARK, alt: "" });
  const ground = createElement("div", { style: { display: "flex", width: "100%", height: "100%", alignItems: "center", justifyContent: "center", background: lightColours().surface0 } }, mark);
  const image = new ImageResponse(ground, { width: side, height: side });
  writeFileSync(`public/marks/krizaka-${side}.png`, Buffer.from(await image.arrayBuffer()));
}
