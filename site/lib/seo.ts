/* Canonical URLs, alternates, Open Graph and JSON-LD of a page. Every page is canonical to itself in its own language and
   names the other one (hreflang); the English one is also x-default. */

import type { Metadata } from "next";
import { DEFAULT_LOCALE, getDictionary, localizedPath, LOCALES, type Locale } from "./i18n";
import { SHARE_SIZE, shareImage } from "./share";
import { KRIZAKA_URL, REPOSITORY_URL, SITE_URL } from "./site";
import { proof } from "./proof";
import { repositoryVersion } from "./model";

/** The Krizaka Organization, defined by www.krizaka.com: every JSON-LD node of the family points back to it. */
export const ORG_ID = `${KRIZAKA_URL}/#organization`;
const ORG = { "@type": "Organization", "@id": ORG_ID, name: "Krizaka", url: KRIZAKA_URL };

/** The hero's sentence, one entry per line of the hero: the title of the home and the words of the share image. */
const sentenceOf = (locale: Locale) => {
  const { promise, result } = getDictionary(locale).home.hero;
  return [promise, result];
};
/** The share image of a language (app/<locale>/share.png/route.ts). */
export const shareOf = (locale: Locale) => shareImage(getDictionary(locale).site.name, sentenceOf(locale));

const SCHEMES = ["light", "dark"] as const;
/** The official Krizaka mark (public/marks/): the small drawing in the tab, by the system's theme, and the PNG files drawn from the
    large one (scripts/draw-icons.mjs) for Apple and the manifest. */
export const ICONS = {
  tab: SCHEMES.map((scheme) => ({ url: `/marks/krizaka-small-${scheme}.svg`, type: "image/svg+xml", media: `(prefers-color-scheme: ${scheme})` })),
  apple: { url: "/marks/krizaka-180.png", sizes: "180x180", type: "image/png" },
  app: [192, 512].map((side) => ({ src: `/marks/krizaka-${side}.png`, sizes: `${side}x${side}`, type: "image/png" })),
};
/** The icons in the head of every page, the 404 included. */
export const PAGE_ICONS: Metadata["icons"] = { icon: ICONS.tab, apple: ICONS.apple };

export const absoluteUrl = (locale: Locale, path: string) => `${SITE_URL}${localizedPath(locale, path)}`;

/** The addresses of a page a search engine is told of, by language. */
export const alternatesOf = (path: string) => ({ ...Object.fromEntries(LOCALES.map((locale) => [locale, absoluteUrl(locale, path)])), "x-default": absoluteUrl(DEFAULT_LOCALE, path) });

export const pagePath = (slugs: string[]) => (slugs.length ? `/${slugs.join("/")}` : "/");

export function pageMetadata(locale: Locale, path: string, title: string, description: string): Metadata {
  const t = getDictionary(locale);
  const fullTitle = path === "/" ? title : `${title} — ${t.site.name}`;
  const url = absoluteUrl(locale, path);
  const image = { url: absoluteUrl(locale, "/") + "share.png", ...SHARE_SIZE, alt: `${t.site.name}. ${sentenceOf(locale).join(" ")}` };
  return {
    title: { absolute: fullTitle },
    description,
    metadataBase: new URL(SITE_URL),
    alternates: {
      canonical: url,
      languages: alternatesOf(path),
    },
    openGraph: {
      type: path === "/" ? "website" : "article",
      siteName: t.site.name,
      title: fullTitle,
      description,
      url,
      locale: locale === "en" ? "en_US" : "fr_CA",
      alternateLocale: locale === "en" ? "fr_CA" : "en_US",
      images: [image],
    },
    twitter: { card: "summary_large_image", title: fullTitle, description, images: [image.url] },
    icons: PAGE_ICONS,
  };
}

export function articleJsonLd(locale: Locale, path: string, title: string, description: string) {
  const t = getDictionary(locale);
  const url = absoluteUrl(locale, path);
  const crumbs = [{ name: t.site.name, url: absoluteUrl(locale, "/") }, ...(path === "/" ? [] : [{ name: title, url }])];
  return [
    {
      "@context": "https://schema.org",
      "@type": "BreadcrumbList",
      itemListElement: crumbs.map((c, i) => ({ "@type": "ListItem", position: i + 1, name: c.name, item: c.url })),
    },
    {
      "@context": "https://schema.org",
      "@type": "TechArticle",
      headline: title,
      description,
      url,
      inLanguage: locale,
      isPartOf: { "@id": `${SITE_URL}/#website` },
      author: { "@id": ORG_ID },
      publisher: ORG,
    },
  ];
}

/** What the home is called everywhere a machine reads it: its hero's sentence and lead. */
const homeWords = (locale: Locale) => ({ title: sentenceOf(locale).join(" "), description: getDictionary(locale).home.hero.lead });

/** The home's metadata: its hero's words, canonical to itself, hreflang to the other language. */
export function homeMetadata(locale: Locale): Metadata {
  const { title, description } = homeWords(locale);
  return pageMetadata(locale, "/", title, description);
}

/** The home's JSON-LD: the WebPage in its language, the WebSite and the source code it documents (Krizaka Java, at the
    version the repository declares), all published by the Krizaka Organization. */
export function homeJsonLd(locale: Locale) {
  const { title, description } = homeWords(locale);
  return [
    {
      "@context": "https://schema.org",
      "@type": "WebPage",
      "@id": `${absoluteUrl(locale, "/")}#webpage`,
      url: absoluteUrl(locale, "/"),
      name: title,
      description,
      inLanguage: locale,
      isPartOf: { "@id": `${SITE_URL}/#website` },
      about: { "@id": `${SITE_URL}/#source` },
      publisher: ORG,
    },
    ...siteJsonLd(locale),
  ];
}

/** The home: the WebSite and the source code it documents (Krizaka Java), both published by the Krizaka Organization.
    Each is one thing in both languages: one `@id`, one address, the one of the default language.
    No SearchAction: the search is a dialog (⌘K) over a static index, there is no search URL to declare. */
function siteJsonLd(locale: Locale) {
  const t = getDictionary(locale);
  return [
    {
      "@context": "https://schema.org",
      "@type": "WebSite",
      "@id": `${SITE_URL}/#website`,
      url: absoluteUrl(DEFAULT_LOCALE, "/"),
      name: t.site.name,
      inLanguage: LOCALES,
      publisher: ORG,
    },
    {
      "@context": "https://schema.org",
      "@type": "SoftwareSourceCode",
      "@id": `${SITE_URL}/#source`,
      name: t.site.name,
      url: absoluteUrl(DEFAULT_LOCALE, "/"),
      description: t.site.description,
      codeRepository: REPOSITORY_URL,
      programmingLanguage: "Java",
      version: repositoryVersion("krizaka-bom"),
      runtimePlatform: `Java ${proof().platform.java}, Spring Boot ${proof().platform.springBootMinor}`,
      license: "https://www.apache.org/licenses/LICENSE-2.0",
      isAccessibleForFree: true,
      publisher: ORG,
      isPartOf: { "@id": `${SITE_URL}/#website` },
    },
  ];
}
