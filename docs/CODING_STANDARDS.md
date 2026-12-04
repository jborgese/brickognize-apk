# Coding Standards

**Audience:** engineers and AI agents implementing features in this repo.

**Purpose:** capture established, repeated repo patterns so new work follows the system we already have instead of inventing parallel conventions.

This is a standards guide, not a claim that every legacy file already follows these patterns. Existing one-offs and older patterns are called out in **Legacy And Intentional Inconsistencies**.

## How To Use This

### Precedence

1. Ticket or spec for the task (`docs/specs/`, ticket callouts).
2. This file for cross-cutting coding patterns.
3. Area-specific rules: `.claude/rules/*.md`.
4. Agent prompts (such as the `final-reviewer` agent) for workflow, not normative coding style.
5. Skills for specialized domains.

Agent-specific guidance stays in that agent's own files: area rules in `.claude/rules/`, Copilot-specific guidance behind `.github/copilot-instructions.md`. `REVIEW.md` at the repo root configures the Claude Code review bot only; it does not govern implementation.

Paths below are relative to `app/src/main/java/com/frootsnoops/brickognize/` unless they start with `app/` or name a root file.

### Canonical References

| Surface | Default anchors | Specialized or legacy anchors |
|---------|-----------------|-------------------------------|
| Screen + ViewModel | `ui/history/HistoryScreen.kt`, `ui/history/HistoryViewModel.kt` | `ui/scan/ScanViewModel.kt` for a sealed UI state and the only `CancellationException` rethrow |
| Shared composables | `ui/components/ErrorCard.kt`, `ui/components/BrickPartImage.kt` | |
| Use case | `domain/usecase/GetAllBinLocationsUseCase.kt` (a `Flow` read) | `domain/usecase/AssignBinToPartUseCase.kt` for a write that returns `Result` |
| Repository | `data/repository/BinLocationRepository.kt`, bound in `di/RepositoryModule.kt` | `data/repository/BrickognizeRepository.kt` for the network calls |
| DAO and entity | `data/local/dao/BinLocationDao.kt`, `data/local/entity/PartBinAssignmentEntity.kt` | `data/local/dao/PartDao.kt` for `insertPartIfAbsent` + `updatePartFields` |
| Migration | `data/local/migrations/DatabaseMigrations.kt` (`MIGRATION_1_2`) | |
| Errors shown to users | `domain/model/UserError.kt` (`toUserError()`) | |

## Universal Standards

- Open the canonical reference for the layer you are touching.
- Copy the file layout, naming, and test shape from the nearest sibling feature.
- Check shared modules before writing a new helper: `util/`, `ui/components/`, and `domain/model/`.
- Extend shared modules only when reuse is real and the change is within scope. Ask before changing exported APIs or restructuring shared modules.
- Keep the smallest diff that satisfies the task. Do not drive-by refactor legacy code.
- Shared services and components serve every consumer. Do not add consumer-specific branches to them; put consumer-specific behavior in the consumer, or extend the service through a generic mechanism (e.g. a strategy parameter).
- Encapsulate domain rules where every client can reuse them. Clients ask for the result; they do not re-derive the rule.

### Functional Style

We favor a functional programming style. Most other guidance in this file falls out of these fundamentals:

- Write short, declarative functions with no side effects. Break large functions into small, readable, individually testable units.
- Avoid mutable variables. Prefer `val`, expressions, and returning new values over declaring and mutating.
- Avoid imperative loops for data transforms. Prefer `map`/`filter`/`flatMap` and the standard-library operations listed in `.claude/rules/kotlin-standards.md`. (A `for` loop is still fine for ordered, sequential side effects.)
- Handle "zero, one, or many" as a list, not a branch. Build the list of work (a one-item list for the default case) and run one pipeline over it. Don't branch on `size` or special-case a single item:

  ```kotlin
  // ❌ special-cases one item
  val linked = if (ids.size == 1) findLinked(ids.first()) else ids.flatMap { findLinked(it) }

  // ✅ one pipeline over the list
  val linked = ids.flatMap { findLinked(it) }
  ```

- Keep side effects (network, IO, database access) at the boundary; keep domain logic pure.

### Kotlin

See `.claude/rules/kotlin-standards.md` for the full rule.

