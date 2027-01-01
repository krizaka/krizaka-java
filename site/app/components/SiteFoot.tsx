import { org } from "@krizaka/org";
import { ProductLogo } from "@krizaka/ui";
import { SiteFooter } from "@krizaka/ui/site-footer";
import { siteFooterConfig } from "@krizaka/ui/site-footer/config";
import { familyLabels } from "@krizaka/ui/sites";
import { format, getDictionary, localizedPath, type Locale } from "@/lib/i18n";
import { LICENSE, LICENSE_URL, RELEASES_URL, REPOSITORY_URL } from "@/lib/site";
import { publishedBom } from "@/lib/versions";

/** The footer every Krizaka site shares: the family, this site's own links, the legal line of @krizaka/org with the BOM Maven's public
    registry lists. `wide`: on the documentation's width. */
export default function SiteFoot({ locale, wide = false }: Readonly<{ locale: Locale; wide?: boolean }>) {
  const words = getDictionary(locale).footer;
  return (
    <SiteFooter
      current="java"
      variant={wide ? "docs" : "site"}
      version={publishedBom().version}
      labels={familyLabels[locale]}
      config={siteFooterConfig(org, {
        labels: familyLabels[locale],
        mark: ProductLogo,
        version: { href: RELEASES_URL },
        links: {
          label: words.own,
          items: [
            { label: words.source, href: REPOSITORY_URL, external: true },
            { label: format(words.license, { license: LICENSE }), href: LICENSE_URL, external: true },
            { label: words.changelog, href: localizedPath(locale, "/changelog") },
          ],
        },
      })}
    />
  );
}
