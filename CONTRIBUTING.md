# Contributing to SunnahApp

Thank you for considering contributing to SunnahApp! May Allah reward you for any beneficial contribution. We welcome contributions of all kinds:

- App interface translations
- Bug reports and error reports
- Feature requests
- Code contributions
- Documentation improvements
- Design suggestions

## Before You Start

- **Codebase**: SunnahApp is an Android app written in Kotlin with Jetpack Compose. All code contributions must be written in Kotlin.
- **Code Style**: Follow the [Kotlin Coding Conventions](https://kotlinlang.org/docs/coding-conventions.html) and the [Android Kotlin Style Guide](https://developer.android.com/kotlin/style-guide). Keep code clean, readable, and easy to change. Prefer the smallest clear solution, match existing project patterns, and avoid unnecessary abstractions.
- **Performance**: SunnahApp must stay fast and light on low-end phones. Keep changes mindful of memory and frame times. Treat memory use and jank as bugs. Derive cache, paging, buffer, and batch sizes from `DeviceProfile.of(context)` instead of hardcoding them.
- **Persisted keys**: Treat backup JSON fields, settings paths, preference keys, `@SerialName` values, and enum names as a stable contract. Add new keys instead of renaming or removing existing ones.

## Getting Started (Code)

1. Fork the repository and clone it locally.
2. Open the project in Android Studio with JDK 17 and the Android SDK configured (`compileSdk` 37, `minSdk` 24).
3. Create a new branch for your changes.
4. Make your changes. For a debug build, run `./gradlew :app:assembleDebug`. Run relevant tests, for example `./gradlew :app:testDebugUnitTest`, to verify nothing is broken.
5. Commit your changes with clear, descriptive messages.
6. Push to your fork and open a pull request explaining what changed and why.

Gradle sync sets `core.hooksPath` to `.githooks` when that path is unset. The pre-commit hook checks `strings.xml` format modifiers and inventory JSON files.

Room SQL migrations for the user database can be checked with:

```bash
python3 scripts/test_user_db_migration.py
```

On Linux JVM unit tests, `BundledSQLiteDriver` fails to load, so use that script for migration checks.

## App Translations

App interface translations are hosted on Weblate. You can improve existing translations or request a new language at [Weblate](https://hosted.weblate.org/projects/sunnahapp/#languages). You can also send a pull request that updates files under `app/src/main/res/values-*/strings.xml`.

<a href="https://hosted.weblate.org/projects/sunnahapp/#languages">
<img src="https://hosted.weblate.org/widgets/sunnahapp/-/horizontal-auto.svg" alt="Translation status" />
</a>

When editing `strings.xml`:

- Use numbered format modifiers such as `%1$s`, `%2$d`, and `%1$d%%`
- Escape apostrophes as `\'`
- Use language-appropriate `<plurals>` quantities
- Keep keys generic and reusable when the meaning matches (`cancel`, `delete`, `settings`, `search`)
- Use `snake_case` for new keys
- Keep translations natural, concise, and context-aware, with each language's standard Islamic and Hadith terminology
- For Hindi (`values-hi/`), prefer everyday conversational Hindi and commonly understood UI and Islamic terms
- Use Android legacy resource qualifiers where required, such as `values-in/` for Indonesian

## Reporting Issues

Use the [GitHub issue templates](https://github.com/AlfaazPlus/SunnahApp/issues/new/choose) to report bugs, flag errors in the app, request features, or ask questions.

## Community

Join the discussion on [Discord](https://discord.com/invite/vtutnwzxRb), [Matrix](https://matrix.to/#/#AlfaazPlus-ot:matrix.org), or [Telegram](https://t.me/thequranapp).
