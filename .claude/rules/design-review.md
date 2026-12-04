---
paths:
  - "app/src/main/java/**/ui/**/*.kt"
---

# Design-First Code Principles

Apply when writing or reviewing UI code: composables and ViewModels. Evaluate changes on design quality and change economics, not cosmetic cleanliness. Android and Compose rules live in `.claude/rules/android.md`.

**Primary question:** Does this change make the system easier or harder to evolve?

## Evaluation Criteria

1. **State ownership and locality**: Is state owned at the lowest reasonable level?
2. **Separation of UI from business logic**: Can logic run without rendering?
3. **Component responsibility clarity**: Does each composable have one clear purpose?
4. **Coupling and dependency direction**: Are composables coupled by intent or structure?
5. **Change locality**: How many files change when requirements evolve?

## Red Flags To Avoid

### Critical

- Business logic inside a composable body
- State duplicated across a ViewModel and composables, or across several composables
- Repository, database, or file calls from a composable — they belong in the ViewModel, which calls a use case or repository
- Business rules coupled to navigation or lifecycle callbacks

### Major

- Passing a whole ViewModel or `UiState` down through several levels of composables when each child needs two fields
- State hoisted to the screen when only one child needs it
- Composables tightly coupled to the shape of the screen's `UiState`
- Boolean flag explosions controlling behavior
- Conditional logic for one feature scattered across many composables

## Positive Patterns To Follow

- **State owned at the appropriate level** — an expandable card keeps its expanded flag in `remember { mutableStateOf(false) }` instead of lifting it to the ViewModel.
- **Pure business logic extracted from composables** — mapping domain models to display values lives in pure functions testable without rendering.
- **ViewModels own screen state** — a private `MutableStateFlow` exposed with `asStateFlow()`, as in `ui/history/HistoryViewModel.kt`; the screen only collects and renders it.

## Key Questions

When writing or reviewing code, ask:

1. Where is state owned? Does it belong there?
2. Can core logic be tested without rendering a composable?
3. If requirements change, how many files need updates?
4. Am I depending on stable abstractions or volatile implementation details?
5. Did I reduce complexity, or just move it to different files?
