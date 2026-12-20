# Zephyr Boreal

This is the native Android implementation of the Boreal application.

## Getting Started

To build this project, you must provide the API URLs in your `local.properties` file. This file is git-ignored and used for environment-specific configuration.

Add the following lines to your `local.properties` (create it if it doesn't exist in the project root):

```properties
BASE_URL_DEV="http://local-dev/..."
BASE_URL_PROD="https://api-url..."
```

## Release Build (Google Play)

Google Play accepts Android App Bundles (`.aab`), so build the `release` bundle:

```bash
./gradlew :app:bundleRelease
```

The bundle is written to `app/build/outputs/bundle/release/app-release.aab`, signed with the upload keystore, ready to upload to the Play Console.

Before building:
- Put `credentials.json` in the project root. The `release` build reads the signing details from it:
  ```json
  {
    "android": {
      "keystore": {
        "keystorePath": "credentials/android/keystore.jks",
        "keystorePassword": "...",
        "keyAlias": "...",
        "keyPassword": "..."
      }
    }
  }
  ```
  `keystorePath` is relative to the project root. `credentials.json` and the `credentials` folder are git-ignored, so neither is ever committed. Without `credentials.json` the bundle is still built, but **unsigned**, and Play will not accept it.
- Set `BASE_URL_PROD` in `local.properties` (see [Getting Started](#getting-started)). The release build uses it as `BASE_URL`; without it the app is built with the placeholder `MISSING_BASE_URL_PROD`.
- Increase `versionCode` (and update `versionName`) in `app/build.gradle.kts`. Play rejects an upload whose `versionCode` it has already seen.

## Code Quality

This project enforces strict coding standards using `ktlint` for formatting and `detekt` for static analysis.

### Linting Rules
- **Indentation**: 2-space indentation.
- **Style Guide**: [Official Kotlin Style Guide](https://kotlinlang.org/docs/coding-conventions.html) (modified for 2-space indentation).
- **Jetpack Compose**: Includes specialized rules for Composable naming, parameter ordering, and state management.
- **Commits**: Follows [Conventional Commits](https://www.conventionalcommits.org/en/v1.0.0/).

### Manual Commands
You can run the following commands to check or fix code quality issues:

- **Check Formatting**: `./gradlew ktlintCheck`
- **Auto-Fix Formatting**: `./gradlew ktlintFormat`
- **Static Analysis**: `./gradlew detekt`
- **Run All Checks**: `./gradlew ktlintCheck detekt`

## Testing

This project includes both local unit tests and instrumented (UI) tests.

### Running All Tests
To run both unit and instrumented tests (requires a connected device/emulator):
```bash
./gradlew test connectedCheck
```

### Local Unit Tests
Located in `app/src/test`. To run all unit tests:
```bash
./gradlew test
```
To run a specific test file:
```bash
./gradlew test --tests "com.zephyr.boreal.ExampleUnitTest"
```

### Instrumented (UI) Tests
Located in `app/src/androidTest`. Requires a connected device or emulator. To run all UI tests:
```bash
./gradlew connectedCheck
```
To run a specific test file:
```bash
./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.zephyr.boreal.MainActivityTest
```
