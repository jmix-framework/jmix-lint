# AGENTS.md — Jmix Lint

Guidelines for AI agents working on **this repository**: Jmix Lint, a Gradle plugin that runs a
subset of the Jmix Studio inspections outside the IDE, for AI agents and CI.

Read [docs/DESIGN.md](docs/DESIGN.md) before changing behaviour. Update it when a decision changes.

## Module layout

| Module | Package | What it is |
|---|---|---|
| `jmix-lint-core` | `io.jmix.lint.core` | Analysis engine: rule API, findings, JSON/SARIF reporters, built-in rules. **No Gradle dependencies**, so a CLI or MCP server can reuse it. |
| `jmix-lint-gradle-plugin` | `io.jmix.lint.gradle` | Gradle plugin `io.jmix.lint`: the `jmixLint` task and the `jmixLint { }` extension. |

Build scripts are Kotlin DSL. Versions and coordinates live in [gradle.properties](gradle.properties).

## Rules and conventions

**Languages**
- Code in Kotlin. Docs, KDoc, comments and commit messages in English.
- Few comments: only where the code isn't obvious. KDoc only when a name doesn't explain itself.

**Engine (`jmix-lint-core`)**
- Keep external dependencies to a minimum: the engine runs inside users' Gradle builds, where every
  library can clash. Add one only after agreeing on it, and relocate it in the plugin's `shadowJar`
  like Javassist (see "Packaging" in the design doc).
- Rules read bytecode only through `ProjectClasses` (`io.jmix.lint.core.bytecode`). Never use
  `javassist.*` in rules; extend `ProjectClasses` instead.
- Rule IDs are the **Jmix Studio inspection short names** (e.g. `JmixEntityIdMissing`). Take the name
  and description from `jmix-studio.xml` / `jmix-flowui.xml` in the Studio repo.
- Classes may be **enhanced**: always for other modules and jars, and for the module itself on Jmix
  2.x, which enhances in place. `ClassInfo` already drops most generated members; a rule about methods
  enhancement can add (`equals`, `hashCode`, `toString`, `writeObject`, `readObject`) must also check
  `context.sources.declares(...)` for enhanced classes. See "Build integration" in the design doc.
- A rule must never fail the whole run. Report findings; let the engine record unexpected exceptions.
- New rules start with `WARNING` severity; moving to `ERROR` happens in a later release (see "Running
  with `check`" in the design doc). The same applies when a rule starts reporting more cases.
- Every rule needs tests with **both Java and Kotlin** fixtures when it reads user code.
- Rules live in `io.jmix.lint.core.rules.<area>` and are registered in `BuiltInRules`. Copy the logic and
  message from the Studio inspection; note any deliberate difference in the design doc.

**Rule tests**
- Fixtures are ordinary test sources in `io.jmix.lint.fixtures.<package>`, under both `src/test/java`
  and `src/test/kotlin` (Kotlin class names end in `Kt`, since both languages share the package).
- Mark every line where a finding is expected with `// expect: <RuleId>`, then call
  `RuleFixtures.assertMatchesExpectations(rule, "<package>")`. It checks files, lines and counts.
- Jmix annotations are stubbed under `src/test/java/io/jmix/core/...` with the real names and members;
  JPA and Bean Validation come from their real jars. Add a stub when a rule needs a new Jmix type.
- Report file paths relative to the **root** project, with `/` separators: use
  `LintContext.relativePath`, which adds the module's directory.

**Gradle plugin (`jmix-lint-gradle-plugin`)**
- Tasks must stay **cacheable and configuration-cache compatible**: typed task classes with annotated
  properties, values wired at configuration time, no `Project` access in task actions.
- Declare **every** file and setting a task reads as an input; otherwise cached or up-to-date
  results go stale.
- `jmixLint` depends on the compile tasks only. Never make it depend on `classes`: that triggers
  entity enhancement.
- Plugin code is compiled with `kotlin-dsl`, so `Action` lambdas use an implicit receiver (`this`),
  not `it`.
- The plugin ships as one shaded jar (Shadow plugin). TestKit tests run against that jar, so a missing
  relocation or a bundled Kotlin stdlib shows up there.

## Build and test

Requires JDK 17+. Some plugin tests (`JavassistIsolationTest`, the entity report test) download
from Maven Central.

```bash
./gradlew build                                   # compile + all tests
./gradlew :jmix-lint-core:test                    # engine unit tests
./gradlew :jmix-lint-gradle-plugin:test           # TestKit functional tests
./gradlew :jmix-lint-gradle-plugin:test --tests "*JmixLintPluginFunctionalTest*"
```

Try the plugin on a Jmix project without publishing it: in the project's `settings.gradle`, add
`pluginManagement { includeBuild("/path/to/jmix-lint") }`, then apply `id 'io.jmix.lint'`.

## Before you finish

- Run the tests of the modules you changed.
- Update `docs/DESIGN.md` and this file if behaviour, layout or conventions changed.
