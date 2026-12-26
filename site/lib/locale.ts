/* The languages of the site and the addresses in each: both have a prefix, /en/ and /fr/. The one place that knows it: the bar, the
   guides' links, the metadata, the sitemap and scripts/postbuild.mjs read it here. No catalogue, so a client component reads an
   address without carrying the words of every page. */

export type Locale = "en" | "fr";
export const LOCALES: readonly Locale[] = ["en", "fr"];
/** The language of the addresses that had no prefix, of an unknown address outside both, and what a search engine shows a reader of
    neither (`x-default`). */
export const DEFAULT_LOCALE: Locale = "en";

/** The address of a page in a language. `path` starts with "/" (the home is "/") and keeps its anchor: `/web#cors` is `/en/web/#cors`. */
export function localizedPath(locale: Locale, path: string): string {
  const [page = "", anchor] = path.split("#");
  return `/${locale}${page.replace(/\/$/, "")}/${anchor ? `#${anchor}` : ""}`;
}

/** The language of an address, and the address without its prefix. */
export function splitLocale(pathname: string): { locale: Locale; path: string } {
  const locale = LOCALES.find((one) => `${pathname}/`.startsWith(`/${one}/`));
  return locale ? { locale, path: pathname.slice(locale.length + 1) || "/" } : { locale: DEFAULT_LOCALE, path: pathname || "/" };
}
