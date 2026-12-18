# AGENTS.md — Jmix Lint

Guidelines for AI agents working on **this repository**: Jmix Lint, a Gradle plugin that runs a
subset of the Jmix Studio inspections outside the IDE, for AI agents and CI.

Read [docs/DESIGN.md](docs/DESIGN.md) before changing behaviour. Update it when a decision changes.
Known problems that aren't fixed yet are in [docs/REVIEW.md](docs/REVIEW.md); delete an item there when
you fix it.

## Module layout

| Module | Package | What it is |
|---|---|---|
| `jmix-lint-core` | `io.jmix.lint.core` | Analysis engine: rule API, findings, JSON/SARIF reporters, built-in rules. **No Gradle dependencies**, so a CLI or MCP server can reuse it. |
| `jmix-lint-gradle-plugin` | `io.jmix.lint.gradle` | Gradle plugin `io.jmix.lint`: the module tasks `jmixLint`, `jmixLintAnalyze` and `jmixLintBaseline`, the root tasks `jmixLintAll`, `jmixLintAnalyzeBuild` and `jmixLintBaselineAll`, and the `jmixLint { }` extension. |

Build scripts are Kotlin DSL. Versions and coordinates live in [gradle.properties](gradle.properties).

## Rules and conventions

**Languages**
- Code in Kotlin. Docs, KDoc, comments and commit messages in English.
- Few comments: only where the code isn't obvious. KDoc only when a name doesn't explain itself.
- Every `.kt`, `.java` and `.kts` file, test fixtures and stubs too, starts with the Apache License 2.0 header
  that the others have (`Copyright 2026 Haulmont.`), then a blank line.

**Engine (`jmix-lint-core`)**
- Keep external dependencies to a minimum: the engine runs inside users' Gradle builds, where every
  library can clash. Add one only after agreeing on it, and relocate it in the plugin's `shadowJar`
  like Javassist (see "Packaging" in the design doc).
- Rules read bytecode only through `ProjectClasses` (`io.jmix.lint.core.bytecode`), method bodies
  through `ClassInfo.instructions` (with the receiver and arguments of each call, and the lambdas
  created) or `ProjectClasses.bodyInstructions` (a method with its lambdas and anonymous classes), the
  classes of the compile classpath through `context.classpathIndex` (`scopeClasses`, `scopeSubclasses`,
  `scopeEntities`: the module and its classpath, as Studio's resolve scope), resources through `context.resources` (XML and `.properties` with
  positions and comments), and Java/Kotlin sources through `context.sources` (`SourceLocator`, backed by
  the tokenizer and declaration outline in `io.jmix.lint.core.source`). Never use `javassist.*` or parse
  files in rules; extend those classes instead.
- Studio's entity model is ported to `io.jmix.lint.core.jmix`: attributes (`EntityAttributes.kt`),
  column names (`EntityColumns.kt`), instance names (`InstanceNames.kt`), data stores and mandatory
  attributes (`Entities.kt`), traits (`EntityTraits.kt`), built-in fetch plans and fetch plan property
  references (`FetchPlans.kt`); resource role policies are read by `ResourceRoles.kt`. Rules reuse and
  extend these instead of deriving the model again.
- Annotations kept in the source only, such as Lombok's, are read from the declaration in the source
  outline (`context.sources.declaration(...)`), and resolved with `SourceOutline.refersTo`.
- Build every location with `context.locate(...)`: for a class or member, an instruction, a string
  literal in a class (`locateString`), an annotation of a class or member and one of its arguments
  (`locateAnnotation`, with an index for a repeated annotation), an identifier in a declaration
  (`locateIdentifier`, such as a type), or an XML element or attribute. That gives findings a line and
  column, and lets suppression markers apply.
- Suppressions follow IntelliJ IDEA exactly (`io.jmix.lint.core.suppression.InSourceSuppressions`; see
  "Suppressions" in the design doc). The engine applies them after the rules; rules don't check them.
- Both modules compile at Kotlin **API and language version 2.0**: the plugin runs on the Kotlin
  standard library of the user's Gradle, which can be much older than the one we build with. Don't
  raise it without raising the minimum Gradle version (see "Packaging" in the design doc).
- Rule IDs are the **Jmix Studio inspection short names** (e.g. `JmixEntityIdMissing`). Take the name
  and description from `jmix-studio.xml` / `jmix-flowui.xml` in the Studio repo. A rule with no Studio
  inspection behind it gets an ID starting with `JmixLint` (e.g. `JmixLintMalformedXml`).
- A rule that reads a new kind of XML file adds its root element to `MalformedXmlRule`, so a file that
  can't be parsed is reported instead of skipped.
- Classes may be **enhanced**: always for other modules and jars, and for the module itself on Jmix
  2.x, which enhances in place. `ClassInfo` already drops most generated members; a rule about methods
  enhancement can add (`equals`, `hashCode`, `toString`, `writeObject`, `readObject`) must also check
  `context.sources.declares(...)`. The members Kotlin generates (a `data class`'s `equals()`, `copy()`
  and so on) have no line numbers and are dropped from enhanced classes only, so a rule about code the
  developer wrote checks `declares(...)` or skips instructions without a line. See "Build integration"
  in the design doc.
