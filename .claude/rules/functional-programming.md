# Functional Programming & Clean Code

Prefer a functional style and keep logic where the data lives.

## Prioritize functional programming

- Favor pure functions, immutability, and composition over mutation and side effects.
- Use declarative transforms (`map`/`filter`/`associateBy`/`groupBy` and the other standard-library operations in `.claude/rules/kotlin-standards.md`) instead of imperative loops with accumulator mutation.
- Keep side effects (I/O, network, logging) at the edges; keep the core transform pure.
- Return new values rather than mutating arguments or shared state.

```kotlin
// ❌ imperative + mutation
val binsById = mutableMapOf<Long, BinLocation>()
for (entity in entities) binsById[entity.id] = entity.toDomain()

// ✅ declarative + pure
val binsById = entities.associate { it.id to it.toDomain() }
```

## Avoid feature envy

A function that reaches deep into another object's internals to make decisions belongs closer to that object. Move the behavior to where the data lives, or expose a focused helper.

```kotlin
// ❌ feature envy: reaching into the scan's internals at each call site
val topName = scan.candidates.maxByOrNull { it.score }?.item?.name

// ✅ ask the owning type for what you need
val topName = scan.topCandidateName()
```

## Avoid code smell

- No duplicated logic — extract a single, well-named helper (e.g. `getPartById(id)` instead of repeating `getPartsByIds(listOf(id)).firstOrNull()` at each call site).
- Functions do one thing; split long functions and deep nesting.
- Name by intent. Avoid flag/boolean params that fork behavior — prefer distinct functions.
- Don't add narration comments; let names carry meaning.
- Smallest change that meets the request; don't expand scope or add speculative abstractions.
