# Repo Hygiene

**Audience:** maintainers and AI agents working in this repo.

**Purpose:** one place that records which safeguards this repo has in place, so nobody has to rediscover them. Standards for code live in `.claude/rules/security.md`; this file tracks the repo and its settings.

Check an item when it is true for this repo, and note where it lives. Agents do not change repository or organization settings. When a change touches an area with an unchecked item, say so in the summary.

## Reproducible Setup

- [ ] The runtime and package manager versions are pinned in the repo, and `AGENTS.md` → Setup says where. Gradle is pinned by the wrapper (`gradle/wrapper/gradle-wrapper.properties`), and AGP, Kotlin, and KSP in the root `build.gradle.kts`. The JDK is not pinned: the build sets only the bytecode target (17), so a newer default JDK fails until `JAVA_HOME` points at JDK 17. A Gradle toolchain or daemon JVM setting would close this.
- [ ] The lockfile is committed, and CI installs with the frozen-lockfile command. Gradle dependency locking is not enabled, so there is no lockfile, and versions are declared inline in `app/build.gradle.kts`.
- [x] A new contributor can go from clone to passing tests with the commands in `AGENTS.md` → Setup and Commands (`./gradlew testDebugUnitTest` on JDK 17)

## Secrets

- [x] `.gitignore` covers `.env` and `.env.*`, and keeps `.env.example`. Any env file committed on purpose holds public defaults only
- [x] `.env.example` lists every variable the code reads, with placeholders. The app reads no environment variables, so the repo has no `.env.example`.
- [ ] Deployed secrets live in a secret manager. There is no deployment; the release-signing values live in the git-ignored `local.properties` on the maintainer's machine.
- [ ] Someone knows how to rotate each credential. The only credential is the release keystore; the maintainer rotates it.

If a secret is ever committed, rotate it first and then remove it. Removing it from history does not make it safe again.

## Dependencies

- [x] `.github/dependabot.yml` (or another update tool) covers every package ecosystem in the repo, plus GitHub Actions (Gradle and GitHub Actions, weekly; the Kotlin toolchain is grouped)
- [ ] New releases wait before they are installed: the update tool's cooldown, and the package manager's release-age setting. Neither is set.
- [x] Dependency install scripts run only for an approved list. Not applicable: Gradle has no install scripts, though build plugins run code at build time.
- [ ] `.github/workflows/security.yml` scans dependencies for known vulnerabilities on the same schedule as its secret scan. The OSV-Scanner jobs run, but without a Gradle lockfile or `gradle/verification-metadata.xml` they see no dependencies.

## CI

- [ ] Pull requests run the checks listed in `AGENTS.md` → Git Workflow. Only the security scan runs; nothing builds or tests the app in CI.
- [x] `.github/workflows/security.yml` scans for committed secrets on pull requests, on pushes to the default branch, and weekly
- [x] Third-party actions are pinned to full commit SHAs
- [x] Workflows declare `permissions:` and default to read-only

## Repository Settings

These are set in GitHub's repository or organization settings, not in the codebase.

- [ ] The default branch requires a pull request and passing checks, and blocks force pushes (private repositories need a paid plan for this). `main` has no branch protection or ruleset.
- [ ] Dependabot alerts and security updates are on. Both are off, and GitHub's dependency graph does not read these Gradle build files without automatic dependency submission.
- [x] Secret scanning and push protection are on (free for public repositories; private repositories need GitHub Secret Protection)
- [x] The default workflow token permission is read-only
- [ ] Public repositories: `SECURITY.md` says how to report a vulnerability, and private vulnerability reporting is on. Neither is in place.