- Messages are Studio's. When a message doesn't say what a fix needs (valid values, full class names,
  the exact key or file), the finding gets a `hint` instead (`Problem`, `Hints.alternatives`,
  `TargetHints`); see "Hints" in the design doc. Don't change the message for that.
- A rule must never fail the whole run. Report findings; let the engine record unexpected exceptions.
- Severity says what the finding does at runtime (see "Severity" in the design doc): `ERROR` only where
  Jmix's source shows that it throws, with a fixture; `WARNING` where the application works wrongly or that
  isn't sure; `INFO` where nothing changes. A rule that checks several things passes `severity` per finding
  (`Problem.severity`), and `RuleInfo.defaultSeverity` is the worst. `SeveritiesTest` lists every rule.
- Every rule needs tests with **both Java and Kotlin** fixtures when it reads user code. Kotlin
  compiles differently (final methods, lambdas, inlined `forEach`, `object` fields), so check both.
- Port only inspections that find Jmix-specific defects; generic Java style checks are out of scope.
- Rules live in `io.jmix.lint.core.rules.<area>` and are registered in `BuiltInRules`. Copy the logic and
  message from the Studio inspection; note any deliberate difference in the design doc.

**Rule tests**
- Fixtures are ordinary test sources in `io.jmix.lint.fixtures.<package>`, under both `src/test/java`
  and `src/test/kotlin` (Kotlin class names end in `Kt`, since both languages share the package).
- Resource fixtures (XML, `.properties`) go under `src/test/resources/io/jmix/lint/fixtures/<package>/`.
- Mark every line where a finding is expected with `expect: <RuleId>` in a comment (`// expect: ...`,
  `<!-- expect: ... -->`; several per line are fine). In `.properties` files, where a comment can't share
  the line, put `# expect-next: <RuleId>` on the line before. Mark a finding that a suppression marker
  in the fixture suppresses with `expect-suppressed: <RuleId>`. Then call
  `RuleFixtures.assertMatchesExpectations(rule, "<package>")`. It checks files, lines and counts, of
  reported and of suppressed findings.
- Suppression cases live in the `suppression` fixture package (`SuppressionRulesTest`); outline cases in
  `SourceOutlineTest`, location cases in `SourceLocatorTest` (`locations` fixtures).
- Jmix, Spring and Vaadin types are stubbed under `src/test/java` with the real names and members;
  JPA and Bean Validation come from their real jars. Add a stub when a rule needs a new type.
- Report file paths relative to the **root** project, of the outermost build in a composite, with `/`
  separators: use `LintContext.relativePath`, which adds the module's directory. Baselines store paths
  relative to the module's directory instead, so that they match from a composite too.

**Gradle plugin (`jmix-lint-gradle-plugin`)**
- Tasks must stay **cacheable and configuration-cache compatible**: typed task classes with annotated
  properties, values wired at configuration time, no `Project` access in task actions.
- Declare **every** file and setting a task reads as an input; otherwise cached or up-to-date
  results go stale.
- Two tasks: `jmixLintAnalyze` runs the rules and writes their result (cacheable, prints nothing);
  `jmixLint` applies the baseline, writes the reports, prints the findings and fails the build, on every
  run. Keep it that way: output printed by a cacheable task is lost when the task is up to date or comes
  from the build cache. Whatever `jmixLint` shows must be in the JSON report. `jmixLintBaseline` writes the
  baseline from the analysis result (see "Baseline" in the design doc).
- `jmixLintAnalyze` depends on the compile tasks only. Never make it depend on `classes`: that triggers
  entity enhancement.
- Tasks of other plugins are looked up by name inside a provider, never while a task is being
  configured: they may not be registered yet.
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

## Releasing

The plugin is published as the `io.jmix` plugin is: to the Gradle Plugin Portal, and optionally to the
Jmix repository. The version comes from `gradle.properties`; pass a fixed one for a release, since the
Portal refuses `-SNAPSHOT` versions.

```bash
# The Portal: the API key of the account that owns the io.jmix namespace, as GRADLE_PUBLISH_KEY and
# GRADLE_PUBLISH_SECRET, as -Pgradle.publish.key/-Pgradle.publish.secret, or saved by ./gradlew login
./gradlew build publishPlugins -Pversion=0.1.0
./gradlew publishPlugins -Pversion=0.1.0 --validate-only   # checks with the Portal, publishes nothing

# The Jmix repository, with the properties of the io.jmix plugin's build
./gradlew publish -PjmixUploadUrl=... -PjmixUploadUser=... -PjmixUploadPassword=...
```

Only `jmix-lint-gradle-plugin` is published: its jar bundles the engine (see DESIGN.md, "Packaging").

## Before you finish

- Run the tests of the modules you changed.
- Update `docs/DESIGN.md` and this file if behaviour, layout or conventions changed.
