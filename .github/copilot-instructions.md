# GitHub Copilot Instructions

This file is the entry point for GitHub Copilot agents working in this repo. It stays thin; use it alongside:

- `AGENTS.md` for repo workflow, commands, boundaries, summary expectations, and routing
- `docs/CODING_STANDARDS.md` for canonical coding patterns
- `.claude/rules/*.md` for area standards; keep any Copilot-specific instruction mirrors under `.github/instructions/` in sync with the matching rule

## Primary References

- `AGENTS.md`
- `docs/CODING_STANDARDS.md`
- `.claude/rules/functional-programming.md`
- `.claude/rules/security.md`
- `.claude/rules/kotlin-standards.md`
- `.claude/rules/android.md`
- `.claude/rules/testing.md`
- `.claude/rules/design-review.md`
- `docs/specs/README.md`

## Repo Snapshot

- One Android app module, `:app`, in Kotlin with Jetpack Compose, Hilt, Room, Retrofit, and Coil. Build with `./gradlew` on JDK 17.
- Code is layered under `app/src/main/java/com/frootsnoops/brickognize/`: `ui/<feature>/` (screen + ViewModel), `domain/usecase/`, `domain/model/`, `data/repository/`, `data/local/` (Room), `data/remote/` (Retrofit), `di/`, and `util/`.
- Check `util/` and `ui/components/` before writing a helper or a shared composable.
- Copy new screens from `ui/history/`, new use cases from `domain/usecase/GetAllBinLocationsUseCase.kt`, and new repositories from `data/repository/BinLocationRepository.kt`.

## Working Guidance

- Prefer small, in-place completions that follow the surrounding file's existing pattern.
- Minimize the surface area of changes; only generate what directly supports the requested task.
- Reuse shared utilities and components before inventing new local abstractions.
- Do not add new dependencies without maintainer approval.
- Use `gh` by default for PRs, issues, checks, and other GitHub-hosted state.
- Name branches per `.claude/rules/github-operations.md`.
- When a rule file exists for the current area, follow it instead of duplicating its standards here.

## Quick Pointers

### UI

- Screens take their ViewModel as a default parameter (`hiltViewModel()`) and only render its `StateFlow` state; no IO in composables.
- Errors reach the screen as a `UserError` (from `toUserError()`) and render through `ErrorCard`.

### Data

- Never use `OnConflictStrategy.REPLACE` on `parts`, `bin_locations`, or `scans`; it cascade-deletes child rows. Insert if absent, then update.
- Any entity change needs a Room migration; follow `MIGRATION_GUIDE.md`.
- Log through Timber, never `android.util.Log` or `println`.

For questions, refer to `AGENTS.md` or ask a maintainer.
