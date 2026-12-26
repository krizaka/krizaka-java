// Fails when the build changed a frozen ArchUnit store (krizaka-internal#5099). ArchUnit drops a repaired violation from the store
// of the machine that runs the tests; in CI that copy is thrown away, the committed store keeps the line, and the same violation
// may come back unseen. Run it from the repository's root, after the tests: node scripts/frozen-stores.mjs
import { execFileSync } from "node:child_process";
import { fileURLToPath } from "node:url";

const GIT = "/usr/bin/git"; // absolute (Sonar S4036)

/** The frozen stores of the repository that differ from the committed ones. */
export function changedStores(root) {
  const output = execFileSync(GIT, ["diff", "--name-only", "--", ":(glob)**/archunit_store/**"], { cwd: root, encoding: "utf8" });
  return output.split("\n").filter(Boolean);
}

/** What the person who repaired the violation does next; empty when nothing changed. */
export function whatToDo(stores) {
  if (stores.length === 0) return "";
  return [
    "A frozen violation is repaired, but the committed store still has it:",
    ...stores.map((store) => `  ${store}`),
    "Run the tests of that module, commit its archunit_store, and lower frozenLines in archunit-coverage.properties.",
  ].join("\n");
}

if (process.argv[1] === fileURLToPath(import.meta.url)) {
  const message = whatToDo(changedStores(process.cwd()));
  if (message) {
    console.error(message);
    process.exitCode = 1;
  }
}
