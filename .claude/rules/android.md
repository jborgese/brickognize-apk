---
paths:
  - "app/src/**/*.kt"
  - "app/src/main/AndroidManifest.xml"
  - "app/src/main/res/xml/*.xml"
  - "app/proguard-rules.pro"
  - "app/build.gradle.kts"
  - "build.gradle.kts"
---

# Android Standards

Apply when writing or reviewing Android app code: Jetpack Compose UI, ViewModels, repositories, Room, Hilt modules, and the manifest. Language rules live in `.claude/rules/kotlin-standards.md`, design-quality criteria in `.claude/rules/design-review.md`, test guidance in `.claude/rules/testing.md`, and the security baseline in `.claude/rules/security.md`.

## Before Writing

- **Read the versions in the build files.** Check the Android Gradle Plugin, Kotlin, the Compose BOM, and each library's version, in the version catalog (`gradle/libs.versions.toml`) if the repo has one, otherwise in the build scripts. Use an API only if the installed version has it, and do not upgrade a library as a side effect.
- **Add a dependency the way the repo already does**, through the version catalog if there is one, otherwise next to the existing declarations. The Compose compiler plugin shares Kotlin's version. KSP before 2.3.0 is tied to one Kotlin version (`<kotlin>-<ksp>`); later releases support a range. Check compatibility before bumping any of them.
- **Build and test with the Gradle wrapper** (`./gradlew`), on the JDK the build expects.

## App Layers

- **Dependencies point inward.** The UI (composables and ViewModels) depends on use cases or repositories; repositories depend on data sources (DAOs, API services, DataStore). Nothing below the UI imports UI classes.
- **A repository is the single source of truth for its data.** It maps between storage or network types and domain models; entities and DTOs do not leak above it.
- **Use cases hold logic that is shared or worth testing on its own**, one public operation each (`operator fun invoke`). Do not add a use case that only forwards to a repository, unless the repo routes every call through one.
- **Reads that the UI observes return `Flow`**, so the screen updates when the data changes. Writes are `suspend` functions.

## ViewModels And UI State

- **One ViewModel per screen**, holding the screen's state as a `StateFlow`: a private `MutableStateFlow` exposed with `asStateFlow()`, or a flow built with `stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue)`.
- **State is a type.** Use a `data class` when the fields vary independently, and a `sealed interface` when the states exclude each other (loading, content, error). Update with `_state.update { it.copy(...) }`, not by reading `.value` and writing it back.
- **No UI or `Context` types in a ViewModel.** Expose data; the screen turns it into text and layout.
- **Errors reach the screen as state**, mapped to a user-facing message in one place. Never show a raw exception message.
- **One-off events** (navigate, show a snackbar) are state the screen consumes and then clears. Channels and flows without replay do not guarantee delivery when the ViewModel outlives the UI, so do not add new ones for events.
- **`viewModelScope` is for work the screen started.** Work that must outlive the screen goes to WorkManager or to the app-wide scope the DI graph provides.

## Composables

- **Screens are thin.** A screen composable takes its ViewModel as a default parameter (`viewModel: XViewModel = hiltViewModel()`) so tests can pass their own, collects its state, and hands plain values and callbacks to stateless content composables.
- **Collect with `collectAsStateWithLifecycle()`**, so collection stops when the screen is not visible.
- **Hoist state.** A reusable composable takes its values and `onX` callbacks as parameters and owns no business state. Only UI-element state (expanded, scroll position) stays inside it, in `remember` or `rememberSaveable`.
- **Every reusable composable takes `modifier: Modifier = Modifier`** as its first optional parameter and applies it to its root.
- **No IO in composables.** File, database, and network work goes through the ViewModel.
- **Side effects run in effect handlers:** `LaunchedEffect` keyed on the values that should restart it, `DisposableEffect` for anything that needs cleanup, and `rememberCoroutineScope` for work a click starts. Never launch work from the composable body.
- **Derive, do not sync.** Compute values from state inline or with `remember(key) { ... }`. Use `derivedStateOf`, inside `remember`, only when the inputs change more often than the result. Do not copy state into a second `mutableStateOf` and keep it in step with an effect.
- **Text comes from string resources** (`stringResource`), and every image or icon that carries meaning has a `contentDescription`.
- **Lazy lists use stable keys:** `items(list, key = { it.id })`.

## Room

- **Queries bind parameters.** Use `:name` placeholders in `@Query`. Never build SQL from strings that contain user values, including for `@RawQuery`.
- **Every schema change ships a migration.** Changing an entity means bumping the database version, adding a `Migration` or `AutoMigration`, committing the exported schema JSON, and adding a migration test. Never edit a migration that has shipped. Destructive fallback (`fallbackToDestructiveMigration`) is for debug builds at most.
- **Do not REPLACE into a table that other tables reference with `ON DELETE CASCADE`.** `OnConflictStrategy.REPLACE` deletes the old row before inserting the new one, and the cascade silently deletes its children. Insert with `IGNORE` and then update, or use `@Upsert`.
- **Multi-step writes run in a transaction** (`@Transaction`, or `withTransaction`).
- **DAO methods return `Flow` or are `suspend`.** Never query on the main thread.

## Dependency Injection (Hilt)

- **Constructor injection first.** Classes the app owns get `@Inject constructor`. Bind an interface to its implementation with `@Binds`, and use `@Provides` only for types the app does not own (Retrofit, Room, OkHttp) or that need builder setup.
- **Scope on purpose.** `@Singleton` for shared state and expensive clients; no scope for stateless classes.
- **Inject dispatchers** (a `CoroutineDispatcher` with a qualifier) instead of calling `Dispatchers.IO` directly, so tests can swap them. Where the repo does not do this yet, match it rather than converting code outside the task.

## App Security

These apply the baseline in `.claude/rules/security.md` to an Android app.

- **Everything in the APK is public.** API secrets, signing passwords, and private keys never go in source, `BuildConfig`, resources, or assets, because anyone can unpack the app. Signing credentials stay out of git, in a git-ignored properties file, the environment, or CI secrets.
- **Components are private unless public on purpose.** Set `android:exported` on every activity, service, receiver, and provider, and export only what another app must start. Every intent extra, deep link, and shared file is untrusted input.
- **Ask for the fewest permissions**, with `maxSdkVersion` on any that only old Android versions need, and request runtime permissions where the feature uses them.
- **Share files through a `FileProvider`** whose paths cover only the directory being shared. Never share `file://` URIs or the whole cache or files directory.
- **Validate imported data** (picked files, backups, pasted text) before it reaches the database: size limits, required fields, and allowed URL schemes.
- **Network traffic is HTTPS.** Release builds do not allow cleartext or trust user-added certificate authorities, and nothing disables certificate checks to get past an error.
- **Release logs carry no request bodies, tokens, images, or personal data.** Verbose HTTP logging, such as an OkHttp logging interceptor at `BODY` level, is for debug builds only.
- **Keep R8 working.** When release builds are minified, a class read by reflection needs a keep rule unless its library ships one. Build and run a release variant after adding a reflection-based library or a keep rule.

## Checks And Tooling

- After changing Android code, run the unit tests and Android Lint (`./gradlew lint` or a variant task such as `lintDebug`), plus the repo's formatter or static analysis if it has one. Fix what they report instead of adding a suppression.
- When a change touches Room, migrations, or UI behavior, also run the instrumented tests (`connectedAndroidTest` or the repo's Gradle Managed Device task).
