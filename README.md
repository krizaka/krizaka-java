<!-- krizaka-header -->
<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="https://krizaka-assets.b-cdn.net/brand/krizaka/mark-dark.svg?v=57c6a8272f">
  <img src="https://krizaka-assets.b-cdn.net/brand/krizaka/mark-light.svg?v=c455b3769d" alt="Krizaka" width="96">
</picture>

# Krizaka Java

**One build for every Krizaka JVM artifact.**

The parent POM, the BOM and the test kit behind every `com.krizaka` artifact: complete metadata, Java 21 conventions checked
on every build, and signed releases in [our own Maven repository](#where-the-blocks-are-published).

[![CI](https://github.com/krizaka/krizaka-java/actions/workflows/ci.yml/badge.svg)](https://github.com/krizaka/krizaka-java/actions/workflows/ci.yml)
[![OpenSSF Scorecard](https://api.scorecard.dev/projects/github.com/krizaka/krizaka-java/badge)](https://scorecard.dev/viewer/?uri=github.com/krizaka/krizaka-java)
[![License: Apache-2.0](https://img.shields.io/badge/license-Apache--2.0-blue.svg)](LICENSE)
[![Quality Gate](https://sonarcloud.io/api/project_badges/measure?project=krizaka_krizaka-java&metric=alert_status)](https://sonarcloud.io/summary/new_code?id=krizaka_krizaka-java) [![Security Rating](https://sonarcloud.io/api/project_badges/measure?project=krizaka_krizaka-java&metric=security_rating)](https://sonarcloud.io/summary/new_code?id=krizaka_krizaka-java) [![Reliability Rating](https://sonarcloud.io/api/project_badges/measure?project=krizaka_krizaka-java&metric=reliability_rating)](https://sonarcloud.io/summary/new_code?id=krizaka_krizaka-java) [![Maintainability Rating](https://sonarcloud.io/api/project_badges/measure?project=krizaka_krizaka-java&metric=sqale_rating)](https://sonarcloud.io/summary/new_code?id=krizaka_krizaka-java) [![Coverage](https://sonarcloud.io/api/project_badges/measure?project=krizaka_krizaka-java&metric=coverage)](https://sonarcloud.io/summary/new_code?id=krizaka_krizaka-java)

[Documentation](https://java.krizaka.com) · [Open source at Krizaka](https://www.krizaka.com/en/open-source) · [Website](https://www.krizaka.com) · [Krizaka on GitHub](https://github.com/krizaka)

</div>
<!-- /krizaka-header -->

> **Renamed on 2026-11-06.** This repository was `krizaka-build` (GitHub redirects the old address). The family version
> property is `krizaka-java.version` (was `krizaka-build.version`), the folder `krizaka-platform-kit` is `krizaka-service-kit`
> (artifact `com.krizaka:krizaka-service-kit`; the old aggregator stays published, deprecated) and the Sonar project is
> `krizaka_krizaka-java`. Coordinates of the modules themselves did not change.

## What it provides

| Artifact | Packaging | Role |
|:---|:---|:---|
| `com.krizaka:krizaka-parent` | pom | Complete metadata (licence, developers, SCM, issues), Java 21, google-java-format checked at `validate`, unit tests (Surefire) and integration tests (Failsafe, `*IT`), JaCoCo, an enforced toolchain (Maven ≥ 3.9, Java ≥ 21, every plugin pinned), and the `release` profile. |
| `com.krizaka:krizaka-bom` | pom | Every `com.krizaka` artifact, at the release of each repository this BOM was tested with: the compatible set. Import it once; it never changes a third-party version. |
| `com.krizaka:krizaka-test-support` | jar (test scope) | The governance kit of the Krizaka repositories: `CodeRules` (hexagonal layering, one class per file, constructor injection, private state, mappers, domain purity), `ReuseRules` (no local copy of a krizaka-java type, no bypass of a facade: the public types are generated into `META-INF/krizaka/public-types.txt`, the facades declared in each module's `META-INF/krizaka/facades.properties`), `SourceRules` (no `Environment` injection, virtual threads), `ConfigBindingRules` (beans and configuration types Spring can build), `InitDb` (locates `infra/initdb`), `AbstractContainerIntegrationTest` (one shared PostgreSQL + RabbitMQ per run, wired into Spring), `ServiceRoles` (Testcontainers) and `EventContractTest` (an event serialised by its producer, or read by a consumer's copy, checked against the JSON Schema its `-api` publishes at `events/<routing-key>.v<n>.json`, draft 2020-12). Every rule fails on an empty population — a rule that judges nothing passes nothing. |

## Use the BOM

First declare [our Maven repository](#where-the-blocks-are-published) in your POM. Then import the BOM, at the version of a
[release](https://github.com/krizaka/krizaka-java/releases) (`VERSION` below):

```xml
<dependencyManagement>
    <dependencies>
        <dependency>
            <groupId>com.krizaka</groupId>
            <artifactId>krizaka-bom</artifactId>
            <version>VERSION</version>
            <type>pom</type>
            <scope>import</scope>
        </dependency>
    </dependencies>
</dependencyManagement>

<dependencies>
    <dependency>
        <groupId>com.krizaka</groupId>
        <artifactId>krizaka-security</artifactId>
    </dependency>
</dependencies>
```

The BOM deliberately carries **only** Krizaka artifacts. The parent therefore has no `<dependencyManagement>` of its own:
a BOM imports its parent's managed versions, and importing `krizaka-bom` must never pin a Spring version you did not
choose. The artifacts are built and tested against Spring Boot `4.0.x` (property `spring-boot.version`).

## Build a Krizaka repository on it

```xml
<parent>
    <groupId>com.krizaka</groupId>
    <artifactId>krizaka-parent</artifactId>
    <version>VERSION</version>
    <relativePath/>
</parent>
```

Maven reads the parent before anything else, so your build must declare
[our Maven repository](#where-the-blocks-are-published) itself; `krizaka-parent` cannot do it for you.

| Command | What runs |
|:---|:---|
| `./mvnw verify` | formatting check, compile with `-Xlint:all`, unit and integration tests, coverage report |
| `./mvnw spotless:apply` | formats the sources (google-java-format) |
| `./mvnw verify -Prelease -Dgpg.skip` | everything a release needs except the signature: sources and javadoc jars (javadoc is linted), and the binary compatibility of every jar with its latest release (japicmp) |

## Where the blocks are published

Every release is in our own Maven repository, public and signed; no account and no key to read it. Nothing goes to Maven
Central: the versions it still lists (`krizaka-bom` 0.13.0 at the latest) are old ones.

Declare the repository once, in your root POM or in your Maven settings:

```xml
<repositories>
    <repository>
        <id>krizaka-artifacts</id>
        <url>https://krizaka-prod-builds.tor1.digitaloceanspaces.com/maven/</url>
        <releases><checksumPolicy>fail</checksumPolicy></releases>
        <snapshots><enabled>false</enabled></snapshots>
    </repository>
</repositories>
```

No published POM carries this address, `krizaka-parent` included: a POM is for good, an address may move. If it moves, you change
that one place, and every old release still resolves.

A build that inherits `krizaka-parent` needs the same block as a `<pluginRepository>` in `<pluginRepositories>`: its PMD,
SpotBugs and OpenRewrite plugins read their rules from two `com.krizaka` artifacts.

**Ask it for `com.krizaka` only.** Maven asks every repository it knows for every artifact. A filter file stops that: our repository
is asked first, for `com.krizaka` and nothing else. A `com.krizaka` version it does not have is then taken from Maven Central, where
the namespace is ours. This repository does it: copy [`.mvn/filters/`](.mvn/filters) and the two `aether.remoteRepositoryFilter`
lines of [`.mvn/maven.config`](.mvn/maven.config). Its address is in [`.mvn/settings.xml`](.mvn/settings.xml).

**Versions.** The repository starts with the first release made after 0.19.8. Versions 0.14 to 0.19.8 were published nowhere,
and 0.3 to 0.11 went to GitHub Packages only; none is published again.

**Guard** — `scripts/check-bom-released.mjs` (CI job `bom-released`) fails when `krizaka-bom` manages a building block
version that has no `v<version>` tag in its repository; `krizaka-users`, `krizaka-notifications` and `krizaka-billing`
are listed there until their first release (the list only shrinks).

## Releasing

One repository, one version: every module carries the version of the release, and **`krizaka-bom` carries the compatible set**.

- **Conventional Commits** — pull request titles are checked by `commitlint` (the squash merge keeps the title).
- **release-please** keeps a release pull request open on `main` (`pom.xml` versions, CHANGELOG). Merging it tags `v<version>`
  and creates the GitHub Release. The same run then publishes it, through the organisation pipeline
  [`maven.yml`](https://github.com/krizaka/.github/blob/main/.github/workflows/maven.yml): the tag is verified, built and signed in
  one job, uploaded by another. The last job, `published`, checks that every module is in the repository.
- **The publish key** lives in the environment `release` of this repository, which admits the branch `main` only. The upload refuses an
  unsigned file and a version that is already there.
- **When a publication stops**, its error says what to do. With a file up, the version is used up: the next patch release replaces it. When
  nothing was uploaded, run the failed jobs again. The signed files are kept one day: later, run the job « Build and sign the release »
  again, and the upload follows. « not set: ARTIFACT_REPOSITORY_ACCESS_KEY_ID,
  ARTIFACT_REPOSITORY_SECRET_ACCESS_KEY » means that the environment `release` holds no key yet.
- **Binary compatibility** — the `release` profile compares every jar with the newest release before its own version (japicmp) and
  fails on a binary-incompatible change. A deliberate break (a major, or a minor before 1.0) names its classes in
  `japicmp.deliberateBreaks` in the POM of that module (full names, separated by `;`), until the release that follows. Those classes
  are published without the check, the rest of the module is still compared. `krizaka-users` and `krizaka-billing` still free every
  class, with the older `japicmp.breakBuildOnBinaryIncompatibleModifications=false`. No earlier release found fails too. A new jar
  says so until its first release: `japicmp.neverReleased=true` in its POM, and its name in the test
  `scripts/check-published.test.mjs`. A jar that is never deployed (`maven.deploy.skip`) is not compared.
- **Signature** — the Bouncy Castle signer of `maven-gpg-plugin` reads `MAVEN_GPG_KEY` (ASCII-armoured private key) and
  `MAVEN_GPG_PASSPHRASE`; no `gpg` binary is needed. The public key is
  [here](https://github.com/krizaka/.github/blob/main/actions/artifact-repository/release-signing-key.asc).

## Contributing

Issues and pull requests are welcome — see the organisation's
[contributing guide](https://github.com/krizaka/.github/blob/main/CONTRIBUTING.md) and
[security policy](https://github.com/krizaka/.github/blob/main/SECURITY.md). `main` is protected: every change is a pull
request with a green CI.

<!-- krizaka:workflows:start -->
## Workflows

What runs in the Actions tab of this repository.

- **Bump @krizaka packages** (`bump-krizaka.yml`): Opens one auto-merged PR that bumps the @krizaka packages after a release. Runs when another repository triggers it, on demand.
- **CI** (`ci.yml`): Lint, tests and build of the repository. Runs on push, on every pull request, in the merge queue, on demand.
- **PR title lint** (`commitlint.yml`): Checks that the PR title is a Conventional Commit. Runs on every pull request.
- **Dependabot auto-merge** (`dependabot-automerge.yml`): Auto-merges safe Dependabot updates. Runs on every pull request.
- **Docs map** (`docs-map.yml`): Checks the docs map of the repository. Runs on every pull request.
- **Merge resolution** (`merge-resolution.yml`): Fails a PR that drops what main added without a deletion-explained line. Runs on every pull request.
- **Post-deploy check** (`post-deploy.yml`): Waits for the live site to serve the new build, then pings IndexNow. Runs on push, on demand.
- **Published check** (`published-check.yml`): Checks the latest release is in our Maven repository. Runs on a schedule, on demand.
- **Release PR** (`release-please.yml`): Keeps one release PR open from the merged commits; its merge tags the release. Runs on push.
- **Scorecard** (`scorecard.yml`): OpenSSF Scorecard of the repository. Runs when branch rules change, on a schedule, on demand.
- **Security scan** (`security.yml`): Secret scan (gitleaks) and workflow scan (zizmor); both are required checks. Runs on every pull request, in the merge queue, on push.
- **Docs site** (`site.yml`): Lints, tests and builds the documentation site. Runs on push, on every pull request, in the merge queue, on demand, on a schedule.
<!-- krizaka:workflows:end -->

## License

[Apache License 2.0](LICENSE) © 2026 Krizaka

---

<sub>A Krizaka open-source project · [krizaka.com](https://www.krizaka.com) · Apache-2.0</sub>

The Krizaka names and birds are not licensed by Apache-2.0 (s. 6): [trademark policy](https://github.com/krizaka/.github/blob/main/TRADEMARKS.md).
