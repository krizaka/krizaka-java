import { changelogRss } from "@krizaka/ui/changelog-page";
import { loadReleases } from "./changelog";
import { getDictionary, type Locale, localizedPath } from "./i18n";
import { SITE_URL } from "./site";

/* A feed reader knows an entry by its guid, and shows it again when that changes. The English page had no prefix until
   krizaka-internal#8134: its entries keep the guid of that time, for good, an address that still leads to them. */
const PAGE_OF_GUIDS: Record<Locale, string> = { en: `${SITE_URL}/changelog/`, fr: `${SITE_URL}${localizedPath("fr", "/changelog")}` };
const guidOf = (address: string) => `<guid isPermaLink="true">${address}#`;

/** The changelog as RSS 2.0, in a language. */
export async function changelogFeed(locale: Locale): Promise<Response> {
  const c = getDictionary(locale).changelog;
  const page = `${SITE_URL}${localizedPath(locale, "/changelog")}`;
  const xml = changelogRss({
    releases: await loadReleases(),
    title: c.feedTitle,
    description: c.feedDescription,
    siteUrl: SITE_URL,
    pageUrl: page,
    feedUrl: `${page}feed.xml`,
    language: c.langTag,
    tagLabel: c.tags,
  });
  return new Response(xml.replaceAll(guidOf(page), guidOf(PAGE_OF_GUIDS[locale])), { headers: { "Content-Type": "application/rss+xml; charset=utf-8" } });
}
