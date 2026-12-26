import { shareOf } from "@/lib/seo";

/* The share image of every page in this language, a file written at build. */
export const dynamic = "force-static";
export const GET = () => shareOf("fr");
