import { ProductLogo } from "@krizaka/ui";
import { homeOf, marked, plain } from "@/lib/family";
import type { TranslationDictionary } from "@/lib/i18n";

/* Each entry carries its own 8 px of side padding: a short name (« Blog ») still makes a 44 px target and the gaps stay even. */
const ITEM = "inline-flex min-h-11 min-w-11 items-center gap-2 px-2 text-body-sm";
const LINK = `${ITEM} rounded-sm text-fg-secondary no-underline hover:text-fg focus-visible:outline-2 focus-visible:outline-offset-3 focus-visible:outline-ring`;

/* Gap S1 (it ends with krizaka-internal#8092): Krizaka UI has no family strip of marks. The six members that have a mark, in the org's
   order, then one line of text for the sites that wear the Krizaka mark; the site being read is plain ink. No status, no
   repository, no development host, no description. */
export default function FamilyStrip({ words }: Readonly<{ words: TranslationDictionary["footer"] }>) {
  return (
    <nav aria-label={words.family} className="col-span-full min-w-0" data-family-strip="">
      <ul className="m-0 -mx-2 flex list-none flex-wrap gap-x-3 gap-y-0 p-0">
        {marked.map((member) => (
          <li key={member.id}>
            <a href={homeOf(member)} className={LINK}>
              <ProductLogo id={member.id} size={20} animated={false} aria-hidden="true" />
              {member.name}
            </a>
          </li>
        ))}
      </ul>
      <ul className="m-0 -mx-2 flex list-none flex-wrap gap-x-2 gap-y-0 p-0">
        {plain.map((member) => (
          <li key={member.id}>
            {member.id === "java" ? (
              <span aria-current="page" className={`${ITEM} text-fg`}>
                {member.name}
              </span>
            ) : (
              <a href={homeOf(member)} className={LINK}>
                {member.kind === "blog" ? words.blog : member.name}
              </a>
            )}
          </li>
        ))}
      </ul>
    </nav>
  );
}
