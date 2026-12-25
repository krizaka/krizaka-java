/* What the search dialog lists, from what the index answers. Pure: no I/O, no React. */

import type { SearchResultItem, SearchResultRecord } from "fumadocs-core/search/client";
import type { GuideGroup } from "./source";

export interface ResultGroup {
  id: string;
  title: string;
  items: { id: string; label: string; url: string }[];
}

type Node = SearchResultRecord["hastContent"]["children"][number];

/** The words of a result, without the Markdown the index keeps. */
const textOf = (nodes: readonly Node[]): string => nodes.map((node) => ("children" in node ? textOf(node.children) : "value" in node ? node.value : "")).join("");

/** One group per guide, under its title: the guide itself, then the places where the word is. A result of the index follows its page. */
export function resultGroups(items: readonly SearchResultItem[]): ResultGroup[] {
  const groups: ResultGroup[] = [];
  for (const item of items) {
    const record = item.type === "table" ? item.rows[0] : item;
    const label = textOf(record.hastContent.children).trim();
    const entry = { id: record.id, label, url: record.url };
    if (item.type === "page") groups.push({ id: record.id, title: label, items: [entry] });
    else groups.at(-1)?.items.push(entry);
  }
  return groups;
}

/** The guides by group, those whose title has the word; all of them before a word is typed. */
export function filterGuides(guides: readonly GuideGroup[], untitled: string, word: string): ResultGroup[] {
  const wanted = word.trim().toLowerCase();
  return guides
    .map((group) => ({
      id: group.title ?? untitled,
      title: group.title ?? untitled,
      items: group.guides.filter((guide) => guide.title.toLowerCase().includes(wanted)).map((guide) => ({ id: guide.url, label: guide.title, url: guide.url })),
    }))
    .filter((group) => group.items.length > 0);
}
