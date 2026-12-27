# Contributing

## Building and testing

Run `./build-and-test` on Linux or macOS, or `build-and-test.cmd` on Windows (it needs Git for Windows).
It needs [Mise](https://mise.jdx.dev/), which installs JDK 25; the Maven wrapper downloads Maven itself.
It compiles and runs every test; it does not check formatting.
Run `./tidy-code` to format the code (palantir-java-format, through Spotless).

Test cases live in `src/test/cases`, in the [format defined by the specification](https://github.com/RiktigRefactor/riktigrefactor.spec/blob/main/test-case-format.md), with a `case.json` per case.
Every input and expected program is compiled and run, and edge cases must fail under a deliberately naive implementation.

`ExtractMethodEveryPlaceTests` tries Extract Method on every expression and short run of statements of the programs in `src/test/every-place` and of the case inputs, and checks that each accepted change keeps what the program prints and throws.
It is slow, so it runs only when `RIKTIG_EVERY_PLACE` is set: to `1` for everything, or to part of a path under `src/test`, such as `every-place`:

```bash
RIKTIG_EVERY_PLACE=every-place ./mvnw test -Dtest=ExtractMethodEveryPlaceTests
```

`mise run corpus` repeats the attacks of earlier adversarial passes; see [the attack corpus](docs/corpus.md).
It takes about ten minutes, so CI runs it every night instead of on every push.

## Publishing to npm

`npm/pack.js` makes `riktig-java`, which holds the jar and a launcher, and one `@riktigrefactor/java-<platform>-<arch>` package per platform, which holds a `jlink`ed Java runtime.
`npm/test-package.js` installs them and runs them; CI does that on Linux, macOS and Windows.
The Release workflow publishes them with [npm trusted publishing](https://docs.npmjs.com/trusted-publishers), only when run by hand with the repository variable `NPM_PUBLISH` set to `true`.

The first publication is by hand, because npm only lets a package that exists trust a workflow:

1. Create the npm organization `riktigrefactor`, and turn on two-factor authentication for your account.
2. Take the packages of the newest run of Release on `main`: `gh run download RUN_ID --pattern 'npm-*' --dir npm-packages`.
3. `npm login`, then publish the seven files, the platform packages first:
   `for f in npm-packages/*/riktigrefactor-java-*.tgz npm-packages/*/riktig-java-*.tgz; do npm publish "./$f" --access public --tag next; done`
4. Let the workflow publish from now on (needs npm 11.15 or later):
   `for p in riktig-java @riktigrefactor/java-{linux,darwin,win32}-{x64,arm64}; do npm trust github "$p" --repo RiktigRefactor/RiktigRefactor.Java --file release.yml --allow-publish; done`
5. `gh variable set NPM_PUBLISH --body true --repo RiktigRefactor/RiktigRefactor.Java`

## Citing the Java specification

Every test case lists the language-specification sections it covers in its `spec` field, written as `Java §<number> <title>`, for example `Java §6.4.1 Shadowing`.
The numbers and titles follow [The Java Language Specification, Java SE 25 Edition](https://docs.oracle.com/javase/specs/jls/se25/html/index.html).

## Commit messages

Commits use [Arlo's Commit Notation](https://github.com/RefactoringCombos/ArlosCommitNotation).

Uppercase intentions mean a user-facing change; lowercase means the change is not user-facing.
For example, `^ F` adds a feature users can see, and `. r` is a refactoring.

### Extension intentions

This project uses these [extension intentions](https://github.com/RefactoringCombos/ArlosCommitNotation/blob/main/Extension%20Intentions.md):

| Prefix | Name | Intention |
| --- | --- | --- |
| `t` | Test-only | Change automated tests without changing product code, such as adding an edge-case test. |
| `a` | Auto | Automatic formatting, code generation, or similar tasks. |
| `e` | Environment | Development setup and tooling changes that don't affect program behavior, such as CI, linting, and dependency-update configuration. |

Dependency updates use `^ r` for packages and SDKs, and `. e` for CI actions.
