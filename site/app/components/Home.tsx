import type { CSSProperties } from "react";
import Link from "next/link";
import { Button } from "@krizaka/ui/button";
import { CodeBlock, CodeTabs } from "@krizaka/ui/code-block";
import { DescriptionList } from "@krizaka/ui/description-list";
import { Section } from "@krizaka/ui/page";
import { PageHero } from "@krizaka/ui/page-hero";
import example from "@/lib/generated/example.json";
import { homeContent } from "@/lib/home";
import { format, getDictionary, localizedPath, type Locale, type TranslationDictionary } from "@/lib/i18n";
import { buildingBlocksMap, repositoryVersion } from "@/lib/model";
import { proof } from "@/lib/proof";
import { LICENSE, REPOSITORY_URL } from "@/lib/site";
import { mavenVersions, publishedBom } from "@/lib/versions";
import ModuleRows from "./ModuleRows";
import { Sentences, Split, State } from "./parts";
import { Frame } from "./SiteRoot";

/* The home of java.krizaka.com, as on the boards: the promise and the state of the library, the lines that import the BOM with the
   facts read at build, an example that is a test's own lines, the six modules, three principles, the way in. Every word is a
   message; every version is read (lib/home.ts). */

type Words = TranslationDictionary["home"];
type Install = ReturnType<typeof homeContent>["install"];

/** The room above and under the hero, by the knobs of `PageHero`. */
const HERO_ROOM = { "--kz-hero-top": "clamp(2.5rem, 7vw, 5rem)", "--kz-hero-bottom": "0.5rem" } as CSSProperties;

/** The one action of the page, the same in the hero and at the end. */
function Start({ locale, label }: Readonly<{ locale: Locale; label: string }>) {
  return (
    <Button asChild variant="primary" size="lg" className="justify-self-start">
      <Link href={localizedPath(locale, "/start")}>{label}</Link>
    </Button>
  );
}

function Hero({ locale, words, state }: Readonly<{ locale: Locale; words: Words["hero"]; state: readonly string[] }>) {
  return (
    <PageHero
      className="lib-hero"
      backdrop="none"
      style={HERO_ROOM}
      title={
        <>
          <span className="block">{words.promise}</span> <span className="block">{words.result}</span>
        </>
      }
      aside={
        <div className="grid max-w-120 gap-4">
          <p className="m-0 text-body-lg text-fg-secondary">{words.lead}</p>
          <State sentences={state} />
          <Start locale={locale} label={words.action} />
        </div>
      }
    />
  );
}

type InstallLinesProps = Readonly<{ install: Install; facts: ReturnType<typeof homeContent>["facts"]; factsLabel: string; copy: { copyLabel: string; copiedLabel: string } }>;

/** The lines to copy, and beside them what the build read: the BOM on the registry, the platform, the licence. */
function InstallLines({ install, facts, factsLabel, copy }: InstallLinesProps) {
  return (
    <Section aria-labelledby="install" spacing="sm">
      <h2 id="install" className="sr-only">
        {install.label}
      </h2>
      <div className="grid gap-x-16 gap-y-8 lg:grid-cols-[minmax(0,1.7fr)_minmax(0,1fr)]" data-block="install">
        <div className="min-w-0">
          <CodeTabs label={install.label} tabs={install.samples.map(({ id, label, ...sample }) => ({ id, label, content: <CodeBlock {...sample} {...copy} /> }))} />
          <p className="mt-3 mb-0 max-w-[70ch] text-caption text-fg-secondary">{install.note}</p>
        </div>
        {/* Gap 13 (krizaka-internal#8090): DescriptionList has one size, made for a details panel; the pairs take the page's reading sizes. */}
        <DescriptionList
          aria-label={factsLabel}
          className="gap-0 self-start divide-y divide-border-default border-y border-border-default [&>div]:py-3.5 [&_dd]:mt-1 [&_dd]:text-body-lg [&_dt]:text-body-sm"
          items={facts}
        />
      </div>
    </Section>
  );
}

/** The lines of the test, linked to where they are at the commit being built (scripts/gen-example.mjs). */
function Example({ words, copy }: Readonly<{ words: Words["example"]; copy: { copyLabel: string; copiedLabel: string } }>) {
  const source = `${REPOSITORY_URL}/blob/${example.commit}/${example.path}#L${example.first}-L${example.last}`;
  return (
    <Split id="example" title={words.title} lead={words.lead}>
      <figure className="m-0">
        <CodeBlock code={example.code} language="java" file={example.file} {...copy} />
        <figcaption className="mt-3 max-w-[70ch] text-caption text-fg-secondary">
          <a href={source} className="text-accent-text underline underline-offset-2 hover:text-fg">
            {format(words.source, { module: example.module, file: example.file })}
          </a>
        </figcaption>
      </figure>
    </Split>
  );
}

export default function Home({ locale }: Readonly<{ locale: Locale }>) {
  const { home: words, chrome, site } = getDictionary(locale);
  const copy = { copyLabel: chrome.copy, copiedLabel: chrome.copied };
  const content = homeContent(words, {
    bom: publishedBom(),
    published: mavenVersions(),
    artifacts: new Set(buildingBlocksMap().modules.map((module) => module.id)),
    repositoryVersion: repositoryVersion("krizaka-bom"),
    platform: proof().platform,
    license: LICENSE,
  });
  const { families, pillars, closing } = words;
  return (
    <Frame locale={locale}>
      <Hero locale={locale} words={words.hero} state={content.state} />
      <InstallLines install={content.install} facts={content.facts} factsLabel={site.name} copy={copy} />
      <Example words={words.example} copy={copy} />
      <Section id="modules" title={families.title} lead={families.lead}>
        <ModuleRows locale={locale} title={families.title} columns={content.modules.columns} rows={content.modules.rows} />
        <p className="mt-4 mb-0 max-w-[70ch] text-caption text-fg-secondary">{content.modules.note}</p>
      </Section>
      <Split id="principles" title={pillars.title} lead={pillars.lead}>
        <Sentences rows={[pillars.bom, pillars.proven, pillars.capabilities]} label={pillars.title} />
      </Split>
      <Section id="next" title={closing.title} lead={closing.lead}>
        <Start locale={locale} label={words.hero.action} />
        <State sentences={content.state} className="mt-5" />
      </Section>
    </Frame>
  );
}
