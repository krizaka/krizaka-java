/* The family as every site of Krizaka shows it (the footer's strip, llms.txt): read from @krizaka/org, each member by its name and its
   public home. */
import { family } from "@krizaka/org";
import type { MarkId } from "@krizaka/ui";

export type Member = (typeof family)[number];

/** The marks Krizaka UI draws (`ProductLogo`): a member of the family with one of these ids has a mark of its own. */
const MARKS: readonly MarkId[] = ["krizaka", "sovkora", "verikora", "folioviv", "kridoc", "agents"];
const hasMark = (member: Member): member is Member & { id: MarkId } => (MARKS as readonly string[]).includes(member.id);
/** The sites that wear the Krizaka mark. Krizaka Lab (`kind: "lab"`) is in neither row (krizaka-internal#8031, decision 12). */
const WEARS_THE_KRIZAKA_MARK: readonly string[] = ["blog", "library"];
/* Gap L13: @krizaka/org marks Krizaka Agents private, which keeps it out of `org.family`; its site is public (krizaka-internal#8031,
   decision 6). The strip reads the whole table and names the one member it shows against that flag. */
const SHOWN_BY_DECISION: readonly string[] = ["agents"];
const isShown = (member: Member) => member.visibility === "public" || SHOWN_BY_DECISION.includes(member.id);

export const marked = family.filter(hasMark).filter(isShown);
export const plain = family.filter((member) => !hasMark(member) && WEARS_THE_KRIZAKA_MARK.includes(member.kind) && isShown(member));

/** A member is linked by its public home, never by a repository. */
export function homeOf(member: Member): string {
  if (!member.urls.site) throw new Error(`@krizaka/org gives ${member.id} no site`);
  return member.urls.site;
}
