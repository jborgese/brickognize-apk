# Review instructions

Repo-wide coding patterns live in `docs/CODING_STANDARDS.md` and `.claude/rules/`; read them for context when judging whether code follows local conventions.

## What Important means here

Reserve Important for findings that would break behavior or leak data: incorrect logic, broken workflow or state transitions, SQL that interpolates user-supplied values, a component or file share opened to other apps without need, secrets or PII in code or logs, and breaking changes to shared code consumed by other parts of the app. Style, naming, and refactoring suggestions are Nit at most.

Also Important in this repo:

- A Room entity change that skips any step in `MIGRATION_GUIDE.md`: the version bump, a `MIGRATION_X_Y` in `ALL_MIGRATIONS`, the exported schema JSON, or a migration test. Release builds crash on a missing migration.
- A new `OnConflictStrategy.REPLACE` write to `parts`, `bin_locations`, or `scans`, or a new call to the existing REPLACE methods for rows that may already exist; the cascade silently deletes assignments and scan candidates.
- A change to the backup format (`BinLocationsBackup`) that stops older exports, such as `app/sample_backup_v2.json` or files with the legacy `binLabel` field, from importing. No test covers this, so check the parsing code.

A race condition or edge case is Important only when you can cite the code path that triggers it in normal use. Do not suggest guards, fallbacks, or null checks for states the invariants in `docs/CODING_STANDARDS.md` ("Write For Human Reviewers") rule out.

## Cap the nits

Report at most five Nits per review; the verdict-line tally counts all of them, reported or not. After the first review of a PR, suppress new Nits and post Important findings only. Findings from the "Always check" list below are exempt from both the cap and the re-review suppression — report them on every pass.

## Do not report

- Check statuses. CI builds the debug APK and runs the unit tests and lint (`.github/workflows/android.yml`), plus the security scan. It does not run the instrumented tests, so an instrumented test the diff will break is in scope; see "Always check".
- Formatting — never worth a review round trip (no formatter is configured; `kotlin.code.style=official` sets the IDE style), including existing wildcard imports
- Generated artifacts: the schema JSON in `app/schemas/` (Room writes it; only check that a migration PR includes it), `app/gradle.lockfile` (Gradle writes it; only check that a dependency change includes it), and `gradle/wrapper/gradle-wrapper.jar`
- Missing test coverage on documentation or config-only changes

## Always check

- New SQL never interpolates user-supplied values into query strings — use `:name` parameters in `@Query`; flag violations as Important, including string-built SQL passed to `@RawQuery` or `SimpleSQLiteQuery`. Structural fragments (e.g. table names) are not findings.
- A new or changed entry point from outside the app is private unless public on purpose: an `exported` activity, service, receiver, or provider in `AndroidManifest.xml`, a new permission, or a wider FileProvider path in `res/xml/file_paths.xml` (today only `cache/camera_images/`). Flag one without a stated need as Important. Intent extras, picked files, and imported backups are untrusted input.
- Users never see stack traces, exception messages, or API error bodies; errors reach the screen through `toUserError()` and `ErrorCard`. Flag a new leak as Important.
- A change that widens what the repo trusts gets a sentence in the note under the verdict line, so a human decides: a dependency added to a manifest, a CI workflow or permission change, or an edit to agent instructions, rules, or hooks.
- Agents should not add comments by default. Flag new `//`, KDoc, or section comments that narrate the change; do not flag pre-existing comments or comments a human clearly wrote.
- When a diff moves or removes logic or changes a response shape, confirm every consumer of the old location is updated; a consumer left behind is Important
- Diffs stay scoped: flag speculative abstractions, dead code, unused helpers or params, and defensive handling of impossible states ("AI bloat")
- When a diff introduces a new shared pattern other code is expected to follow — a new shared package, infrastructure construct, middleware, error type, or cross-feature helper — and does not update `docs/CODING_STANDARDS.md` or the relevant `.claude/rules/*.md`, flag it as a Nit naming the doc that should mention it
- Tests keep pace with the diff. If the change alters values or behavior that existing tests assert on (unit or instrumented) and the diff does not update those tests, flag it as Important — it predicts a CI failure. If the diff adds meaningful new logic that no test touches, say so. In both cases state plainly, in one sentence, which test file(s) need to be added or updated and why.

- New code that catches `Exception` around suspending calls rethrows `CancellationException` first (Important when it breaks cancellation of a running scan or upload). Do not flag the existing catch blocks listed in `docs/CODING_STANDARDS.md` → Legacy.
- Logging goes through Timber; flag new `android.util.Log` or `println` calls (Nit), except inside `util/CrashReportingTree.kt`, which forwards to `Log` on purpose. Flag request bodies, images, or personal data in release logs as Important.
- New IO (file, database, network) inside a composable, rather than in the ViewModel, is a Nit; the existing case in `ui/bins/BinsScreen.kt` is not a finding.

## Verification bar

Behavior claims need a `file:line` citation from this repository, not an inference from naming or convention.

## Summary shape

The body is a verdict line, an optional short note, then bullets — no paragraph walls, no recap of what you reviewed or which files you opened, and no section praising the PR (an approving review already says that).

Line one is the verdict and tally. Use **LGTM** when nothing Important came back and **Needs changes** when something did; append `· tests need updating` when the diff leaves tests stale.

When the PR warrants a judgment call that no finding bullet can carry — risky new permissions, a policy decision, anything you would rather a human weigh in on than shadow-approve — say so in one to three sentences of plain prose directly under the verdict line, in your own voice. What stays banned is process narration ("What was reviewed: ..."), not nuance.

Then one bold section per severity that has findings — `**Important**`, then `**Nits**` — omitting empty ones. Each finding is one bullet: `path:line`, an em dash, then the problem in one sentence. Link that citation to a blob permalink at the PR head SHA only when the line is absent from the diff and so has no inline comment to click through to; if you are unsure of the SHA or line number, leave it plain, since a link to the wrong line is worse than none.

Example:

```
**LGTM** · 0 important, 2 nits

**Nits**
- [`BUILD_GUIDE.md:40`](https://github.com/<owner>/<repo>/blob/<head-sha>/BUILD_GUIDE.md#L40) — documents the API base URL without the trailing slash that Retrofit requires
- `app/src/main/java/com/frootsnoops/brickognize/util/PartImageUrl.kt:11` — same URL join duplicated in two helpers
```

The `BUILD_GUIDE.md` line is linked because the PR does not touch that file; `PartImageUrl.kt` is plain because it is in the diff.

## Inline comments

One sentence of action, blank line, one sentence of why — never more than three lines. The same limit applies inside the collapsible extended-reasoning block: bullets, not paragraphs.

When the fix is a literal one- or two-line replacement, end with a `suggestion` block so the author can commit it in one click:

````
Keep the trailing slash so Retrofit can resolve the endpoint paths.

Retrofit rejects a base URL that does not end in `/`, so a dev copying this gets an `IllegalArgumentException` at startup.

```suggestion
| `BASE_URL` | `https://api.brickognize.com/` | Brickognize API |
```
````
