# Repo Hygiene

**Audience:** maintainers and AI agents working in this repo.

**Purpose:** one place that records which safeguards this repo has in place, so nobody has to rediscover them. Standards for code live in `.claude/rules/security.md`; this file tracks the repo and its settings.

Check an item when it is true for this repo, and note where it lives. Agents do not change repository or organization settings. When a change touches an area with an unchecked item, say so in the summary.

## Reproducible Setup

- [ ] The runtime and package manager versions are pinned in the repo, and `AGENTS.md` → Setup says where. Gradle is pinned by the wrapper (`gradle/wrapper/gradle-wrapper.properties`), and AGP, Kotlin, and KSP in the root `build.gradle.kts`. The JDK is not pinned: the build sets only the bytecode target (17), so a newer default JDK fails until `JAVA_HOME` points at JDK 17. A Gradle toolchain or daemon JVM setting would close this.
- [x] The lockfile is committed, and CI installs with the frozen-lockfile command. `app/gradle.lockfile`, from Gradle dependency locking (`lockAllConfigurations()` in `app/build.gradle.kts`). Gradle has no separate frozen mode: with locking on, any build that resolves a version other than the locked one fails. The build plugins in the root `plugins {}` block are not locked, because Dependabot does not update `buildscript-gradle.lockfile`.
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
- [x] `.github/workflows/security.yml` scans dependencies for known vulnerabilities on the same schedule as its secret scan. OSV-Scanner reads `app/gradle.lockfile`: the app's and the tests' dependencies, plus the build tools the app module resolves (the Kotlin compiler, the KSP and Hilt processors, and AGP's test platform). It does not see the build plugins.

## CI

- [x] Pull requests run the checks listed in `AGENTS.md` → Git Workflow: `.github/workflows/android.yml` (unit tests, lint, debug build) and `.github/workflows/security.yml`. Instrumented tests do not run in CI.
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
