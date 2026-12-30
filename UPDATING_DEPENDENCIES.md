# Updating dependencies

Dependabot (`.github/dependabot.yml`) updates the Maven dependencies, plugins and wrapper, the GitHub Actions, the npm tools, the .NET tools, and the .NET SDK in `global.json`.
Update these by hand:

- Java and Node in `.mise.toml`, then run `mise lock` to regenerate `mise.lock`.
  A new Java feature release also means `maven.compiler.release` in `pom.xml`, and the Java SE edition cited in `CONTRIBUTING.md` and the test cases.
- The npm version in `.github/workflows/release.yml`, which publishes with it.
- `palantirJavaFormat` version in the Spotless configuration in `pom.xml`.
- A new major version that moves to a different Maven group ID, as Jackson 3 did.
