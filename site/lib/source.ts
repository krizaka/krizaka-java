/* The documentation: one Fumadocs collection (content/docs), `page.mdx` in English and `page.fr.mdx` in French,
   each at the address of its language (lib/locale.ts). */

import { loader } from "fumadocs-core/source";
import { docs } from "@/.source/server";
import { DEFAULT_LOCALE, LOCALES, type Locale } from "./i18n";

export const source = loader({
  baseUrl: "/",
  source: docs.toFumadocsSource(),
  i18n: { languages: [...LOCALES], defaultLanguage: DEFAULT_LOCALE, parser: "dot" },
});

export const pagesOf = (locale: Locale) => source.getPages(locale);
export const treeOf = (locale: Locale) => source.getPageTree(locale);

/** The guides as the documentation groups them (content/docs/meta.json): what the search lists before a word is typed. The guides
    before the first group title have none. */
export interface GuideGroup {
  title: string | null;
  guides: { title: string; url: string }[];
}

export function guideGroups(locale: Locale): GuideGroup[] {
  const groups: GuideGroup[] = [{ title: null, guides: [] }];
  for (const node of treeOf(locale).children) {
    if (node.type === "separator") groups.push({ title: String(node.name), guides: [] });
    if (node.type === "page") groups.at(-1)?.guides.push({ title: String(node.name), url: node.url });
  }
  return groups.filter((group) => group.guides.length > 0);
}
