# Ciel

![Ciel by haze waves banner](docs/assets/waves-banner.png)

**Ciel by haze** is a music player for Android and Android TV. The web player,
browser extension and Electron app live in
[Ciel-Desktop](https://github.com/diimhaze/Ciel-Desktop).

## Build

Install JDK 21 and Android SDK 37. From the repository root, run

```powershell
.\gradlew.bat :app:assembleProdDebug :tv:assembleProdDebug
.\gradlew.bat :shared:jvmTest :app:testProdDebugUnitTest :tv:testProdDebugUnitTest
```

The phone and TV projects live in `apps/android` and `apps/tv`. Shared Kotlin
code is in `shared/core` and `shared/ui`. The Go service is in `server`;
run `go test ./...` from that directory.

- [Release channels and signing](docs/RELEASES.md)
- [Build and configuration](docs/BUILD_AND_CONFIGURATION.md)
- [Listen Together and account server](server/README.md)
- [Third-party notices](THIRD_PARTY.md)

Ciel is not affiliated with YouTube or Google. Use in accordance with applicable
laws and service terms.

## License

GPLv3. See [LICENSE](LICENSE), [THIRD_PARTY.md](THIRD_PARTY.md), and the
component-specific license files.
