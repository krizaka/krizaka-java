/* The share image of a language: the official mark, the site's name, the hero's sentence and the address, in the light theme of the
   register. Drawn at build by next/og from the ttf files of @krizaka/fonts (SIL OFL 1.1), the families of the page. Elements without
   JSX: the tests read this file with Node's type stripping. */
import { readFileSync } from "node:fs";
import { join } from "node:path";
import { appearance } from "@krizaka/tokens";
import { ImageResponse } from "next/og.js";
import { createElement, type CSSProperties, type ReactNode } from "react";
import { SITE_URL } from "./site.ts";

export const SHARE_SIZE = { width: 1200, height: 630 };

/** The build and the tests run in site/. */
const bytesOf = (...path: string[]) => readFileSync(join(process.cwd(), ...path));
const face = (file: string) => bytesOf("node_modules", "@krizaka", "fonts", "files", "native", file);
/** The official mark for a light ground, for an `<img>`. */
export const markSource = () => `data:image/svg+xml;base64,${bytesOf("public", "marks", "krizaka-light.svg").toString("base64")}`;

/** The colours of the light theme, for what no stylesheet reaches: an image, the manifest. */
export function lightColours() {
  const preview = appearance.themes.find((theme) => theme.id === "light")?.preview;
  if (!preview) throw new Error("@krizaka/tokens gives no light theme");
  return preview;
}

const box = (style: CSSProperties, ...children: ReactNode[]) => createElement("div", { style: { display: "flex", ...style } }, ...children);

/** `sentence`: the hero's, one entry per line of the hero. */
export function shareCard(name: string, sentence: readonly string[]) {
  const colours = lightColours();
  return box(
    { width: "100%", height: "100%", flexDirection: "column", justifyContent: "space-between", padding: "72px 80px", background: colours.surface0, color: colours.text },
    box(
      { alignItems: "center", fontFamily: "Plus Jakarta Sans", fontWeight: 600, fontSize: 40 },
      // The drawing leaves an empty side in its square: pulled out, the quill starts on the edge of the text.
      createElement("img", { src: markSource(), width: 88, height: 88, alt: "", style: { marginLeft: -26, marginRight: 4 } }),
      name,
    ),
    box(
      { flexDirection: "column", fontFamily: "Plus Jakarta Sans", fontWeight: 700, fontSize: 84, lineHeight: 1.12 },
      ...sentence.map((line) => box({}, line)),
    ),
    box({ fontFamily: "Atkinson Hyperlegible Next", fontWeight: 400, fontSize: 32, color: colours.muted }, new URL(SITE_URL).host),
  );
}

export function shareImage(name: string, sentence: readonly string[]): ImageResponse {
  return new ImageResponse(shareCard(name, sentence), {
    ...SHARE_SIZE,
    fonts: [
      { name: "Plus Jakarta Sans", data: face("PlusJakartaSans-SemiBold.ttf"), weight: 600, style: "normal" },
      { name: "Plus Jakarta Sans", data: face("PlusJakartaSans-Bold.ttf"), weight: 700, style: "normal" },
      { name: "Atkinson Hyperlegible Next", data: face("AtkinsonHyperlegibleNext-Regular.ttf"), weight: 400, style: "normal" },
    ],
  });
}