| Topic | Standard |
|-------|----------|
| Bindings | `val` by default; `var` only for actual reassignment, kept local. Expose read-only types and keep the mutable ones private. |
| Nullability | Nullable only when null means something. No `!!` on values that can be null; `requireNotNull` / `checkNotNull` with a message for invariants. |
| State and results | `data class` for values; `sealed` types for a fixed set of states, matched with an exhaustive `when`. |
| Types | Explicit return types on public functions and on properties that cross a layer. |
| Coroutines | Every coroutine has an owning scope; `suspend` functions are main-safe; never swallow `CancellationException`. |
| Domain logic | Keep business rules testable on the JVM, without Android or other framework classes. |

### Write For Human Reviewers

Every diff is read by a person before it merges. Optimize for their time:

- **Do** name functions for what they do or return — a reader should predict the output from the name (`getPartsByBin`, `toUserError`, `isExpired`). **Don't** use vague verbs like `handle`, `process`, or `manage` unless dispatching is genuinely all the function does.
- **Comments:** humans may add comments whenever they want. Agents do not add comments by default, whatever the language:
  - If a comment would help, suggest it in chat and explain there. Do not put that explanation in the file.
  - Do not add comments to compensate for unclear code. Fix the code.
  - **Never remove or edit comments you did not add** in the current change, even if they look redundant. Existing comments belong to the team.
- **Don't** add defensive code for states that cannot happen: `try/catch` around calls that should fail loudly, `?.`/`?:` fallbacks on values the types guarantee, or validation of trusted internal inputs. Validate at system boundaries (user input, imported files, API responses) only. Invariants you can rely on:
  - A rule enforced once does not need repeating in every layer on the same side of a trust boundary: a ViewModel check is not repeated in the repository, and a use-case check is not repeated in the DAO.
  - A prop or param with exactly one caller is required, not optional.
  - A use case that returns `Result` has already caught and logged its failure. Callers branch on `Result.Success` / `Result.Error`; they do not wrap the call in `try/catch`.
  - `Throwable.toUserError()` in `domain/model/UserError.kt` is the one mapping from exceptions to what a user sees. Screens render a `UserError` (through `ErrorCard`); they do not inspect exception types.
  - Room `suspend` and `Flow` DAO methods and Retrofit `suspend` calls are already main-safe; do not wrap them in `withContext`.
- **Do** fail loudly on unexpected input. Throw (or return `Result.Error` at a use-case boundary) instead of defaulting, synthesizing placeholder values, or returning an empty result that hides the problem.
- **Don't** leave AI tells: KDoc blocks on internal helpers, `// Step 1:` scaffolding comments, options/params nothing passes, re-exported aliases, or dead branches "for future use." If a reviewer would ask "why is this here?", remove it.

### Function And File Size

Line counts are signals, not rules. Split when a unit becomes hard to review or mixes responsibilities.

- The bright line: if a function needs a section comment to stay readable, extract a named helper instead — that is a trigger, not a judgment call. Past roughly 30–40 lines, assume the function is doing more than one job.
- One responsibility per function. Name each extracted helper for its output so call sites read as a sentence.
- ViewModels may grow past 200 lines when they keep one screen's state; split out use cases when logic is shared or worth testing alone.
- Screen files can be larger than components, but new flows should extract private composables, state mappers, and ViewModel helpers instead of growing one composable indefinitely.
- Tests may be longer than production files when they cover many UI states.

## Layer Standards

### UI (Jetpack Compose)

Screens live in `ui/<feature>/` as `<Feature>Screen.kt` plus `<Feature>ViewModel.kt`; routes are in `ui/navigation/Screen.kt` and destinations in `ui/navigation/BrickognizeNavGraph.kt`. Styling is Material 3 through `ui/theme/`. Errors render through `ui/components/ErrorCard.kt`. Android and Compose rules live in `.claude/rules/android.md`, and design-quality review criteria in `.claude/rules/design-review.md`. The cross-cutting rules:

- **Thin screens.** A screen composable takes its ViewModel as a default parameter (`viewModel: XViewModel = hiltViewModel()`), collects state, and passes plain values and callbacks to stateless composables.
- **Pure mappers.** Turning domain models into display values is a pure function, testable without rendering.
- **One styling approach.** `MaterialTheme` and the color, type, and shape tokens in `ui/theme/`; screens do not hardcode colors or text sizes.
- **One component library.** Material 3 (`androidx.compose.material3`); do not mix in Material 2 components.
- **No IO in composables.** The ViewModel calls use cases or repositories and exposes the result as state.
- **Derived values, not effects.** Compute from state inline or with `remember(key)`; never copy state into a second `mutableStateOf` from a `LaunchedEffect`.
- **Placement.** Composables private to one screen stay in that screen's file as `private` functions; anything used by two screens moves to `ui/components/`.

