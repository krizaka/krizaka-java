"use client";

import Link from "next/link";
import { DataTable, type DataTableColumn } from "@krizaka/ui/data-table";
import type { homeContent, ModuleRow } from "@/lib/home";
import { localizedPath, type Locale } from "@/lib/locale";
import { Rows } from "./parts";

type Columns = ReturnType<typeof homeContent>["modules"]["columns"];
type ModuleRowsProps = Readonly<{ locale: Locale; title: string; columns: Columns; rows: readonly ModuleRow[] }>;

const NAME = "font-semibold text-fg no-underline hover:underline focus-visible:outline-2 focus-visible:outline-offset-3 focus-visible:outline-ring";

/** « Label : value » as each language writes it (a no-break space before the colon in French). */
const pair = (label: string, value: string, locale: Locale) => `${label}${locale === "fr" ? "\u00a0" : ""}: ${value}`;

/** The module's name, a link to its guide, over the starter that switches it on. */
function Name({ row, locale, phone = false }: Readonly<{ row: ModuleRow; locale: Locale; phone?: boolean }>) {
  return (
    <span className="grid gap-0.5">
      <Link href={localizedPath(locale, row.guide)} className={phone ? `inline-flex min-h-11 items-center ${NAME}` : NAME}>
        <code>{row.name}</code>
      </Link>
      {row.starter && <code className={`text-caption text-fg-secondary ${phone ? "-mt-2 [overflow-wrap:anywhere]" : ""}`}>{row.starter}</code>}
    </span>
  );
}

/** The six modules as rows: the name, what it removes, its version on the registry. */
export default function ModuleRows({ locale, title, columns, rows }: ModuleRowsProps) {
  /* Gap L1: the `title` column of DataTable takes all the slack and squeezes a sentence beside it to three cut lines. Here the
     sentence is the wide column, and the name an untyped one with its own link and second line. */
  const table: DataTableColumn<ModuleRow>[] = [
    { id: "name", header: columns.name, value: (row) => row.name, card: "title", width: 344, cell: (row) => <Name row={row} locale={locale} /> },
    { id: "what", header: columns.what, value: (row) => row.what },
    { id: "version", header: columns.version, type: "number", align: "end", value: (row) => row.version ?? "" },
  ];
  return (
    <Rows
      label={title}
      table={<DataTable rows={rows} columns={table} getRowId={(row) => row.id} caption={title} />}
      items={rows.map((row) => ({ id: row.id, term: <Name row={row} locale={locale} phone />, details: row.what, hint: row.version ? pair(columns.version, row.version, locale) : undefined }))}
    />
  );
}
