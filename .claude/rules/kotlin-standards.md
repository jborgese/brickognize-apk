---
paths:
  - "**/*.kt"
---

# Kotlin Standards

Apply when writing or reviewing Kotlin. Android and Jetpack Compose rules live in `.claude/rules/android.md`. The agent comment policy applies here too: `docs/CODING_STANDARDS.md` → Write For Human Reviewers.

- **`val` by default.** Use `var` only for a value that is really reassigned, and keep it local. Avoid `lateinit` outside framework-injected fields and test setup.
- **Expose read-only types.** Hand out `List`, `Map`, `Flow`, and `StateFlow`; keep `MutableList` or `MutableStateFlow` private to the class that owns it.
- **Prefer expressions.** `if`, `when`, and `try` return values, so assign their result instead of declaring a variable and filling it in each branch.
- **Model a fixed set of states or outcomes as a `sealed` interface or class**, and match it with a `when` that has no `else` branch, so a new case is a compile error at every use. Use `data class` for values and `enum class` for plain constants.
- **Declare return types on public functions** and on properties that cross a layer or module boundary.
- **No global mutable state.** `object` is for stateless singletons; dependencies come in through constructors.
- **Keep domain logic free of framework types** so it runs and is tested on the plain JVM.
- **Match the surrounding file** for naming, imports, and formatting, and run the repo's formatter or linter (ktlint, detekt, spotless) if it has one.

## Null Safety

- Make a type nullable only when null is a real state. Handle null where it enters (an API response, a database row, an intent extra, a Java API) and pass non-null types inward.
- Do not use `!!` on a value that can actually be null. When non-null is an invariant, state it with `requireNotNull(value) { "why" }` for a bad argument or `checkNotNull(value) { "why" }` for bad state, so the failure says what broke.
- Do not chain `?.` and `?:` fallbacks onto values the types already guarantee, and do not hide an unexpected null behind a default value.

## Collections

Use standard-library operations for data transforms instead of loops that fill a mutable collection. Switch to `asSequence()` only for large collections or long chains.

| Instead of | Use |
|---|---|
| A loop adding keys to a set | `map { it.key }.toSet()` |
| A loop keeping the first item per key | `distinctBy { it.key }` |
| A loop filling a map keyed by a field | `associateBy { it.id }` |
| A loop appending to lists in a map | `groupBy { it.key }` |
| A loop summing | `sumOf { it.amount }` |
| Set intersection or difference by hand | `intersect` / `subtract` |
| Two `filter` calls with opposite conditions | `partition { ... }` |
| `filter { ... }.firstOrNull()` | `firstOrNull { ... }` |
| `map { ... }.filterNotNull()` | `mapNotNull { ... }` |

## Coroutines And Flow

- **Every coroutine has an owner.** Launch from a lifecycle-bound scope such as `viewModelScope`, or from a scope the caller passes in. Never `GlobalScope`, and never a `CoroutineScope(...)` that nothing cancels, other than one app-wide scope provided through dependency injection.
- **`suspend` functions are main-safe.** A function that blocks on disk, database, or network moves itself to the right dispatcher with `withContext`, so callers never have to. Library suspend functions, such as Room DAOs and Retrofit calls, are already main-safe; do not wrap them in `withContext`.
- **Never swallow `CancellationException`.** A broad `catch (e: Exception)` around suspending code also catches cancellation: rethrow it first (`catch (e: CancellationException) { throw e }`) or catch narrower types. `runCatching` catches it too, so do not wrap suspending calls in `runCatching` unless its failure branch rethrows `CancellationException`.
- **`Flow` for streams, `suspend` for one result.** Expose state that several observers share as a `StateFlow`, so collectors do not each restart the upstream work.