### Data

- **Repositories** in `data/repository/` are the only callers of DAOs and `BrickognizeApi`. They map entities and DTOs to domain models, so neither leaks above them.
- **DAOs** use `:name` parameters in `@Query`, return `Flow` for reads the UI observes, and are `suspend` otherwise.
- **Never REPLACE into a parent table.** `parts`, `bin_locations`, and `scans` have children with `ON DELETE CASCADE`, so `OnConflictStrategy.REPLACE` silently deletes assignments and scan candidates. Insert if absent, then update the fields (`PartDao.insertPartIfAbsent` + `updatePartFields`), or use `@Upsert`.
- **Network.** `BrickognizeApi` is a Retrofit interface with the kotlinx.serialization converter; the base URL is a constant in `di/NetworkModule.kt`. DTOs live in `data/remote/dto/`.
- **Preferences** go through `data/prefs/AppPreferencesRepository.kt` (DataStore).
- Persisted models hold persisted data. Display strings and UI-only helpers stay in the UI.

## APIs And Data

### Migrations

Room migrations are `MIGRATION_X_Y` objects in `data/local/migrations/DatabaseMigrations.kt`, listed in `ALL_MIGRATIONS` and added in `di/DatabaseModule.kt`. Schemas export to `app/schemas/`. The step-by-step checklist is [`MIGRATION_GUIDE.md`](../MIGRATION_GUIDE.md).

- Schema and data changes go through a new migration; do not edit a migration that has shipped.
- Commit the exported schema JSON that the build writes; do not edit it by hand.
- Debug builds fall back to a destructive migration; release builds crash on a missing migration, on purpose.

## Testing Matrix

| Layer | Runner | Location | Mock at |
|-------|--------|----------|---------|
| Use cases, ViewModels, repositories, utils | JUnit 5, MockK, Turbine, Truth, `kotlinx-coroutines-test` | `app/src/test/`, mirroring `main` | Repositories, DAOs, `BrickognizeApi` |
| DAOs and repositories against a real database | JUnit 4, in-memory Room | `app/src/androidTest/.../data/` | Nothing below the database |
| Migrations | JUnit 4, `MigrationTestHelper` | `app/src/androidTest/.../data/local/DatabaseMigrationsTest.kt` | Nothing |
| Compose screens | JUnit 4, `createComposeRule()`, `HiltTestRunner` | `app/src/androidTest/.../ui/` | The screen's ViewModel (`mockk(relaxed = true)`) |

For what to test and how, use `.claude/rules/testing.md`. Test templates live in [`TESTING.md`](../TESTING.md).

Cross-cutting principles, whatever the layer:

- **Test logic at the lowest level.** Extract mappers, calculations, and branching into pure functions and test those directly. Do not render a screen just to reach logic that could be a testable function.
- **Assert the observable contract, not the implementation.** Tests should survive a refactor that preserves behavior. Avoid asserting internal call sequences, private state, or intermediate shapes the caller never sees.
- **Small functions make cheap tests.** If a unit is hard to test, that is usually a size/coupling signal — split the function rather than building elaborate test setup around it.
- **Skip tests that do not prove behavior.** Do not add a test just because code changed. If it only restates source, would pass whether or not anything works, or would not catch a regression a reviewer cares about, leave it out.
- **Import, don't copy.** Tests import the code under test from its source module; never paste a copy of production logic into a test file. Delete skipped tests and tests for removed code in the same change.

## Legacy And Intentional Inconsistencies

Agents should read this section before copying a nearby file.

When no row covers the case: match the file you are editing, use the canonical reference for new files, and do not migrate legacy code outside the task's scope.

