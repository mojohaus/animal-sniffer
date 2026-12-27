# Agent guide for animal-sniffer

## Modules

|             Module             |                              Contents                              |
|--------------------------------|--------------------------------------------------------------------|
| `animal-sniffer`               | The signature builder and checker; the only module with unit tests |
| `animal-sniffer-annotations`   | The `@IgnoreJRERequirement` annotation                             |
| `animal-sniffer-maven-plugin`  | The Maven goals, with the integration tests in `src/it`            |
| `animal-sniffer-enforcer-rule` | The Maven Enforcer rule, with its own integration tests            |
| `animal-sniffer-ant-tasks`     | The Ant tasks                                                      |
| `java-boot-classpath-detector` | Finds the boot class path of a given Java home                     |

## Build gates

- Main code must use the Java 8 API: mojo-parent sets `maven.compiler.release` to 8.
- On JDK 17+, `process-sources` formats Java (palantir-java-format) and Markdown locally and checks them when `CI` is set. Run `mvn spotless:apply` after Markdown edits.
- The plugin and the enforcer rule compile against the latest Maven 3.9.x (`mavenVersion`). The
  plugin declares a literal `<prerequisites><maven>3.9.0</maven>`; keep the two apart, so raising
  `mavenVersion` does not raise the prerequisite. Building the project itself needs Maven 3.9
  (`minimalMavenBuildVersion`).
- `.github/workflows/maven.yml` calls the MojoHaus `maven-verify.yml` workflow in `mojohaus/.github`.
  Branches in this repository build under the push event.

## Unit tests

For signature checks, test an API present in the selected signature and one introduced later. Name
the signature artifact.

- JUnit 5 only, in `animal-sniffer` (`SignatureCheckerTest`). The other modules are tested through
  integration tests.
- Prefer a unit test. Add an integration test only for what needs a real Maven build: toolchains,
  multi-module projects, dependency resolution or the plugin lifecycle.

## Integration tests

- The plugin's tests live in `animal-sniffer-maven-plugin/src/it`, one directory per test. They
  resolve from a local repository that the invoker plugin fills in `target/local-repo`, through
  `src/it/settings.xml`.
- Install the other modules first, then run a subset from the plugin module:

  ```shell
  mvn install -DskipTests -Dinvoker.skip
  cd animal-sniffer-maven-plugin
  mvn -P run-its verify -Dinvoker.test='fields,smoke-test,setup-*'
  ```

  `-Dinvoker.test` filters the `setup-*` projects too, so list the ones your tests need. `setup-parent`
  is the parent POM of the tests that use it.

- Keep fixtures independent. Invoker runs one test per core (`invoker.parallelThreads` 1C).

- The forked builds get `JAVA_TOOL_OPTIONS=-XX:TieredStopAtLevel=1 -XX:+UseSerialGC`, so every JVM
  prints a `Picked up JAVA_TOOL_OPTIONS` line on stderr.

- Write `verify.groovy` as `assert` statements. Invoker fails a script whose last expression is
  anything other than `true` or `null`, so a trailing `list.each { }` fails the test; use a `for`
  loop.

## Dependencies

- Deliberate pins in `.github/dependabot.yml`: the Maven artifacts stay below 3.10.0, the Maven
  3.9.x line being the plugin baseline.

## Documentation updates

Update affected docs in the same PR for user or contributor changes. Internal refactors need no docs.

- A new goal, parameter or default of the plugin: the mojo Javadoc, which becomes the goal page, and
  the goal list in `animal-sniffer-maven-plugin/src/site/markdown/index.md`.
- New or changed usage: the module's `usage` page and examples under its `src/site/markdown`. The
  pages are plain Markdown: in the first plugin declaration of a usage or index page write
  `<version><!-- latest release --></version>`, and leave the version out of other snippets.
- A page added, removed or renamed: the menu in that module's `src/site/site.xml`. Never rename a
  published page; its URL is linked from elsewhere.
- Keep requirements, build and release steps in `README.md`.
- Record new conventions, gates and fixtures here.

Check the result with `mvn site` and open `target/site/index.html`.

## Pull requests

- Pull requests are squash- or rebase-merged. Release Drafter builds the release notes from the
  titles and labels, so the title should describe the change for a user.

