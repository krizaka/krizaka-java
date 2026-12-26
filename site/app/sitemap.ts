import type { MetadataRoute } from "next";
import { LOCALES } from "@/lib/i18n";
import { absoluteUrl, alternatesOf, pagePath } from "@/lib/seo";
import { source } from "@/lib/source";

const HOME = "/";
const CHANGELOG = "/changelog";

export const dynamic = "force-static";

/* The home, every page of the documentation and the changelog, in both languages, each naming the other and the default (hreflang), dated by the
   build. The redirects of the former addresses (scripts/postbuild.mjs) are not pages: they are not here. */
export default function sitemap(): MetadataRoute.Sitemap {
  const lastModified = new Date();
  const paths = [HOME, ...source.getPages("en").map((page) => pagePath(page.slugs)), CHANGELOG];
  return paths.flatMap((path) => {
    const alternates = { languages: alternatesOf(path) };
    return LOCALES.map((locale) => ({ url: absoluteUrl(locale, path), lastModified, alternates }));
  });
}
