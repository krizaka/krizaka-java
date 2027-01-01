#!/usr/bin/env node
/* After `next build`, in out/: llms.txt and llms-full.txt (the documentation as plain text for assistants), then what keeps every
   former address answering (tests/former-addresses.json). English had no prefix until krizaka-internal#8134. */
import { copyFileSync, existsSync, mkdirSync, readdirSync, readFileSync, writeFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";
import { format } from "@krizaka/i18n";
import { org } from "@krizaka/org";
import { footerFamily } from "@krizaka/ui/site-footer/config";
import { familyLabels } from "@krizaka/ui/sites";
import { DEFAULT_LOCALE, localizedPath } from "../lib/locale.ts";
import { LICENSE, REPOSITORY_URL, SITE_URL } from "../lib/site.ts";

const root = join(dirname(fileURLToPath(import.meta.url)), "..");
const out = join(root, "out");
const json = (path) => JSON.parse(readFileSync(join(root, path), "utf8"));
const { maven: versions, bom } = json("lib/generated/maven-versions.json");
const { platform } = json("lib/generated/proof.json");
const words = json(`messages/${DEFAULT_LOCALE}.json`);
const addressOf = (path) => `${SITE_URL}${localizedPath(DEFAULT_LOCALE, path)}`;

const frontmatter = (src) => {
  const m = src.match(/^---\n([\s\S]*?)\n---\n/);
  const field = (k) => m?.[1].match(new RegExp(`^${k}:\\s*(.+)$`, "m"))?.[1].trim().replace(/^["']|["']$/g, "") ?? "";
  return { title: field("title"), description: field("description"), body: m ? src.slice(m[0].length) : src };
};
const plain = (body) =>
  body
    .replace(/%(krizaka-[a-z0-9-]+)%/g, (_, id) => versions[id] ?? "")
    .replace(/^<(BuildingBlocksMap|PendingRelease|ComingSoon)\b[^>]*\/>\s*$/gm, "")
    .replace(/\]\((\/[^)]*)\)/g, (_, href) => `](${addressOf(href)})`)
    .replace(/\n{3,}/g, "\n\n")
    .trim();

const dir = join(root, "content/docs");
const order = JSON.parse(readFileSync(join(dir, "meta.json"), "utf8")).pages.filter((p) => !p.startsWith("---"));
const guides = order.map((slug) => {
  const { title, description, body } = frontmatter(readFileSync(join(dir, `${slug}.mdx`), "utf8"));
  return { title, description, url: addressOf(`/${slug}`), text: plain(body) };
});
const known = new Set(readdirSync(dir).filter((f) => /^[a-z-]+\.mdx$/.test(f)).map((f) => f.replace(".mdx", "")));
const missing = [...known].filter((s) => !order.includes(s));
if (missing.length) throw new Error(`postbuild: content/docs/meta.json does not list ${missing.join(", ")}`);

/* What the home says, in its words, with what the build read. */
const { site, home, changelog } = words;
const promise = `${home.hero.promise} ${home.hero.result}`;
const state = `${home.hero.stage} ${format(home.hero.release, { version: bom.version })}`;
const head = `# ${site.name}\n\n> ${promise} ${home.hero.lead} ${state} Java ${platform.java}, Spring Boot ${platform.springBootMinor}, ${LICENSE}. ${site.project}. The same pages in French are under ${SITE_URL}${localizedPath("fr", "/")}.\n`;
const pages = [
  { title: site.name, url: addressOf("/"), description: promise },
  ...guides,
  { title: changelog.metaTitle, url: addressOf("/changelog"), description: changelog.metaDescription },
];
/* The family by name and public address, and nothing more: no page of this site describes a product. */
const family = `## The Krizaka family\n\n${footerFamily(org.family, familyLabels.en).members.map((member) => `- [${member.name}](${member.href})`).join("\n")}\n\n## Source\n\n- [Repository](${REPOSITORY_URL})\n- [Sitemap](${SITE_URL}/sitemap.xml)\n`;
writeFileSync(join(out, "llms.txt"), `${head}\n## Pages\n\n${pages.map((p) => `- [${p.title}](${p.url}): ${p.description}`).join("\n")}\n\n${family}`);
writeFileSync(join(out, "llms-full.txt"), `${head}\n${guides.map((p) => `\n---\n\n# ${p.title}\n\nURL: ${p.url}\n\n${p.text}`).join("\n")}\n\n---\n\n${family}`);
console.log(`postbuild: llms.txt (${pages.length} pages), llms-full.txt (${guides.length} guides)`);

/* A static host answers no 301, so a former page is a small one that leads to the new address: at once with JavaScript (the query and the
   anchor are kept), by `meta refresh` without it, by a plain link in the last resort. Its canonical is the new page and it says no `noindex`: a
   search engine passes the rank of the old address on (krizaka-internal#8140). */
const redirectTo = (path) => `<!doctype html>
<html lang="${DEFAULT_LOCALE}">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>${site.name}</title>
<link rel="canonical" href="${SITE_URL}${path}">
<script>location.replace("${path}" + location.search + location.hash)</script>
<meta http-equiv="refresh" content="0; url=${path}">
</head>
<body><p><a href="${path}">${site.name}</a></p></body>
</html>
`;

/** The place in out/ of a former address, free, once what it leads to is there. */
function placeOf(former, target) {
  const place = join(out, former);
  if (!existsSync(join(out, target))) throw new Error(`postbuild: ${former} leads to ${target}, which is not built`);
  if (existsSync(place)) throw new Error(`postbuild: ${former} is a page of the site again: take it out of tests/former-addresses.json`);
  mkdirSync(dirname(place), { recursive: true });
  return place;
}

const former = json("tests/former-addresses.json");
for (const path of former.pages) {
  const target = localizedPath(DEFAULT_LOCALE, path);
  writeFileSync(placeOf(`${path}index.html`, `${target}index.html`), redirectTo(target));
}
/* A file cannot redirect: the former address keeps a copy. */
for (const [path, target] of Object.entries(former.files)) copyFileSync(join(out, target), placeOf(path, target));
console.log(`postbuild: ${former.pages.length} former pages lead to their new address, ${Object.keys(former.files).length} former files are kept`);
