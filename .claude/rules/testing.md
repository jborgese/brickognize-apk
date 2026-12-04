---
paths:
  - "app/src/test/**/*.kt"
  - "app/src/androidTest/**/*.kt"
---

# Testing Standards

Apply when writing or reviewing tests. Cross-cutting principles (test logic at the lowest level, assert the observable contract, skip tests that do not prove behavior) and the runner and location for each layer live in `docs/CODING_STANDARDS.md` → Testing Matrix. Copyable templates are in `TESTING.md`.

## General

- Unit tests run on the JVM with JUnit 5, MockK, Turbine, Truth, and `kotlinx-coroutines-test`: `./gradlew testDebugUnitTest`. New ones go in `app/src/test/`, in the same package as the code under test.
- Instrumented tests run with JUnit 4 under `HiltTestRunner`, using Compose UI tests and `room-testing`: `./gradlew connectedAndroidTest`, or `./gradlew pixel6Api35DebugAndroidTest` headless. They go in `app/src/androidTest/`. They do not build on `main` until Hilt is upgraded; see `AGENTS.md` → Commands → Testing before relying on them.
- Unit tests use JUnit 5 (`org.junit.jupiter.api.Test`). JUnit 4 is on the unit-test classpath but the vintage engine is not, so a JUnit 4 `@Test` in `app/src/test/` compiles and silently never runs.
- Use the stack above and do not add a second one. Robolectric is declared in the build but unused; do not start using it without asking.
- Add or update tests in the same PR as the feature or fix. CI runs the unit tests but not the instrumented tests, so run those yourself.

## What to Test

- **Do** test business logic (mapping, sorting, validation, error mapping) in isolation.
- **Do** test each ViewModel's state: the initial state, the state after each user action, and the error state.
- **Do** test use cases for both `Result.Success` and `Result.Error`.
- **Do** test edge cases: null fields, empty lists, and duplicate labels.
- **Do** test Room queries, cascades, and migrations on a device, against an in-memory database or `MigrationTestHelper`.
- **Avoid** testing library internals (Retrofit, Room, Hilt); mock at the boundary instead.
- **Avoid** tests that do not prove behavior — restating source, asserting constants, or adding coverage for its own sake.
- **Avoid** tests for trivial pass-throughs with no branching.

## Mocking

- **Do** mock at the lowest useful boundary: DAOs and `BrickognizeApi` when testing repositories; repositories or use cases when testing ViewModels.
- **Do** use MockK: `mockk()`, `every` / `coEvery`, `verify` / `coVerify`. Call `clearAllMocks()` or `unmockkAll()` in `@AfterEach` when a file reuses mocks, as existing tests do.
- **Do** use `mockk(relaxed = true)` for the ViewModel a Compose UI test passes into its screen.
- **Avoid** mocking data classes, domain models, or the class under test. Build real instances instead.
- **Avoid** over-mocking. Prefer real logic behind mocked infrastructure.

## Structure And Assertions

- Name unit tests for behavior with backtick names (`` `emits error state when upload fails` ``) and a class-level `@DisplayName`, as sibling tests do. In `app/src/androidTest`, use `subject_condition_expected` names; backtick names with spaces fail to build there below minSdk 30, and this app's minSdk is 26.
- Structure each test as arrange-act-assert.
- Compare whole data classes or lists with one Truth assertion (`assertThat(state).isEqualTo(expected)`) rather than a run of single-field checks. Assert separate concerns separately (`isLoading`, `error`, and the content are different concerns).

```kotlin
@Test
fun `emits content after loading history`() = runTest {
    every { getScanHistoryUseCase(any()) } returns flowOf(listOf(historyItem))

    val viewModel = HistoryViewModel(getScanHistoryUseCase)
    testDispatcher.scheduler.advanceUntilIdle()

    assertThat(viewModel.uiState.value.historyItems).isEqualTo(listOf(historyItem))
}
```

## Coroutines And Flows

- **Do** run coroutine code with `runTest`. Set a `StandardTestDispatcher` as main in `@BeforeEach` (`Dispatchers.setMain`) and reset it in `@AfterEach` (`Dispatchers.resetMain`), as `HistoryViewModelTest` does.
- **Do** test flows with Turbine (`flow.test { assertThat(awaitItem()).isEqualTo(expected) }`) instead of collecting into a list.
- **Avoid** `Thread.sleep`, `delay`-based waits, and `runBlocking` in tests.

## Compose UI Tests

- **Do** render the screen with `createComposeRule()` and pass a relaxed mock ViewModel whose state flow you control, as `HistoryScreenTest` does.
- **Do** find nodes by text or content description first; use `testTag` only when nothing a user sees identifies the node.
- **Do** assert what a user sees and which ViewModel callback a click triggers; do not assert on composable internals.

## Room Tests

- **Do** build the database with `Room.inMemoryDatabaseBuilder` and close it in `@After`.
- **Do** test each migration with `MigrationTestHelper` and `runMigrationsAndValidate`, starting from the previous version's schema in `app/schemas/`.

## Avoiding Flaky Tests

- **Avoid** tests that depend on execution order or shared mutable state.
- **Avoid** tests that rely on timing; advance the test dispatcher instead.
- **Do** clean up mocks, the main dispatcher, and databases in teardown.
