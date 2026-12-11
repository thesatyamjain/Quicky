# Contributing to Quicky

Thank you for contributing to **Quicky**!

## Development Setup
1. Install **JDK 17** and **Android SDK** (API 35/36).
2. Clone the repository and build with the included Gradle wrapper:
   ```bash
   ./gradlew testDebugUnitTest lintDebug assembleDebug
   ```
3. For signed release builds locally, copy `keystore.properties.example` to `keystore.properties` and configure your own keystore (never commit `.keystore`, `.jks`, or `keystore.properties`).

## Pull Request Checklist
- Keep changes focused and modular.
- Ensure `./gradlew testDebugUnitTest` and `./gradlew lintDebug` pass with zero errors.
- Add unit tests in `app/src/test/java/app/quicky/mobile/QuickyUnitTest.kt` for new engine or persistence logic.
- Do not add tracking SDKs, hardcoded secrets, or unnecessary dependencies.
