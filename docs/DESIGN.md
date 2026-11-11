# Jmix Lint — design

Status: early design. Decisions below are agreed; open questions are listed at the end.

## Goal

A command-line equivalent of part of the Jmix Studio inspections, so that AI agents and CI can check
Jmix projects without an IDE. It complements Studio rather than replacing it: Studio keeps instant,
in-editor feedback and quick fixes.

Scope of the first versions:

- Jmix 2.x+ projects (Flow UI). Classic UI (Jmix 1.x) checks are out of scope.
- Java and Kotlin application code, plus Jmix XML (view descriptors, fetch plans, menu).
- Reporting only. Automatic fixes may come later.

## Approach

**Gradle plugin `io.jmix.lint`, written in Kotlin.** Jmix projects already build with Gradle and the
`io.jmix` plugin, and agents already run Gradle to compile and test. The analysis engine lives in its
own module without Gradle dependencies, so a CLI or MCP server can reuse it later.

What the engine reads:

| Input | Used for | How |
|---|---|---|
| Compiled classes, **before** entity enhancement | Entity, controller, role, repository rules; code patterns | Bytecode, read with Javassist (Java and Kotlin compile to the same format) |
| XML descriptors, `fetch-plans.xml`, `menu.xml` | Descriptor, fetch plan and menu rules | StAX parser that keeps line/column |
| Source files | Only where bytecode can't help (e.g. Lombok annotations, which have source retention) | Light parsing |

Alternatives considered:

- **Headless IntelliJ / Qodana with the Studio plugin** reuses the existing inspections, but every
  run starts an IDE, imports the Gradle project and builds indexes. Too slow for an agent's edit loop.
- **OpenRewrite** covers Java, Kotlin and XML in one model and has fix recipes, but every rule and
  Jmix's project model would have to be rewritten on top of it. Possible later, for fixes.
- **Runtime verifier** (start the app in a test context, force registries to load, open views):
  matches framework semantics exactly but needs Spring startup. Complementary; belongs to the
  framework team. The task name `jmixVerify` is reserved for it.

## Build integration

