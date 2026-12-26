// Fails when the build changed a frozen ArchUnit store (krizaka-internal#5099). ArchUnit drops a repaired violation from the store
// of the machine that runs the tests; in CI that copy is thrown away, the committed store keeps the line, and the same violation
// may come back unseen. Run it from the repository's root, after the tests: node scripts/frozen-stores.mjs
import { execFileSync } from "node:child_process";

const changed = execFileSync("git", ["diff", "--name-only", "--", ":(glob)**/archunit_store/**"], { encoding: "utf8" })
  .split("\n")
  .filter(Boolean);

if (changed.length > 0) {
  console.error(`A frozen violation is repaired, but the committed store still has it:\n  ${changed.join("\n  ")}`);
  console.error("Run the tests of that module, commit its archunit_store, and lower frozenLines in archunit-coverage.properties.");
  process.exit(1);
}