| Area | Existing inconsistency | What to do |
|------|------------------------|------------|
| REPLACE writes | `PartDao.upsertPart` / `upsertParts`, `BinLocationDao.insertBinLocation`, and `ScanDao.insertScan` still use `OnConflictStrategy.REPLACE` on parent tables, and `ImportBinLocationsUseCase` calls `upsertParts` for parts that may already exist, which deletes their scan candidates | Do not call them for rows that may already exist, and add no new REPLACE writes; use insert-if-absent plus update |
| Cancellation | Most of the 19 broad `catch (e: Exception)` blocks in `main` wrap suspending calls and swallow `CancellationException`; only `ScanViewModel` rethrows it first | New code rethrows `CancellationException` before a broad catch; leave untouched code alone |
| Error messages | Some `Result.Error` messages embed `e.message` | New code maps errors with `toUserError()` |
| Dispatchers | `Dispatchers.IO` is hardcoded in `BrickognizeRepository`, `SubmitFeedbackUseCase`, and `UriFileConverter` | Match the file; do not convert to injected dispatchers piecemeal |
| State collection | Screens collect with `collectAsState()` | New screens use `collectAsStateWithLifecycle()` (`lifecycle-runtime-compose` is already a dependency); do not convert untouched screens |
| `modifier` parameters | Only the shared composables in `ui/components/` and `BrickognizeNavGraph` take a `modifier` | New reusable composables take `modifier: Modifier = Modifier` |
| IO in a composable | `ui/bins/BinsScreen.kt` reads the import file and writes the export file inside the composable | New file, database, and network work goes through the ViewModel |
| Entities above repositories | `ImportBinLocationsUseCase` builds `PartEntity` objects, and `ExportBinLocationsUseCase` calls `getAllPartEntities()` | New code maps entities to domain models inside the repository |
| Repository wiring | Repositories have `@Inject constructor` and are also `@Provides`-bound in `di/RepositoryModule.kt` | Match the existing pattern for a new repository until this is cleaned up |
| Use case return types | `DeletePartUseCase` and `DeleteBinLocationUseCase` return `Unit`; `SubmitFeedbackUseCase` returns `FeedbackResponseDto` | New write use cases return `Result` of a domain type |
| Imports | Several UI files use wildcard imports | Match the file |

## Anti-Patterns

| Avoid | Do instead |
|-------|------------|
| `OnConflictStrategy.REPLACE` on `parts`, `bin_locations`, or `scans` | Insert if absent plus field updates, or `@Upsert` |
| File, database, or network work inside a composable | A ViewModel call into a use case or repository |
| `android.util.Log` or `println` | Timber (`TIMBER_LOGGING_GUIDE.md`) |
| Showing `exception.message` to users | `toUserError()` and `ErrorCard` |
| Editing a shipped migration or a schema JSON by hand | A new `MIGRATION_X_Y` and the schema the build exports |
| `GlobalScope` or a `CoroutineScope(...)` nothing cancels | `viewModelScope`, or a scope the caller passes in |
| Copying a legacy pattern from the table above into new code | The canonical reference for that layer |
| `testTag` on production composables by default | Text and content descriptions first |

## Quick Copy-From Index

### UI

- `ui/history/HistoryScreen.kt` - screen that takes its ViewModel as a parameter and renders list state
- `ui/history/HistoryViewModel.kt` - `MutableStateFlow` UI state exposed with `asStateFlow()`
- `ui/scan/ScanViewModel.kt` - sealed UI state, and rethrowing `CancellationException`
- `ui/components/ErrorCard.kt` - rendering a `UserError`

### Domain And Data

- `domain/usecase/GetAllBinLocationsUseCase.kt` - `Flow` read use case
- `domain/usecase/AssignBinToPartUseCase.kt` - write use case returning `Result`
- `data/repository/BinLocationRepository.kt` - repository over a DAO
- `data/local/dao/PartDao.kt` - `insertPartIfAbsent` + `updatePartFields` instead of REPLACE
- `data/local/migrations/DatabaseMigrations.kt` - a migration and `ALL_MIGRATIONS`

### Tests

- `app/src/test/java/com/frootsnoops/brickognize/domain/usecase/GetAllBinLocationsUseCaseTest.kt` - use case test with MockK and Turbine
- `app/src/test/java/com/frootsnoops/brickognize/ui/history/HistoryViewModelTest.kt` - ViewModel test with a test main dispatcher
- `app/src/androidTest/java/com/frootsnoops/brickognize/ui/history/HistoryScreenTest.kt` - Compose UI test with a relaxed mock ViewModel
- `app/src/androidTest/java/com/frootsnoops/brickognize/data/repository/BinLocationRepositoryIntegrationTest.kt` - repository against in-memory Room
- `app/src/androidTest/java/com/frootsnoops/brickognize/data/local/DatabaseMigrationsTest.kt` - `MigrationTestHelper`

## Maintenance

When conventions change:

1. Update the area-specific rule if detailed examples live there.
2. Update this file only when the pattern is cross-cutting or belongs in the canonical copy-from index.
3. Keep `AGENTS.md` focused on commands, boundaries, and routing.
4. Keep `.claude/rules/coding-standards.md` as a short always-applied pointer, not a duplicate of this file.