How the `io.jmix` plugin enhances entities **since Jmix 3.0** (separate directory introduced in jmix
commit `d1b7cfa`, issue #5349, first released in `v3.0.0-RC1`; described as of commit `fb97bd3`):

- `compileJava`, `compileKotlin` and `compileGroovy` all write to `build/classes/java/<sourceSet>`
  (the plugin redirects Kotlin and Groovy output there). These classes are **raw**.
- `enhanceJmixMain` (`EnhancingTask`, cacheable, configuration-cache compatible) copies them to
  `build/classes/jmix/main`, runs EclipseLink weaving in a child JVM per data store, then the Jmix
  enhancing steps.
- `sourceSets.main.output.classesDirs` is replaced by the enhanced directory and `classes` depends on
  `enhanceJmixMain`. Tests, jars and other modules see enhanced classes only.

Consequences for `jmixLint`:

- Read `sourceSets.main.java.classesDirectory` (raw), **never** `sourceSets.main.output.classesDirs`.
- Depend on the compile tasks only, never on `classes`, so linting doesn't trigger enhancement.
- Classes of other modules and add-on jars on the compile classpath **are** enhanced.
- Add-on entities can be listed without scanning: add-on jars contain generated `persistence.xml`.

**Jmix 2.x is different:** the plugin enhances the classes **in place** in `build/classes/java/main`,
inside `compileJava` (or, in later 2.x versions, an `enhanceJmixMain` task writing to the same
directory). There is no raw copy, so on 2.x `jmixLint` reads enhanced classes, and compiling includes
enhancement. `jmixLint` also declares `mustRunAfter(enhanceJmixMain)`, so it never reads the directory
while enhancement rewrites it.

So the class model always drops what enhancement adds (`ClassInfo.isEnhanced` detects it by the
`JmixEntityEntryEnhanced`, `JmixSettersEnhanced` or EclipseLink `PersistenceWeaved` interfaces):

- fields and methods named `_persistence_*`, `__*` or `_jmix*`;
- methods without line numbers: the enhancer (Javassist 3.24) compiles the `equals()`, `hashCode()`,
  `toString()`, `writeObject()` and `readObject()` it adds without them, while javac and kotlinc emit
  them by default.

Newer Javassist versions do emit line numbers, so a rule about methods that enhancement can add must also
check that the source declares them (`SourceLocator.declares`), as `JmixManualEqualsHashcodeListener`
does.

Checked on a real project: `jmix-petclinic-2` (Jmix 2.5.0, Gradle 8.12.1, 63 classes, 9 entities). The
first run reported 34 false positives from in-place enhancement (EclipseLink fields, generated
`equals()` / `hashCode()`); with the filtering above it reports none.

Checked on a Jmix 3.0 project: `jmix-crm` (Jmix 3.0.3, Gradle 9.5.1, 359 classes, 25 entities). It
reports nothing, which matches a manual check of the sources. With five planted problems in a copy, all
five are reported with the right lines, both with `jmixLint` alone and with `classes jmixLint` (so with
`enhanceJmixMain` in the same build).

## Bytecode library

Decided (2026-11-10): **Javassist**, current release (`3.33.0-GA`), relocated inside the plugin jar.

- The Jmix team already uses it: the `io.jmix` plugin's enhancer, whose `MetaModelUtil` decides what
  counts as an entity, a DTO entity or an embeddable. When rules need those checks, copy the helpers
  rather than depend on the `jmix-gradle-plugin` artifact (it pulls in the Spring Boot and Vaadin
  plugins). The linter and the enhancer then agree on what an entity is.
- Rules never use Javassist directly. They go through `ProjectClasses` (`io.jmix.lint.core.bytecode`),
  a small model of our own, so the library can be replaced (for example by ASM) without touching rules.
- One `ProjectClasses` (one `ClassPool`) per lint run: the pool caches every class it reads.
- Annotations are read by name from the class file, never with `getAnnotation(Class)`, which needs the
  annotation classes to be loadable.
- Kotlin details (nullability, properties) will need `kotlin-metadata-jvm` whichever library we use.
- Revisit ASM if rules that follow lambdas get painful: Javassist exposes `invokedynamic` bootstrap
  methods only at a low level, and both Java and Kotlin compile lambdas that way.

Why 3.33 and not the enhancer's 3.24.1 (December 2018): 3.24.1 predates support for Java 11
`CONSTANT_Dynamic`, the Java 21 `MethodParameters` fix and the record and sealed-class attributes.

## Packaging: one shaded jar

Plugins applied together in a build script share one classloader, and Gradle picks one version of
each library for it. With an ordinary dependency, either Jmix Lint would run on the enhancer's old
Javassist, or the enhancer would silently run on ours.

- The plugin is published as a single jar built by the Shadow plugin (`com.gradleup.shadow`) together
  with `com.gradle.plugin-publish`. The engine and Javassist are bundled; Javassist is relocated to
  `io.jmix.lint.shaded.javassist`.
- The Kotlin standard library and `org.jetbrains:annotations` are not bundled: Gradle provides them.
- The published POM and Gradle module metadata declare no dependencies.
- TestKit tests load the shaded jar (`pluginUnderTestMetadata` points at `shadowJar`), so they exercise
  the relocation.
- `JavassistIsolationTest` resolves the plugin from a local test repository, the way users do, with
  `javassist:3.24.1-GA` on the build classpath. It checks that the build still sees 3.24.1 and that
  `jmixLint` uses its own Javassist. It needs Maven Central.
- Any new runtime library of the engine must be relocated the same way.
- Before the first release: include Javassist's licence in the jar (we use it under Apache 2.0).
- Kept in mind: running the engine through Gradle's Worker API with classloader or process isolation,
  for example if `ClassPool` memory in the Gradle daemon becomes a problem on large projects.

## The `jmixLint` task

- Cacheable and configuration-cache compatible, following `EnhancingTask`: typed task, annotated
  properties, values set at configuration time, no `Project` access while running.
- **Every file and setting the task reads is a declared input.** `EnhancingTask` keeps resource dirs
  and some settings `@Internal`, so it can stay up to date with stale output; don't repeat that here.
- Inputs: raw classes, source dirs, resource dirs, compile classpath, disabled rules,
  `failOnSeverity`, `ignoreFailures`, the module's Gradle path and its directory relative to the root
  project (both end up in the reports).
- **Resource dirs under the build directory are skipped.** Vaadin adds `build/vaadin-generated` to the
  main resources as a plain directory, written by `vaadinPrepareFrontend`, which only `processResources`
  depends on. Declaring it as an input made Gradle fail any build that runs both tasks (`classes
  jmixLint`, `build` with `runOnCheck`). Depending on `processResources` instead would run Vaadin's
  frontend preparation on every lint, and rules are meant for hand-written resources anyway. Source
  dirs are kept as they are: anything generating sources runs before the compile tasks `jmixLint`
  depends on.
- Outputs: `build/reports/jmix-lint/jmix-lint.json` and `jmix-lint.sarif`.
- Fails the build when a finding is at or above `failOnSeverity` (default `ERROR`), unless
  `ignoreFailures = true`.

## Source sets

Decided (2026-11-11): `jmixLint` checks the **`main`** source set only.

- Compiling tests needs `main`'s output, which the `io.jmix` plugin replaces with enhanced classes, so
  checking tests would make every run wait for `enhanceJmixMain`.
- Most rules target application code. In tests, many code-pattern findings (`new Customer()`, an
  ignored `save()` result) are deliberate setup and would be noise.

Later, if needed: an opt-in `jmixLintTest` task (one task per source set, as Gradle's Checkstyle and PMD
plugins do), with each rule declaring whether it applies to tests. Data-model and descriptor rules
would; code-pattern rules wouldn't. The task already takes its directories as inputs, so the engine
doesn't need to change.

## Multi-module builds

Decided (2026-11-11): **one task and one report per module**, with paths that make sense from the root.

- Every module that applies the plugin and the Java plugin gets its own `jmixLint`, cached and run in
  parallel. Its reports go to `<module>/build/reports/jmix-lint/`.
- File paths in reports and console output are relative to the **root project**, and every finding
  carries the module's Gradle path (`"module": ":core"`). SARIF has the module in the run's
  `properties`.
- Agents run `./gradlew jmixLint --continue` (without `--continue`, the first failing module hides
  the others) and read `**/build/reports/jmix-lint/jmix-lint.json`.

Planned, before the first project-wide rule:

- **Combined report.** A root task merges the module reports into `build/reports/jmix-lint/` at the
  root (one SARIF run with root-relative paths). Modules publish their reports as outgoing variants and
  the root resolves them, like Gradle's `test-report-aggregation` and `jacoco-report-aggregation`
  plugins. Reaching into other modules' source sets from the root would break the configuration cache
  and isolated projects.
- **Project-wide rules in two phases.** Some Studio checks span the whole project: unique entity and
  table names, role codes, menu items pointing to views in other modules. Checked per module, a
  duplicate is reported twice, once or not at all depending on which module depends on which. Instead,
  each module task also writes a small summary (entity and table names, view ids, role codes, menu
  items), and the root task runs the project-wide rules on the merged summaries.
- Composite projects (several builds joined with `includeBuild`) are out of scope for now: each
  included build runs its own `jmixLint`.

## Running with `check`

Decided (2026-11-10): `jmixLint` is **not** part of `check` (and so not of `build`) by default.
Projects opt in with `jmixLint { runOnCheck = true }`; the dependency is wired lazily, so it works
with the configuration cache.

Why not by default:

- A plugin upgrade brings new or stricter rules. Inside `check`, that would fail builds on code nobody
  touched, and teams would rather remove the plugin than tune it, especially while rules are young.
- `jmixLint` needs only compiled classes, so inside `check` it runs before the tests. A lint failure
  would stop the build before test results are known.
- It wouldn't reach agents anyway: they often run `./gradlew test`, which doesn't include `check`.
  They should be told to run `./gradlew jmixLint` and read the JSON report (for example through the
  Jmix agent toolkit for app developers).

Rule rollout policy, so that upgrades never fail builds by surprise (the build fails only on `ERROR`
by default):

- A new rule ships with `WARNING` severity for at least one release before it may become `ERROR`.
- A change that makes an existing `ERROR` rule report more problems follows the same path: report the
  new cases as `WARNING` first.

Later:

- A baseline file (as in detekt or Android Lint) that records existing findings, so a large project can
  enable `runOnCheck` and fail only on new problems. Findings of newly added rules still count as new,
  so the rollout policy stays.
- Reconsider the default once the rule set is stable and its false-positive rate is known.

## Rules

- **Rule IDs are the Studio inspection short names** (`JmixEntityIdMissing`, `JmixDuplicatedMenuItem`,
  ...), so results, suppressions and docs match across the IDE and the linter. The source of truth
  for names and descriptions is `jmix-studio.xml` / `jmix-flowui.xml` in the Studio repo.
- A rule reports findings; it never throws to stop the run. If a rule crashes, the engine records a
  rule failure and continues.
- Don't port these Studio inspections as they are:
  - `UnhandledControllerExceptionInspection` is named after view controllers but checks Spring MVC
    controllers.
  - `JmixInstalledMethodsClashed` only recognises the Classic UI `@Install`.

How a rule is built:

- Logic and messages are copied from the Studio inspection, minus the "Jmix: " prefix. The Studio
  sources (`intellij/inspection/`) and `JmixBundle.properties` are the reference.
- Rules read classes through `ProjectClasses` and the Jmix/JPA helpers in `io.jmix.lint.core.jmix`
  (`isJmixEntity`, `isDtoEntity`, `allMembers`, annotation name constants for `jakarta` and `javax`).
- Findings point at the declaration line of the class, field or method. Bytecode has no positions for
  them, so `SourceLocator` finds the line in the source file with simple patterns. Studio highlights
  the exact annotation or attribute instead.

### Implemented (all `WARNING` for now)

Entities, checked from one class plus its superclasses:

| Rule | Checks |
|---|---|
| `JmixEntityIdMissing` | Entity without `@Id`, `@EmbeddedId` or `@JmixId` (mapped superclasses and embeddables skipped) |
| `JmixInstanceName` | Entity without `@InstanceName`, own, inherited or on the replaced entity |
| `JmixFetchEntityAttribute` | `EAGER` relations, implicit `EAGER` on to-one, `LAZY` `@Basic` |
| `JmixDuplicatedVersionAnnotation` | More than one `@Version`, declared or inherited |
| `JmixMandatoryAttributeUnlinkPolicy` | Mandatory owned to-one reference with `UNLINK` delete policy |
| `JmixEntityFieldWithoutAnnotation` | Field of a JPA entity, embeddable or mapped superclass without a JPA annotation or `@JmixProperty` |
| `JmixManualEqualsHashcodeListener` | `equals()` / `hashCode()` declared in a JPA entity |
| `JmixDeclaringEnumClass` | `@Column` field typed with an `EnumClass` enum instead of its id type |
| `JmixMappedSuperclassEntityWithoutInheritors` | `@MappedSuperclass` entity that no entity in the module extends |

Known differences from Studio:

- `JmixManualEqualsHashcodeListener` also reports the `equals()` / `hashCode()` that Kotlin generates for
  a `data class` entity. Studio skips them (they have no source), but they break entity identity just
  the same.
- Field names containing `$` (compiler-generated, such as Kotlin's `name$delegate`) are ignored by
  `JmixEntityFieldWithoutAnnotation`.

### Remaining entity inspections

- **Need project-wide checks** (see "Multi-module builds"): `JmixUniqueTableName`, `JmixUniqueEntityName`.
- **Need instruction-level analysis:** `JmixToManyCollectionInitialization` (what a constructor assigns to
  a to-many field).
- **Need a classpath scan:** `JmixUnknownPropertyDatatype` (`@DatatypeDef` ids in libraries).
- **Need source files** (Lombok annotations aren't in bytecode): `LombokDataInspection`,
  `LombokEqualsAndHashCodeInspection`.
- **Need more of Studio's entity model** (traits, system attributes, column naming, database name
  limits): `ClashingAttributeInspection`, `JmixEntityColumnName`, `JmixEntityUniqueColumnIndex`,
  `JmixIndexOfMissingColumn`, `JmixTableNameLength`, `JmixIndexNameLength`,
  `JmixReservedEntityAnnotationName`, `JmixRedundantAnnotation`, `JmixReplaceEntityInSameProject`,
  `JmixInstanceNameCyclicReferences`.

Other good candidates outside entities (bytecode or XML only): `JmixUnusedSaveResult`,
`JmixRepositoryIdType`, `JmixDesignTimeRoleDuplicatedCode`, `JmixDuplicatedMenuItem`.

All Studio inspections that are candidates, with effort and migration notes, are listed in
[INSPECTIONS.md](INSPECTIONS.md).

## Output and agent usage

- Console: a summary line plus one line per finding (`file:line: SEVERITY [RuleId] message`).
- JSON: small, stable format for agents (`module`; `findings[]` with module, rule ID, severity,
  message, file, line, column, target; `ruleFailures[]`). Paths are relative to the root project.
- SARIF 2.1.0: for CI and code-scanning tools.
- Agents run `./gradlew jmixLint --continue` and read every module's JSON report. If compilation
  fails, they fix that first: bytecode rules need compiled classes.

## Open questions

- **Minimum Gradle version.** Jmix 2.0–2.8 projects use Gradle 8.x, newer ones Gradle 9.x. A plugin
  built with `kotlin-dsl` on Gradle 9 may not load on older Gradle 8 versions. Data point: the plugin
  built with Gradle 9.8.2 loads and runs on Gradle 8.12.1 (Jmix 2.5). Decide the range, then add a
  TestKit version matrix.
- **Kotlin classes without `io.jmix`.** The plugin relies on `io.jmix` redirecting Kotlin output into
  the Java classes dir. Modules without it would need the Kotlin output dir as well.
- **Distribution:** Gradle Plugin Portal or the Jmix repository; versioning against Jmix releases.
