/* What the home states, and beside what: the lines that import the BOM, the facts, the six modules. Pure (no I/O: the tests run it
   with Node's type stripping): the words are messages, every version is passed in by app/components/Home.tsx, which reads it. A
   sentence about Maven Central is composed here, beside the version Central lists (tests/publication.test.mjs). */

import { format } from "@krizaka/i18n";
import type { TranslationDictionary } from "@/lib/i18n";
import { FAMILIES, FAMILY_IDS, type FamilyId } from "./families.ts";
import { DEFAULT_SELECTION, gradleSnippet, mavenSnippet, offeredBlocks, type PublishedBom } from "./project.ts";

type HomeWords = TranslationDictionary["home"];

/** What the build read: Maven Central, the POMs of this repository, the LICENSE. */
export interface HomeSources {
  /** The BOM Maven Central lists, with what it manages. */
  bom: PublishedBom;
  /** The latest release of each artifact on Maven Central. */
  published: Readonly<Record<string, string>>;
  /** Every artifact the POMs declare. */
  artifacts: ReadonlySet<string>;
  /** The version the repository declares. */
  repositoryVersion: string;
  platform: { java: string; springBootMinor: string };
  license: string;
}

export interface ModuleRow {
  id: FamilyId;
  name: string;
  starter: string | null;
  what: string;
  /** The release on Maven Central; `null` when it was never published. */
  version: string | null;
  guide: string;
}

/** The lines a reader copies: the BOM Maven Central lists and the default blocks, for Maven and for Gradle. */
function installOf(words: HomeWords["project"], bom: PublishedBom) {
  const blocks = offeredBlocks(bom).filter((block) => block.state === "ready" && DEFAULT_SELECTION.includes(block.id));
  return {
    label: words.tabs,
    samples: [
      { id: "maven", label: words.maven, code: mavenSnippet(bom.version, blocks), language: "xml", file: "pom.xml" },
      { id: "gradle", label: words.gradle, code: gradleSnippet(bom.version, blocks), language: "kotlin", file: "build.gradle.kts" },
    ],
    note: format(words.summary, { count: blocks.length, version: bom.version }),
  };
}

/** The six modules; an artifact the POMs do not declare stops the build. */
function modulesOf(words: HomeWords["families"], { artifacts, published }: HomeSources): ModuleRow[] {
  return FAMILY_IDS.map((id) => {
    const { module, starter, guide } = FAMILIES[id];
    for (const artifact of [module, starter]) {
      if (artifact && !artifacts.has(artifact)) throw new Error(`home: the family ${id} names ${artifact}, which is not an artifact of the POMs`);
    }
    return { id, name: module, starter, what: words.hooks[id], version: published[module] ?? null, guide };
  });
}

export function homeContent(words: HomeWords, sources: HomeSources) {
  const { bom, platform, license, repositoryVersion } = sources;
  return {
    state: [words.hero.stage, format(words.hero.release, { version: bom.version })],
    install: installOf(words.project, bom),
    facts: [
      { term: words.facts.bom, details: bom.version },
      { term: words.facts.java, details: platform.java },
      { term: words.facts.boot, details: platform.springBootMinor },
      { term: words.facts.license, details: license },
    ],
    modules: {
      columns: { name: words.families.module, what: words.families.hook, version: words.families.published },
      rows: modulesOf(words.families, sources),
      note: format(words.families.note, { version: repositoryVersion }),
    },
  };
}
