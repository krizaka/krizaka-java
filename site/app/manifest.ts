import type { MetadataRoute } from "next";
import { DEFAULT_LOCALE, getDictionary, localizedPath } from "@/lib/i18n";
import { ICONS } from "@/lib/seo";
import { lightColours } from "@/lib/share";

export const dynamic = "force-static";

export default function manifest(): MetadataRoute.Manifest {
  const { name } = getDictionary(DEFAULT_LOCALE).site;
  const { surface0 } = lightColours();
  return {
    name,
    short_name: name,
    start_url: localizedPath(DEFAULT_LOCALE, "/"),
    display: "standalone",
    background_color: surface0,
    theme_color: surface0,
    icons: ICONS.app,
  };
}
