# Jmix Lint — design

Status: early design. Decisions below are agreed; open questions are listed at the end.

## Goal

A command-line equivalent of part of the Jmix Studio inspections, so that AI agents and CI can check
Jmix projects without an IDE. It complements Studio rather than replacing it: Studio keeps instant,
in-editor feedback and quick fixes.

Scope of the first versions:

- Jmix 2.x+ projects (Flow UI). Classic UI (Jmix 1.x) checks are out of scope.
- Jmix-specific defects only. Studio inspections that check generic Java style (`JmixRuntimeException`,
  `JmixUsingLogger`, `JmixLogExceptionLosesStacktrace`) are left to general-purpose linters (decided
  2026-11-30).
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
| XML descriptors, `fetch-plans.xml`, `menu.xml` | Descriptor, fetch plan and menu rules | SAX parser; positions of elements and attributes found in the text; comments kept for suppressions |
| Java and Kotlin source files | Positions of declarations; suppression markers; later, what bytecode can't show (e.g. Lombok annotations, which have source retention) | Own tokenizer and declaration outline, no parser library (see "Source files") |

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
  Only that directory: `io.jmix` compiles Kotlin into it in every supported version (`setupKotlinOutputDir` in
  2.2, 2.5 and 3.x) and Groovy since 3.0, so the Kotlin classes of a module without `io.jmix` and the Groovy
  classes of a Jmix 2.x module aren't read. Decided (2026-12-21), from the open question of 2026-11 on Kotlin
  classes without `io.jmix`, to keep it so, as Studio's modules all apply `io.jmix`; README lists it under
  "Limitations". Not chosen: reading the classes directory of each language (`java`, `kotlin`, `groovy`) as well.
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
  `toString()`, `writeObject()` and `readObject()` it adds without them. javac and kotlinc emit line
  numbers for code written in the source, but kotlinc emits none for members it generates: the
  `equals()`, `hashCode()`, `toString()`, `copy()` and `componentN()` of a `data class`, and the
  no-argument constructor of a class whose constructor parameters all have defaults (checked with
  `javap -l`, Kotlin 2.0.21 and 2.4.10). In an enhanced class those are dropped too.

Newer Javassist versions do emit line numbers, so a rule about methods that enhancement can add must also
check that the source declares them (`SourceLocator.declares`). In raw classes (Jmix 3) the members Kotlin
generates are kept, without line numbers. So rules about code the developer wrote ignore generated code
in both cases, and Jmix 2.x and 3 agree: `JmixManualEqualsHashcodeListener` reports only methods the
source declares (so nothing for a data class, as in Studio), and `JmixIncorrectCreateEntity` skips a
`new` without a line (the one in a data class's `copy()`).

Checked on a real project: `jmix-petclinic-2` (Jmix 2.5.0, Gradle 8.12.1, 63 classes, 9 entities). The
first run reported 34 false positives from in-place enhancement (EclipseLink fields, generated
`equals()` / `hashCode()`); with the filtering above it reports none.

Checked on a Jmix 3.0 project: `jmix-crm` (Jmix 3.0.3, Gradle 9.5.1, 359 classes, 25 entities).

- Entity rules report nothing, which matches a manual check of the sources.
- `JmixUnusedSaveResult` reports 11 `dataManager.save(...)` statements. All are real, and they are
  all the statement-level saves in the code apart from the three `save(SaveContext)` calls, which the
  rule skips.
- In a copy with one planted problem per rule, every problem is reported on the right line, both with
  `jmixLint` alone and with `classes jmixLint` (so with `enhanceJmixMain` in the same build).

## Bytecode library

Decided (2026-11-10): **Javassist**, current release (`3.33.0-GA`), relocated inside the plugin jar.

- The Jmix team already uses it: the `io.jmix` plugin's enhancer, whose `MetaModelUtil` decides what
  counts as an entity, a DTO entity or an embeddable. When rules need those checks, copy the helpers
  rather than depend on the `jmix-gradle-plugin` artifact (it pulls in the Spring Boot and Vaadin
  plugins). The linter and the enhancer then agree on what an entity is.
- Rules never use Javassist directly. They go through `ProjectClasses` (`io.jmix.lint.core.bytecode`),
  a small model of our own, so the library can be replaced (for example by ASM) without touching rules.
- One `ProjectClasses` (one `ClassPool`) per lint run: the pool caches every class it reads.
- The pool reads the module's class directories, the JDK that runs the lint (through the platform class
  loader) and the compile classpath, nothing else. Javassist's default "system path" is the thread's
  context class loader, which inside Gradle holds Gradle's own classes and those of the build's plugins:
  they would hide dependencies of the same name, and the result would depend on something that isn't a
  task input.
- Annotations are read by name from the class file, never with `getAnnotation(Class)`, which needs the
  annotation classes to be loadable.
- Kotlin details (nullability, properties) will need `kotlin-metadata-jvm` whichever library we use.
- Lambdas are followed with Javassist too: an `invokedynamic` whose bootstrap method is
  `LambdaMetafactory` names the method that implements the lambda in its bootstrap arguments, read from
  the constant pool. Revisit ASM if this low-level access gets painful.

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
  So the plugin runs on the Kotlin of the Gradle that runs the build, which can be older than the one
  it is built with. Both modules compile with Kotlin `apiVersion` and `languageVersion` 2.0 (embedded in
  Gradle 8.11 and 8.12); a newer standard library call is then a compile error. Without it, `jmixLint`
  failed on Gradle 8.12.1 with `NoSuchMethodError: SequencesKt.sequenceOf(Object)`: Gradle 9.8.2
  embeds Kotlin 2.4, which added that overload. Version 2.0 also keeps the plugin's Kotlin metadata
  readable for Kotlin DSL build scripts on those Gradle versions.
- The published POM and Gradle module metadata declare no dependencies.
- **Supported versions** (decided 2026-12-21, from the open question of 2026-11 on the minimum Gradle version):
  Gradle 8.11 and later, Jmix 2.5 and later. Gradle 8.11 is the first to embed Kotlin 2.0, the level the plugin
  compiles against, so the compiler keeps out any newer standard library call, and no Gradle version matrix is
  needed for it; Jmix 2.5 projects use Gradle 8.12, Jmix 2.4 ones 8.10. Not chosen: Gradle 8.6 and Jmix 2.2, on
  which the plugin ran (2026-12-11: Gradle 8.6 with Jmix 2.2.3, Gradle 8.10.2 with Jmix 2.4.4, the Kotlin 1.9 of
  those Gradle versions), but where only a test run on them would keep a Kotlin 2.0 call out: the build's
  compiler (Kotlin 2.4.10, Gradle 9.8.2) refuses language version 1.9 ("no longer supported"). It also warns
  that 2.0 is deprecated and will be removed; then the level and the minimum Gradle rise again, or the build
  pins an older Kotlin compiler. Checked: Gradle 8.12.1 (petclinic, Jmix 2.5) with all 67 rules, the baseline,
  `jmixLintRules` and `help --task` (2026-12-21); Gradle 9.8.0 (`jmix-crm`, Jmix 3.1.1); Gradle 9.8.2 (the
  functional tests). The branches for Jmix 2.2 to 2.4 were removed the same day: the `INFO`s of a lazy tab, of
  `provided` and of a `MessageBundle` injected with `@ViewComponent` before Jmix 2.3, and the lazy-loading
  collections of `io.jmix.data.impl` before 2.5.
- TestKit tests load the shaded jar (`pluginUnderTestMetadata` points at `shadowJar`), so they exercise
  the relocation.
- `JavassistIsolationTest` resolves the plugin from a local test repository, the way users do, with
  `javassist:3.24.1-GA` on the build classpath. It checks that the build still sees 3.24.1 and that
  `jmixLint` uses its own Javassist. It needs Maven Central.
- Any new runtime library of the engine must be relocated the same way.
- Licence (2026-12-17): Apache 2.0, as the Jmix framework and its Gradle plugin (`LICENSE.txt`, the same
  file). The shaded jar has it as `META-INF/LICENSE.txt`, and `META-INF/NOTICE.txt`
  (`jmix-lint-gradle-plugin/NOTICE.txt`) says that it bundles Javassist, relocated, which offers MPL 1.1,
  LGPL 2.1 or later and Apache 2.0, and that Jmix Lint uses it under Apache 2.0: Javassist's own jar has no
  licence file, and its POM, which names the licences, is left out with `META-INF/maven`. `PluginJarTest` checks
  the published jar. Every source file carries the licence header, as Jmix's do (2026-12-18).
- Published (2026-12-09) as the `io.jmix` plugin is: `publishPlugins` of `com.gradle.plugin-publish` to the
  Gradle Plugin Portal (`website`, `vcsUrl` and `tags` in `gradlePlugin`; the Portal refuses `-SNAPSHOT`
  versions), and `publish` to the Jmix repository when `jmixUploadUrl` is given, with `jmixUploadUser` and
  `jmixUploadPassword`, the properties of the `io.jmix` build. Unlike that build, it sets
  `allowInsecureProtocol` only for an `http://` address, sends credentials only when `jmixUploadUser` is
  given, and has no `sourcesJar` task of its own: `com.gradle.plugin-publish` adds the sources and Javadoc
  jars. Steps in AGENTS.md, "Releasing".
- Kept in mind: running the engine through Gradle's Worker API with classloader or process isolation,
  for example if `ClassPool` memory in the Gradle daemon becomes a problem on large projects.

## The `jmixLint` and `jmixLintAnalyze` tasks

Decided (2026-11-13): the work is split into two tasks. Changed (2026-12-08): the reports are written by
`jmixLint`, after it applies the baseline (see "Baseline").

- **`jmixLintAnalyze`** runs the rules and writes their result to `build/jmix-lint/analysis.json`, in the
  format of the JSON report. It is cacheable. It doesn't print the findings and doesn't fail on them. It has
  no group, so `gradle tasks` doesn't list it.
- **`jmixLint`** is what users and agents run. It depends on `jmixLintAnalyze`, reads its result, applies
  the baseline, writes the JSON and SARIF reports, prints the findings and the summary, and fails the build
  when a finding is at or above `failOnSeverity` (default `ERROR`), unless `ignoreFailures = true`; then it
  warns how many findings would have failed it, which the successful build would otherwise hide. It is an
  `@UntrackedTask`: it runs every time and takes milliseconds.

Decided (2026-12-08): the Gradle properties `jmixLint.failOnSeverity` and `jmixLint.ignoreFailures` take
precedence over the extension, so that one run, such as an agent's, can fail on warnings without changing the
build file. The default (`ERROR`) fails on what Jmix rejects at runtime (see "Severity"). The exit code is the
simplest signal for an agent. Severity names are accepted in any case; any other value fails the build and
names the valid ones, rather than falling back to the default. Gradle properties are configuration-cache
inputs, so changing them gives another cache entry. Not chosen then: a task option (`--fail-on-severity`), which
applies only to tasks named on the command line, not to `jmixLint` run by `check`. Changed (2026-12-11): the
options came in addition to the properties, which still serve `check` and CI (see "Self-description").

Why two: a task that is up to date or comes from the build cache doesn't run its action, so it prints
nothing. As one cacheable task, `jmixLint` showed the findings on the first run only; every run after
that said `BUILD SUCCESSFUL` and looked clean, although the reports still held the warnings. The split
also means that:

- a run that fails on findings doesn't repeat the analysis next time (a failed task is never up to date);
- `failOnSeverity`, `ignoreFailures` and the baseline aren't inputs of the analysis, so changing them doesn't
  rerun it;
- a combined report at the root, if it comes (see "Multi-module builds"), can consume the modules' analysis
  output.

`jmixLint` reads the analysis result and the baseline with Groovy's `JsonSlurper` (`LintFiles`), which comes
with Gradle, so the plugin still bundles no JSON library. Checked on Gradle 8.14.3 (Groovy 3) and 9.8.2
(Groovy 4).

Not chosen: making the single task never up to date (it gives up caching, and the analysis gets slower
as rules are added), telling users to read the JSON report (the console is where people and agents look
first), and Gradle's Problems API or a build-end listener (more machinery, on APIs that differ between
Gradle 8 and 9).

`jmixLintAnalyze`:

- Cacheable and configuration-cache compatible, following `EnhancingTask`: typed task, annotated
  properties, values set at configuration time, no `Project` access while running.
- **Every file and setting the task reads is a declared input.** `EnhancingTask` keeps resource dirs
  and some settings `@Internal`, so it can stay up to date with stale output; don't repeat that here.
- The compile tasks to depend on and `enhanceJmixMain` to run after are looked up by name when the task
  graph is built, through a provider. The task can be configured before a plugin applied later (Kotlin,
  `io.jmix`) has registered its tasks, for example when a build script calls `tasks.all { }`. A task
  collection (`tasks.matching`, `tasks.named { }`) as the dependency would work too, but it configures
  every task of the project.
- Inputs: raw classes, source dirs, resource dirs, compile classpath, disabled rules, the module's
  Gradle path and its directory relative to the root project (both end up in the reports).
- **Resource dirs under the build directory are skipped.** Vaadin adds `build/vaadin-generated` to the
  main resources as a plain directory, written by `vaadinPrepareFrontend`, which only `processResources`
  depends on. Declaring it as an input made Gradle fail any build that runs both tasks (`classes
  jmixLint`, `build` with `runOnCheck`). Depending on `processResources` instead would run Vaadin's
  frontend preparation on every lint, and rules are meant for hand-written resources anyway. Source
  dirs are kept as they are: anything generating sources runs before the compile tasks the analysis
  depends on.
- Output: `build/jmix-lint/analysis.json`. `jmixLint` writes the reports to `build/reports/jmix-lint/`.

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

- Every module that applies the plugin and the Java plugin gets its own `jmixLint` (with its
  `jmixLintAnalyze`), cached and run in
  parallel. Its reports go to `<module>/build/reports/jmix-lint/`.
- File paths in reports are relative to the **root project** (the console prints them absolute, see "Printed
  findings"), files outside the module too, in a source directory that a build script adds: they start with
  `..` if they are outside the root project (`LintContext.relativePath`; before 2026-12-21 such a path was
  absolute, so a baseline recorded on one machine didn't match it on another). Every finding
  carries the module's Gradle path (`"module": ":core"`). SARIF has the module in the run's
  `properties`. In a composite, both are those of the build tree (see "Composite projects").
- To check every module, run `jmixLintAll` (see "One report for all modules"). Running the modules' `jmixLint`
  needs `--continue`, or the first failing module hides the others; the docs don't recommend it (2026-12-17).

Decided (2026-12-01): **project-wide rules compare the module with its compile classpath**, as Studio
compares a file with its module's resolve scope: the module, the modules it depends on and the libraries.

- `jmixLintAnalyze` scans the compile classpath for the classes the rules need (`ClasspathIndex`, see
  "Rules"). The plugin also passes the entries of the compile classpath that are other modules of the
  build (its project dependencies), so that a rule can tell them from libraries, as Studio's
  `JmixReplaceEntityInSameProject` does with its modules' `isApplication`. Each comes with the module it
  belongs to, so a module's Java and Kotlin (or Groovy) class directories count as one module. Their
  resources directories are passed too: Gradle puts a module of the build on the compile classpath as its
  class directories only, and the rules that read add-ons' resources (`module.properties`, menus, fetch
  plans) read those modules' resources the same way.
- A duplicate between two modules is reported in the module that depends on the other, which is what
  Studio does: the other module's resolve scope doesn't include the first. Modules that don't depend on
  each other aren't compared, in either tool. Studio's releases compare the table names of all modules of
  the project, and look for the entity that `@ReplaceEntity` names among them; this dates from Studio's
  single-module projects, and its `feature/jmix-lint` branch searches the module's scope there too
  (2026-12-01).
- Project-wide rules on merged module summaries, planned on 2026-11-11, aren't built. They would find more
  than Studio (modules that don't depend on each other).

Decided (2026-12-08): **one report for all modules** of a build and of the builds it includes, at its root,
for agents that would otherwise have to find every module's report; and **composite projects** (several
builds joined with `includeBuild`, as Studio's composite projects are) are in scope.

### Paths and module names in a composite

- A module's directory, with which the reports' paths start, is relative to the root project of the
  **outermost** build: in a composite, the build that includes the others, where agents run Gradle. A module
  `core` of the included build `addon` reports `addon/core/src/...`, not `core/src/...`. The plugin finds the
  outermost build through `Gradle.getParent()`; this cross-build access is what Gradle's isolated projects
  will forbid, so that mode would need another way.
- The module is its path in the build tree (`Project.getBuildTreePath()`, `:addon:core`): in its own build,
  `:core`, as before.
- Checked from its own build (`cd addon && ./gradlew ...`), the same module reports `core/src/...`, as seen
  from there. **Baselines therefore record paths relative to the module's directory**
  (`Baseline.render`/`apply` with the module directory), so that one baseline matches from both.

### One report for all modules

On a build's root project, the plugin registers:

- **`jmixLintAnalyzeBuild`** on every root, without a group: merges the analysis results of the build's modules
  that apply the plugin, and the same task's result of each included build (`includedBuilds`, by default all),
  with each module's directory and baseline settings, into `build/jmix-lint/analysis-all.json` (relative to
  the root project's directory, not to the build directory, so that the including build knows where to read
  it). A composite depends on `:jmixLintAnalyzeBuild` of each included build, whatever its layout: one module or
  several. Results written by another version of the plugin fail the run: the format is that of the version.
  Renamed from `jmixLintAnalyzeAll` (2026-12-17): Gradle takes a task name that isn't found for an abbreviation,
  so in a single-module build, which has no `jmixLintAll`, `./gradlew jmixLintAll` ran `jmixLintAnalyzeAll` and
  passed without printing anything. Now it fails with "Task 'jmixLintAll' not found", as `jmixLintBaselineAll`
  does. No task of a root may have a name that `jmixLintAll` or `jmixLintBaselineAll` abbreviates.
- **`jmixLintAll`** and **`jmixLintBaselineAll`** only on a root that aggregates: with subprojects, or with
  included builds. A single-module build keeps `jmixLint`. `jmixLintAll` applies each module's baseline,
  prints one list within one `maxPrintedFindings`, writes `build/reports/jmix-lint-all/jmix-lint.json` and
  `.sarif` (the JSON report's keys, plus `modules` with each module's counts, and the module of each finding,
  rule failure and warning; SARIF has a run for each module), and fails once, with the root's
  `failOnSeverity`, `ignoreFailures` and `maxPrintedFindings` (or their Gradle properties). Its own directory:
  a root that is also a module writes `build/reports/jmix-lint` with `jmixLint`. `jmixLintBaselineAll`
  writes every module's baseline from the merged analysis.
- **It depends only on the analyses**, which don't fail on findings, so a module's findings never keep it from
  reporting the others, and `--continue` isn't needed. A module that doesn't compile stops it: compile first.
- Not chosen: a root `jmixLint` that runs the modules' tasks and prints a summary (with `--continue`, Gradle
  skips a task whose dependency failed, and in a composite nothing would print the included builds' findings);
  the root task under the modules' name, which made the modules' tasks go quiet when it runs; Gradle's
  variant-aware sharing (`test-report-aggregation`), which needs every module's coordinates in the root.

### Composite projects

- **Every build declares the plugin** in its build files: the including root, and each included build's root
  project, which then has `jmixLintAnalyzeBuild`. A build without it fails the composite's run with Gradle's
  own "Task with name 'jmixLintAnalyzeBuild' not found in project ':app'": the including build can't see an
  included build's tasks before the task graph is built. `jmixLint { includedBuilds = [...] }` leaves builds
  out. So a composite that includes a build of convention plugins (`build-logic`) fails by default until it
  lists its builds. Decided (2026-12-21) to keep all included builds as the default, as Studio's composite
  projects, the reason for `jmixLintAll` in composites, need no setting then; not chosen: no included build by
  default.
- **One plugin version** in the composite: the root reads the included builds' results.
- Gradle properties (`-PjmixLint.baseline`, `failOnSeverity` and so on) reach the included builds.
- What the analysis checks stays with each module (`disabledRules`, `dbNameLengths`, `baseline`), so a module
  gives the same findings from the composite and from its own build; what a run decides (`failOnSeverity`,
  `ignoreFailures`, `maxPrintedFindings`) is the root's.
- **Checked (2026-12-08)** on a copy of the Studio composite `comp311` (`alpha`, an add-on with `alpha` and
  `alpha-starter`; `omega`, an application), with a planted finding in each: `./gradlew jmixLintAll` at the
  composite's root reports both with paths from there, in one report.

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

Rule rollout policy (changed 2026-12-09, see "Severity"): a new check may report `ERROR` from its first
release when its fixture and Jmix's source show that Jmix throws on what it reports. Such code already fails
at runtime, so a build that fails on it after an upgrade surprises nobody. Any other new check reports
`WARNING` or `INFO`. Not chosen any more: every new rule `WARNING` for a release before it may become `ERROR`
(2026-11-10), with which every rule was a warning and the default `failOnSeverity` never failed a build.

A baseline (see "Baseline", 2026-12-08) lets a large project enable `runOnCheck` and fail only on new
problems. Findings of newly added rules still count as new, so the rollout policy stays.

Later: reconsider the default once the rule set is stable and its false-positive rate is known.

## Baseline

Decided (2026-12-08): a baseline file records a module's findings at one point; `jmixLint` then reports
and fails only on the findings added since. It serves two uses with one mechanism: a team commits one to
check an existing project (as with detekt's or Android Lint's), and an agent records one when it starts a
task, to see only the problems it adds. Weak models can't reliably compare two reports themselves.

- **`jmixLintBaseline`** (verification group, `@UntrackedTask`) reads the analysis result and writes every
  finding of the module, suppressed ones aside, to the baseline file (`Baseline.render`): `format`, `tool`,
  `module`, and per finding its rule, file (relative to the module's directory, see "Paths and module names in
  a composite"), line, target and message, sorted by file and line. `jmixLintBaselineAll` does it for every
  module (see "One report for all modules").
- **Where.** Default: `jmix-lint-baseline.json` in the module's directory, used if it exists. `baseline` in
  `jmixLint { }` sets another file; the Gradle property `jmixLint.baseline` and the option `--baseline`
  (relative to the module's directory) take precedence, so an agent's baseline doesn't overwrite the team's. A
  file set any of these ways must exist: a missing one fails `jmixLint` rather than silently reporting every
  finding as new (an agent's baseline under `build/` is gone after `clean`).
- **Applied in `jmixLint`, not in the analysis.** The baseline isn't a cache input, so changing it doesn't
  repeat the analysis, and `jmixLintBaseline` reuses the analysis instead of running the rules again. Neither
  task declares the file as an input or output: `jmixLintBaseline` writes it in the module's directory,
  which other tasks may read, and `jmixLint` only has to run after it (`mustRunAfter`), so that
  `jmixLintBaseline jmixLint` uses the new file. Not chosen: the baseline as an input of `jmixLintAnalyze`,
  which kept the reports there but needed a second analysis to write the baseline and repeated the analysis
  when it changed.
- **Matching** (`Baseline.apply`). A finding matches an entry with the same rule, file, message and target.
  Lines aren't part of the key: they move with every edit. Nor are the parts of a target that change when code
  elsewhere in the file is edited (`Baseline.stableTarget`): the lines by which XML elements and lambdas are
  named (`menu.xml#icon@6`; 51 of the 191 findings of the planted `jmix-crm` copy), and the numbers compilers
  give lambdas in the order they are written (javac's `lambda$setup$0` and `lambda$setup$1f1cf46b$2`, Kotlin's
  `setup$lambda$0` and `setup$lambda-0`). The method a lambda is written in stays. Among findings and entries
  with the same key, those with the same target, then the nearest lines, are paired first. A finding beyond the
  number of entries with its key is new, an entry beyond the number of findings is fixed. Which of them is new
  can't be told by rule, file, message, target and line (a second `new Client()` above the first in one method:
  the one nearer to the recorded line is paired, which can be the added one), so the findings reported as new
  then say so in their hint. A finding whose message changed, of a field or method that was renamed, or in a
  moved or renamed file, is new. So is one whose message a new version of Jmix Lint words differently:
  `jmixLintBaseline` is run again after an upgrade. Severity isn't compared: a rule that becomes `ERROR` under
  the rollout policy doesn't make accepted findings new.
- **Not chosen:** matching by rule, file and message first, whatever the target, and then by target with any
  message (review item 47, 2026-12-08). The entries of a message took as many findings with it as they could,
  so an added finding of another field took the entry of a field whose finding had changed its message, and
  was reported as baselined. Matching by the target kept findings whose message a new version rewords, which
  recording the baseline again does too, without that risk.
- **Reports.** `findings` are the new ones; the JSON report lists the baselined ones under `baselined`, like
  `suppressed`, and the summary counts `baselined` and `fixed` (both only when a baseline was applied).
  SARIF keeps every result and marks it with `baselineState` `new` or `unchanged`. The console prints the new
  findings, `N in baseline` in the summary line, and a line when findings of the baseline are no longer
  found. Fixed findings never fail the build.
- **Checked (2026-12-08)** on the planted `jmix-crm` copy: a baseline of its 191 findings, then three lines
  added at the top of all 56 files with findings (189 findings moved): 0 new. One more `new Client()` in a
  method next to the planted one: exactly that finding new, though its message is the same as the planted
  one's (the targets differ). With the target in the key (item 47), the baseline recorded before it still
  matches all 191. Its two cases: a field whose descriptor element got another type, and a field added with an
  id the descriptor lacks, gave both findings as new and the old entry as fixed; a second `new Client()` above
  the planted one, with three lines added at the top of the file, gave one new finding, at the planted line,
  with the note in its hint.

## Rules

- **Rule IDs are the Studio inspection short names** (`JmixEntityIdMissing`, `JmixDuplicatedMenuItem`,
  ...), so results, suppressions and docs match across the IDE and the linter. The source of truth
  for names and descriptions is `jmix-studio.xml` / `jmix-flowui.xml` in the Studio repo.
- A rule without a Studio inspection behind it has an ID that starts with `JmixLint`. So far there is one,
  `JmixLintMalformedXml`: in the IDE the XML editor reports such errors, here nothing else would.
- The engine reports identical findings (same rule, message, location and target) once. Bytecode can hold
  one statement several times: javac copies a `finally` block into every path that leaves the `try`
  block. Two real occurrences of the same call on one line are merged too: the column of an instruction
  comes from the source line (the first occurrence of the called name), not from bytecode.
- A rule reports findings; it never throws to stop the run. If a rule crashes, the engine records a
  rule failure and continues: on any `Throwable`, errors included, such as a stack overflow on a deeply
  nested file or a class that can't be linked (2026-12-21; before, only an `Exception`, and an error ended
  the task). A rule failure doesn't fail the build: `jmixLint` prints it as a warning and the report lists it
  under `ruleFailures`. Decided (2026-12-21) to keep it so; not chosen: failing `jmixLint` on rule failures
  unless `ignoreFailures` is set.
- Don't port these Studio inspections as they are:
  - `UnhandledControllerExceptionInspection` is named after view controllers but checks Spring MVC
    controllers.
  - `JmixInstalledMethodsClashed` only recognises the Classic UI `@Install`.

How a rule is built:

- Logic and messages are copied from the Studio inspection, minus the "Jmix: " prefix; what a message
  doesn't say goes into a hint (see "Hints"). The Studio
  sources (`intellij/inspection/`) and `JmixBundle.properties` are the reference, as they are now in the
  `jmix-studio-branch` working tree, changes not committed yet included. "Known differences from Studio"
  below compares with that state.
- Rules read classes through `ProjectClasses` and the Jmix/JPA helpers in `io.jmix.lint.core.jmix`
  (`isJmixEntity`, `isDtoEntity`, `allMembers`, annotation name constants for `jakarta` and `javax`).
- Classes are named by constants (`JmixNames.kt`, and some rules' own). A wrong name switches a check off
  without a test failing, as the test stubs are written from the same names. Checked on 2026-12-21 against
  real jars: the compile classpaths of petclinic at Jmix 2.2.3 and of the composite `comp311` at 3.1.1, with
  every Jmix jar of those versions in the Gradle cache, and Studio's group grid jars of 3.1.0. Of 114 names,
  all are found except the `javax` and `jakarta` alternatives that the project's libraries don't have, Lombok,
  Hibernate, `jakarta.inject`, the JDK's `javax.annotation.processing.Generated`, and on 2.2.3 the names of
  later versions, which version-dependent checks expect to be missing (fragments, `ReflectionCacheManager`,
  `ViewElementsDependencyInjector` and `DataComponentsLoaderSupport` since 2.3, `@JmixEmbedded` since 2.4,
  `@ThemeUtilityClasses` since 2.5, `IconLoaderSupport` since 2.8, the view templates since 3.0), and the
  tabbed mode add-on. Check new names the same way.
- Method bodies are read through `ClassInfo.instructions`: method calls (with whether the result is
  dropped), `new`, stores into instance fields, reads of static fields and lambda creations, with their
  line numbers. Lambda bodies are synthetic methods of the enclosing
  class, so they are included; methods added by entity enhancement are not. An instruction without a
  line is in code the compiler generated, such as a Kotlin data class's `copy()`.
- Where the receiver and the arguments of a call come from is in `MethodCall.receiver` and
  `MethodCall.arguments`, as a `StackValue`: a field, a local variable, an object created with `new` (with
  its line), the result of another call, or a lambda (with the method that implements it), else unknown.
  `FrameAnalyzer` (`bytecode/Frames.kt`) finds them by following the operand stack through the method
  body, branches included; a value that comes from two places at a join point is unknown, except that a
  `null` on one side doesn't count (Kotlin's check of a `lateinit` property). Values stored in a local
  variable aren't followed further: the value is that variable. A method with `jsr`/`ret` (class files
  older than Java 6) gets no values. `LambdaCreation` is the `invokedynamic` that creates a lambda or a
  method reference, with its implementation method.
- `ProjectClasses.bodyInstructions(class, method)` gives the instructions of a method as a reader sees
  its body: its own, and those of the lambdas and anonymous classes written in it, nested ones included
  (lambda bodies are the class's `lambda$...` or Kotlin's `...$lambda...` methods, anonymous classes the
  classes `Outer$<number>` or Kotlin's `Outer$method$<number>` it creates with `new`, or whose static
  `INSTANCE` it reads: Kotlin before 2.0, or with `-Xlambdas=class` or `@JvmSerializableLambda`, compiles a
  lambda to a class, and one that captures nothing to a singleton). Method references aren't followed: the
  method they name has a body of its own. `EnclosingMethods` goes the other way: the method a lambda body
  or a method of an anonymous class is written in.
- Rules that compare the module with other modules and libraries read `context.classpathIndex`
  (`ClasspathIndex`), usually through `scopeClasses(annotation)`, `scopeSubclasses(className)` and
  `scopeEntities()` (`jmix/ScopeClasses.kt`): the module's classes first, then those of the compile
  classpath in its order, each class name once, and for each whether it is in another module of the build.
  The index reads every class file of the classpath once, jars and class directories, in parallel: its
  constant pool, which tells the class's name, its superclass and whether it names one of the indexed
  annotations (`CLASSPATH_INDEX_ANNOTATIONS`), and the class's annotations only when it does. It is built
  on first use, by each module that needs it. On the planted `jmix-crm` copy (387 entries, 112,570 classes) it
  took 1.1 to 1.4 seconds of the 2 to 3.9 that the rules ran, in three runs (2026-12-21).
  A class file that can't be read, such as one cut short, is skipped; the rest of its jar or directory is
  indexed.
- Generic supertypes are resolved with `ProjectClasses.typeArguments`, through intermediate generic
  interfaces such as `UuidEntityRepository<T> extends JmixDataRepository<T, UUID>`.
- Resources are read through `context.resources` (`ProjectResources`): XML with the line and column of
  each element and attribute, where each element ends, its text and the comments before it, and `.properties`
  files with the line and column of each key and the comments before it. Configuration files are
  recognized by their root element (`menu-config`, `fetchPlans`), not by the application properties
  that list them. A file that isn't well-formed is left out of `xmlDocuments` and listed, with the
  parser's message and line, in `xmlErrors`; `JmixLintMalformedXml` reports those. A rule that reads a new
  kind of XML file adds its root element to that rule. Files are decoded as UTF-8, whatever their encoding
  declaration says (`XmlParser.read`; decided 2026-12-21 to keep it so): one in another encoding gets wrong
  text or a parse error, which `JmixLintMalformedXml` reports. A UTF-8 byte order mark is accepted.
- Message bundles come from `moduleMessages()`: the `messages` bundle in the package of the
  `@SpringBootApplication` or `@JmixModule` class, plus the packs listed in its `@MessageSourceBasenames`.
- Findings point at the name of the class, field or method, with line and column. Bytecode has no
  positions for declarations, so `SourceLocator` looks them up in the outline of the source file (see
  "Source files"). Studio highlights the exact annotation or attribute instead. Findings about
  instructions use the line from bytecode and the column of the called method's or created class's
  name on that line. Findings about XML point at the element's `<`, or at the attribute Studio
  highlights; `LintContext.locate(file, element, attribute)` builds both.

### Implemented

Severities are in "Severity" below.

Entities, checked from one class plus its superclasses:

| Rule | Checks |
|---|---|
| `JmixEntityIdMissing` | Entity without `@Id`, `@EmbeddedId` or `@JmixId` (mapped superclasses and embeddables skipped) |
| `JmixInstanceName` | Entity without `@InstanceName`, own, inherited or on the replaced entity |
| `JmixFetchEntityAttribute` | `EAGER` relations, implicit `EAGER` on to-one, `LAZY` `@Basic` |
| `JmixDuplicatedVersionAnnotation` | More than one `@Version`, declared or inherited |
| `JmixMandatoryAttributeUnlinkPolicy` | Mandatory owned to-one reference with `UNLINK` delete policy |
| `JmixEntityFieldWithoutAnnotation` | Field of a JPA entity, embeddable or mapped superclass without a JPA annotation or `@JmixProperty`, except static and `transient` fields |
| `JmixManualEqualsHashcodeListener` | `equals()` / `hashCode()` written in the source of a JPA entity |
| `JmixDeclaringEnumClass` | `@Column` field typed with an `EnumClass` enum instead of its id type |
| `JmixMappedSuperclassEntityWithoutInheritors` | `@MappedSuperclass` entity that no entity in the module extends |

Data model, from entity annotations (also those of the entities and embeddables an entity refers to),
constructors and, for Lombok, the source:

| Rule | Checks |
|---|---|
| `JmixReservedEntityAnnotationName` | `@Table` name that is an SQL reserved word of any database Studio knows; `@Entity` name that is a JPQL reserved word |
| `JmixRedundantAnnotation` | `@JmixProperty` on a field of a DTO entity without `annotatedPropertiesOnly`, when the field isn't mandatory |
| `JmixEntityUniqueColumnIndex` | Single-column `@Index` that isn't unique, on a column whose `@JoinColumn` is `unique` (both places reported) |
| `JmixEntityColumnName` | Same `@Column(name)` on two writable fields of a class (element collections and read-only copies aside); a writable column named like the class's discriminator column; a column name too long for the data store (see below) |
| `JmixTableNameLength` | `@Table` name too long for the entity's data store |
| `JmixIndexNameLength` | `@Index` or `@UniqueConstraint` name in `@Table` too long for the entity's data store |
| `JmixIndexOfMissingColumn` | `@Index(columnList)` or `@UniqueConstraint(columnNames)` in `@Table` with a column the entity doesn't have |
| `JmixInstanceNameCyclicReferences` | Instance name whose `_instance_name` fetch plan reaches a cycle through the instance names of the entities it refers to |
| `JmixToManyCollectionInitialization` | `@OneToMany` / `@ManyToMany` field initialized with a new collection or a `kotlin.collections` function, except `NotInstantiatedList` / `NotInstantiatedSet` |
| `ClashingAttributeInspection` | Field of a child entity that declares an attribute of a parent entity again, except identifiers, and trait attributes (`@Version`, audit, soft delete...) declared in both |
| `LombokDataInspection` | Lombok `@Data` on a Java entity, embeddables aside |
| `LombokEqualsAndHashCodeInspection` | Lombok `@EqualsAndHashCode` on a Java entity, embeddables aside |

- `JmixReservedEntityAnnotationName` uses Studio's word lists as they are (`ReservedWords`, generated from
  Studio's `*DbDialect` classes and its query designer): the SQL words are the union of HSQLDB,
  PostgreSQL, SQL Server, Oracle and MySQL, whatever database the project uses.
- `JmixToManyCollectionInitialization`: field initializers compile into the constructors. The rule reads
  the field stores in `<init>` (`FieldStore` in `ClassInfo.instructions`, with the call that produced the
  value) and keeps those on the lines of the field's declaration in the source: an assignment written in
  a constructor or an `init` block isn't an initializer, and Studio doesn't report it. javac gives an
  initializer the first line of the declaration, annotations included, so the finding points at the
  constructor or function name found in the source instead. A store that a jump leads to, as after a
  conditional expression, has no value source: its value comes from more than one branch, and Studio
  reports only an initializer that is a call itself.
- `ClashingAttributeInspection` copies the part of Studio's attribute model it needs
  (`jmix/EntityAttributes.kt`, after `EntityCacheProvider.getAttributes`): an attribute is a persistent
  field, that is a field of a JPA entity, embeddable or mapped superclass without JPA's `@Transient`,
  unless it has the `transient` modifier or is final in a Java class (a Kotlin `val` is an attribute);
  another non-final field (unless `annotatedPropertiesOnly` asks for `@JmixProperty` or JPA's
  `@Transient` excludes it); or a getter with `@JmixProperty`. Like Studio, the rule checks the fields of
  the class, so an overridden `@JmixProperty` getter isn't a clash. A trait (`Versioned`,
  `CreateAudit`, `ModificationAudit`, `SoftDelete`, `HasUUID`, `HasTenantId`) belongs to an entity
  when all its attributes are among the entity's, recognized by annotation and type as in Studio's
  `EntityTrait`. Studio's system attributes don't matter: `isSystem()` is a stub returning `false`.
- `JmixIndexOfMissingColumn` ports Studio's column names of an entity (`jmix/EntityColumns.kt`) for the
  attributes in its table, as Studio's DDL generation sees it (`LiquibaseGeneratorManager.getTableAttributes`,
  since 2026-12-04; before, the attributes of the entity and its parent entities): those of the entity and
  its parent entities; for a subclass in a `JOINED` hierarchy only its own, those of the mapped superclasses
  right above it and the identifier, the others being in its parents' tables, also for one that replaces its
  parent with `@ReplaceEntity` (2026-12-22; before, the replaced entity's counted, as in Studio's DDL
  generation then); for the root of a `SINGLE_TABLE` hierarchy, also those of the module's entities
  that extend it; no to-many reference, whose join column is in the other table, and no element collection,
  whose column is in its collection table (2026-12-21; before, a basic one counted with the `@Column` name or
  the attribute name, as `isPotentiallyHaveColumn` gives it, though Studio's DDL generation leaves it out of the
  owner's table and would write an index on it there); and the join columns of the module's entities'
  unidirectional `@OneToMany` references to the entity. Studio's `IndexOfMissingColumnInspection` takes the
  same attributes on its `feature/jmix-lint` branch (2026-12-04; element collections by their mapping type
  `ELEMENT_COLLECTION` since 2026-12-21; not the replaced entity's since 2026-12-22). Its releases take all
  attributes.
  An attribute's columns: an `@AttributeOverride` on a class; for the identifier, the
  `@PrimaryKeyJoinColumn` of a `JOINED` subclass, or the columns of an `@EmbeddedId`; the name in
  `@Column` or `@JoinColumn`; else, for an attribute that may have a column (Studio's
  `isPotentiallyHaveColumn`), the default name: the attribute name, `<name>_ID` for an owned to-one
  reference (`<name>_<ID>` if the referenced id is a String attribute, none for an embedded id), with
  `_` appended to an SQL reserved word; else the names in `@JoinColumns`; for an `@Embedded`
  attribute, the columns of the embeddable, nested ones included, with the overrides of each level
  (`point.lat` on the outer attribute wins over `lat` on the inner one; an `@AssociationOverride` gives
  the first of its join columns). In an embeddable, element collections of other than basic and enum types
  have no column; they are recognized by the field's generic signature. The discriminator column counts too,
  as Studio's DDL generation sees it (`EntityDesignHelper.mustHaveDiscriminator`): in the table of the
  root entity of a `JOINED` hierarchy that declares `@DiscriminatorColumn` or doesn't use Hibernate, or
  of a `SINGLE_TABLE` one that declares it or has a child entity in the module; `DTYPE` unless named.
  Column names are compared ignoring case and quotes, on both sides; an `ASC` or `DESC` after a column
  name in `columnList` is ignored. Each index and unique constraint with a missing column is reported, naming
  the first such column: an index at its `columnList`, a unique constraint at the column's string.
- `JmixInstanceNameCyclicReferences` ports Studio's instance name (`jmix/InstanceNames.kt`). An
  entity's own instance name is its first attribute with `@InstanceName`, else its first method with
  it, whose attributes are the `@DependsOnProperties` values that name an attribute of the same class
  (paths are left out). An entity without one takes its parent entity's. In the `_instance_name` fetch
  plan, a reference attribute (a collection by its element type) fetches the referenced entity's
  `_instance_name`, and an embedded one the embeddable's `_base`: its instance name attributes plus its
  embedded attributes. Studio expands that plan and gives up when a path in it repeats a property more
  than 32 times, which happens only on a cycle; the rule looks for the cycle in the graph of these
  plans. It reports the entity that declares the instance name, at the `@InstanceName` of the attribute
  or the `@DependsOnProperties` of the method, and names the attributes that lead to the cycle, as
  Studio does. An entity that inherits its instance name isn't reported: its parent is.
- These two rules, `JmixEntityColumnName` and `JmixToManyCollectionInitialization` follow Studio's
  inspections as changed on its `feature/jmix-lint` branch (2026-11-25). Studio releases before that:
  - report only the first index of a class with a missing column, without naming it, take `ASC`/`DESC`
    as part of the column name, and leave embedded and discriminator columns out;
  - name every attribute of a cyclic instance name, and also report a plan without a cycle that
    reaches one property more than 32 times;
  - report a read-only copy of a column (`insertable` and `updatable` false) as a duplicate;
  - report a collection of entities in a DTO entity, which no JPA provider loads, as a to-many field.
- Known limitation, shared with Studio: a parent entity has to be a Jmix entity. The columns of a
  `@MappedSuperclass` without `@JmixEntity`, such as a base class from a library that isn't Jmix, aren't
  among the entity's columns, so an index on one is reported. Fixing it means changing Studio's entity
  model (`EntityCacheProvider.getParent`), not one inspection.
- The Lombok rules read the annotation from the entity's declaration in the source outline. Its name
  must be fully qualified or imported (by name or with `lombok.*`).
- Name lengths are limited per data store, because a project can have several, on different databases.
  An entity belongs to the data store named by `@Store` on its class, or to `main` if it is a JPA entity,
  mapped superclass or embeddable without it, as in Studio. The limit comes from
  `jmixLint { dbNameLengths = [main: 63, legacy: 30] }`: 63 for a data store that isn't listed (Studio's
  default), none for 0. Subprojects take the root project's map unless they set their own: data store
  names are the same across the application's modules. The messages are Studio's, with the lengths and
  the data store added.
- Studio keeps the limit in its data store settings (`nameLengthMode` of `DataStoreSettingsV2` in
  `jmix-studio.xml`: 63 by default, 30 set automatically for Oracle, or chosen by the user). jmix-lint
  doesn't read that file (decided 2026-11-25): it is IntelliJ's saved component state rather than
  project configuration, has changed format once (the older `dataStoreOptions` default to 30), and is
  keyed by IntelliJ module names that can't be derived reliably from Gradle projects. Nor does it infer
  the limit from the database in the datasource URL. A project that changed the limit in Studio sets the
  same values in `dbNameLengths`.

Entities compared with those of the module's compile classpath (see "How a rule is built" and
"Multi-module builds"):

| Rule | Checks |
|---|---|
| `JmixUniqueEntityName` | `@JmixEntity` or `@Entity` name that another entity of the module, the modules it depends on or the libraries declares |
| `JmixUniqueTableName` | `@Table` name that another entity of the same data store, in the module, the modules it depends on or the libraries, has as its table |
| `JmixReplaceEntityInSameProject` | `@ReplaceEntity` naming an entity of an application module of the build (one with a `@SpringBootApplication` class): the module itself, or a module it depends on |
| `JmixUnknownPropertyDatatype` | `@PropertyDatatype` id that no `@DatatypeDef` class of the module, the modules it depends on or the libraries has |

- An entity that declares the same name in `@JmixEntity` and `@Entity` names one entity. Studio's
  releases count both annotations and report such an entity alone as a duplicate; its `feature/jmix-lint`
  branch counts the name once (2026-12-01).
- The table of an entity without `@Table` follows JPA inheritance: its entity name, for a JPA entity whose
  nearest parent entity is stored with `JOINED` or `TABLE_PER_CLASS`, or that has none; none for a
  `SINGLE_TABLE` child, which is stored in its root's table. Only entities with `@Table` are reported, at
  its `name`, as in Studio. An entity that replaces its parent (`@ReplaceEntity`) is stored as any other child:
  Jmix does nothing with tables for the annotation. Studio's releases give it the parent's `@Table` whatever the
  strategy, so they miss a `@Table` with the name of such an entity; its `feature/jmix-lint` branch does so for
  `SINGLE_TABLE` only (`EntityDesignHelper.isStoredInReplacedTable`, 2026-12-22), in `EntityUtil.getTable` and in
  its Liquibase changelogs.
- Table names that aren't quoted are compared ignoring case, as databases fold them to one case; a quoted
  name (with `"`, `'` or `` ` ``) is the same only with the same spelling. Studio's releases compare the
  names with their case; its `feature/jmix-lint` branch ignores it the same way (2026-12-01).
- An entity isn't compared with its own parents and children: a `SINGLE_TABLE` child that replaces its parent
  (`@ReplaceEntity`) is stored in its table by design. Studio's releases report the replaced entity then,
  as `EntityUtil.getTable` gives the replacing one the replaced one's `@Table`; its `feature/jmix-lint`
  branch skips the entity's hierarchy too (2026-12-01). Neither tool reports a `JOINED` child that names
  its parent's table in `@Table`, which is rare.
- Table names are compared with the entities of the module, the modules it depends on and the libraries,
  as Studio's `feature/jmix-lint` branch does (2026-12-01); its releases compare the entities of all
  modules of the project, not libraries. Data stores are compared by name: `@Store`, else `main` for a JPA
  entity, as Jmix assigns them. Studio compares its data store objects.
- The entity that `@ReplaceEntity` names is looked up in the module and the modules it depends on, not in
  libraries: replacing an add-on's entity is what the annotation is for. Studio's `feature/jmix-lint`
  branch does the same (2026-12-01): there a library class belongs to the module that uses it, so with the
  libraries in scope an add-on entity would count as one of the application's. Its releases search all
  modules of the project.
- An empty `@PropertyDatatype` id means no datatype, as in Jmix, and isn't reported.

Application code, from signatures and method bodies:

| Rule | Checks |
|---|---|
| `JmixUnusedSaveResult` | `DataManager` / `UnconstrainedDataManager` `save()` whose result is dropped, except `save(SaveContext)`. Only if the project's Jmix has `saveWithoutReload()` (since 2.6) |
| `JmixIncorrectCreateEntity` | `new` of a `@JmixEntity` class, except `KeyValueEntity` |
| `JmixRepositoryIdType` | Repository ID type argument that differs from the entity's ID attribute type (boxed) |
| `JmixRepositoryPageableParameterMissing` | Jmix data repository method returning `Page<...>` without a `Pageable` parameter |
| `JmixInvalidEventListener` | `final` `@EventListener` / `@TransactionalEventListener` method of a class that isn't final, outside views and fragments |
| `JmixReassignmentInjectVariable` | Assignment to a field of a reference type annotated `@Autowired`, `@Inject`, `@Named`, `@Resource`, `@PersistenceContext` or `@ViewComponent` |
| `JmixInternalElementUsage` | Annotation, supertype, or type of a field, parameter, local variable or method result that is a class marked `@Internal`, itself or by its package |
| `JmixExperimentalElementUsage` | The same for `@Experimental` |

A final listener method only breaks in a Spring bean that is proxied (`@Transactional`, `@Authenticated`,
method security and so on): Spring calls it on the proxy, whose injected fields are null. So
`JmixInvalidEventListener`, like Studio's `EventListenerMethodInspection`, skips two kinds of classes:

- Views and fragments. Jmix calls their `@EventListener` methods by reflection on the instance itself
  (`EventListenerDependencyInjector`).
- Final classes, which every Kotlin bean is unless declared `open` (the Jmix 2.8 and 3.0 Kotlin templates
  apply `org.jetbrains.kotlin.jvm` only, not `kotlin-spring`). Spring can't subclass a final class, so a
  listener in one never runs on a class-based proxy. Checked on Spring Boot 3.4.4 (Spring 6.2.5) and
  4.0.8 (Spring 7.0.9) with Kotlin beans: a final class that needs no proxy works; one with a
  `@Transactional` method fails at startup ("Cannot subclass final class"), with or without an interface;
  with `spring.aop.proxy-target-class=false` it fails at startup too, because the listener method isn't on
  the interface of the JDK proxy. Only an `open` class with a final listener method and a `@Transactional`
  method fails silently: the event throws a `NullPointerException` on an injected field.

- `JmixUnusedSaveResult` isn't reported when the `DataManager` on the project's classpath has no
  `saveWithoutReload()`: the method was added in Jmix 2.6 (`UnconstrainedDataManager`, jmix commit
  `2c73991b02`, issue #4377), and before that there is nothing to suggest. Studio's `feature/jmix-lint` branch
  does the same by the module's Jmix version (`PlatformVersion.jmix_2_6_plus`, 2026-12-21); its releases report
  from Jmix 2.0 on, with a suggestion and a quick fix that don't compile on 2.0–2.5.
- `JmixReassignmentInjectVariable` reads the field stores (`putfield`) of all methods, lambdas included,
  and for Kotlin the calls of a property's setter, which is how Kotlin assigns a property that isn't
  private. Left out, because the source has no assignment there: the store of an initializer (in a
  constructor or static initializer, on a line of the field's declaration; Studio checks assignment
  expressions only), the setter Kotlin generates, and the synthetic accessor (`access$setName$p`)
  through which a Kotlin object or nested class assigns a private property, whose calls are reported
  instead. Whether `setName` is generated or written in the source is decided from the source: a
  function written there assigns like any other, and a call of it isn't an assignment. The field is
  found wherever it is declared (the class, a nested class, another file), and `static` fields are left
  out, because Spring doesn't inject them; Studio does the same as changed on `feature/jmix-lint`.
- `JmixInternalElementUsage` and `JmixExperimentalElementUsage` follow Studio's declarations: annotations,
  supertypes, fields, parameters and results of methods and constructors written in the source (not the
  ones a compiler adds, such as those of a Kotlin data class), and local variables from the local
  variable tables (javac writes them with `-g`, Gradle's default). A Kotlin property is found once, not
  as field and accessors. Type arguments and calls aren't checked, as in Studio. The marker is looked up
  on the class and on its package (`package-info`). Classes in `io.jmix` packages are Jmix's own code
  and are skipped, as in Studio. A finding points at the type in the declaration (each use of a type
  at its own place), or for a local variable whose type isn't written (Kotlin), at its name. A local
  variable declared without a value is found at its declaration above the first assignment.
- The constructors of anonymous and local classes aren't checked: their parameters are the values the
  class captures, which nothing in the source declares there. The parameter of a lambda passed to a
  Kotlin inline function (`forEach`, `let`) is a local variable of the caller, with a line inside the
  inlined code; the class's source map (SMAP, `KotlinDebug` stratum) gives the line of the call, where
  the finding is. The implicit `it` isn't reported: Studio has nothing to point at there.

Design-time security roles (resource role interfaces and their policy annotations, single or repeated):

| Rule | Checks |
|---|---|
| `JmixDesignTimeRoleEntityAttributePolicy` | Attribute given both `VIEW` and `MODIFY` by `@EntityAttributePolicy` annotations of a role for the same entity class |
| `JmixDesignTimeRoleExcessPermission` | `"*"` listed with other values in `@MenuPolicy`, `@ViewPolicy` (`@ScreenPolicy`), `@SpecificPolicy` or `@EntityAttributePolicy` |
| `JmixDesignTimeRoleScreenPolicy` | View menu item granted by `@MenuPolicy` whose view the role's `@ViewPolicy` annotations, its own or inherited, don't grant |
| `JmixDataLoadInRowLevelPredicate` | Data load in a `@PredicateRowLevelPolicy` method of a `@RowLevelRole` interface, the lambdas and anonymous classes written in it included |
| `JmixDesignTimeRoleDuplicatedCode` | Resource role whose `code` another resource role of the module, the modules it depends on or the libraries has |
| `JmixDesignTimeRoleDuplicatedName` | The same for the role's `name` |
| `JmixDesignTimeRoleAbsentScreenInspection` | The role's own `@MenuPolicy` naming a menu item that doesn't exist, or a view item whose view doesn't exist; its own `@ViewPolicy` naming a view that doesn't exist |

- A data load is a call, as Studio's `DataLoadCallInspection.isDataLoadCall` recognizes it, of a
  `load...` method of `DataManager` or `UnconstrainedDataManager`, or of a method of a
  `JmixDataRepository` that doesn't write (`save...`, `delete...`, `remove...`, `flush...`), isn't
  one of `Object`'s and isn't `create()` (it instantiates an entity) or `getDataManager()`, on a subtype
  of those (`jmix/DataLoads.kt`). The predicate is usually a lambda
  returned by the method, so its body is read with `bodyInstructions`. A Kotlin interface compiles the
  body of a method with a default to its `$DefaultImpls` class, which is read instead.
- The duplicated code and name compare resource roles only, as Studio does in effect (it reads the
  attribute of `@ResourceRole`, which a row-level role doesn't have). The finding names the first other
  role: the module's own, then the classpath's.
- `JmixDesignTimeRoleAbsentScreenInspection` follows Studio's aggregated menu model: the menu files of
  the module and of the add-ons, and the items Jmix generates for the views of entity templates
  (`@ListViewTemplate`, `@DetailViewTemplate` with `parentMenu`, Jmix 3.0 and later). A menu id that names
  a view item (`id` or `view`) needs its view; otherwise any item or submenu with that `id` or `view`, or
  without either a bean item `bean#beanMethod`, will do. Views are the `@ViewController` classes of the
  module and its classpath, the fragments there by their simple class name, as Studio's view loader lists
  them, and the template views (`viewId`, else the entity name with `.list` or `.detail`). `*` is skipped.
- Policy annotations are read from the role's own methods: written once, or repeated, which the
  compiler puts in the `...Container` annotation. Only Flow UI's (`io.jmix.securityflowui`) are read:
  Classic UI's `@ScreenPolicy` and `io.jmix.securityui.role.annotation.MenuPolicy` are out of scope.
- `JmixDesignTimeRoleScreenPolicy` looks the menu items up in the menu configuration files of the module, and
  in those of the Jmix modules on the compile classpath (add-ons such as `jmix-security-flowui` or
  `jmix-reports-flowui`, and the modules of the build it depends on), which their `module.properties` name in
  `jmix.ui.menu-config`. Studio reads the same files through `CommonMenuLoader`. A menu id that isn't found is
  skipped, as in Studio. A view granted by class (`@ViewPolicy(viewClasses)`) counts by the id Jmix infers for
  it (`ViewDescriptorUtils.getInferredViewId`): the `value` of its `@ViewController`, else its `id`, else the
  class name after the last dot (`Outer$Inner` for a nested class).
- `JmixReassignmentInjectVariable` and these two rules follow Studio as changed on its
  `feature/jmix-lint` branch (2026-11-26 and 2026-11-27). Studio releases before that:
  - count only the `javax` versions of `@Inject`, `@Named` and `@Resource` as injection, so they miss
    the `jakarta` ones of Jmix 2.x and later projects;
  - read `screenIds` of the view policy whatever the UI, so they never report an excess permission in
    Flow UI's `@ViewPolicy(viewIds)`;
  - don't count views granted by class, and report their menu items;
  - report assignments only to injected fields of the file's top-level classes, `static` ones
    included.

Reports:

| Rule | Checks |
|---|---|
| `JmixDesignTimeReports` | `@ReportDef` classes: report code, unique among the reports of the module, the modules it depends on and the libraries; one root `@BandDef`, declared first; band names and parents; streaming bands (one, first level, horizontal, no children, one SQL or JPQL data set); at least one `@TemplateDef`, unique codes, one default; unique input parameter aliases; delegate methods public, non-abstract, without parameters |

- Findings point where Studio's do: at the attribute that is wrong (`parent`, `streaming`, `orientation`,
  `dataSets`, `code`, `isDefault`, `alias`), else at the annotation or the class. Repeated annotations
  are told apart by their position in the source (`LintContext.locateAnnotation` with an index), and
  attributes by `SourceAnnotation.namedArguments`.
- A duplicated report code is reported at the class, with the first other report class that has it: the
  module's own, then the classpath's.

Flow UI views:

| Rule | Checks |
|---|---|
| `TransactionalAnnotationUsageInspection` | `@Transactional` on a view or fragment controller or its methods |
| `JmixIncorrectCreateGuiComponent` | `new` of an `io.jmix.*` class that extends Vaadin's `Component` |
| `JmixFlowThemeUtilityClasses` | String field of a `@ThemeUtilityClasses` class that isn't `public static final` |
| `JmixFlowViewController` | A view or fragment controller of the module whose `@Route` value another one of the module, the modules it depends on or the libraries has, and a fragment controller whose content type, the type argument of `Fragment`, isn't a superclass of the class of its descriptor's content element |
| `JmixUiControllerClassAnnotations` | `@EditedEntityContainer` or `@LookupComponent` naming an id the descriptor doesn't have, or on a class that isn't a view or fragment |
| `JmixInvalidEventHandler` | `@Subscribe` method outside a view or fragment, with a return value, without a single event parameter or with one of a type its target doesn't publish, or whose target id the descriptor doesn't have or puts in a lazy tab |
| `JmixScreenControllerInjects` | Component, action, data container or data loader injected into a view or fragment (`@ViewComponent`, or a required `@Autowired`) whose id the descriptor doesn't have or puts in a lazy tab, or whose field the object Jmix creates for the element isn't an instance of, and a `MessageBundle` injected with `@Autowired` since Jmix 2.3 or with `@ViewComponent` before |
| `JmixInvalidInstalledDelegate` | `@Install` method outside a view or fragment, whose installation point the target's class doesn't have or that can't take a delegate, whose parameters don't fit the delegate, or whose required target id the descriptor doesn't have |
| `JmixTooManyComponentRenderersInGrid` | More than three `ComponentRenderer`s for one grid in one source file |
| `JmixDataLoadInGridColumnRenderer` | Data load in a lambda that renders grid cells |

- `JmixTooManyComponentRenderersInGrid` counts, per source file and grid, the `addComponentColumn` calls
  and the `addColumn` calls whose first argument is a `new ComponentRenderer`, on a Vaadin `Grid`, and the
  `@Supply(subject = "renderer", to = "<grid>.<column>")` methods of a view or fragment, for a
  `dataGrid`, `treeDataGrid` or `groupDataGrid` of its descriptor, that create a `ComponentRenderer`. Each
  of them is reported. Which grid a call is made on:
  - a field, the result of a method without parameters (a getter by its property: `getOrdersGrid()` is
    `ordersGrid`, which is also how a class reads its own Kotlin property that isn't private) and the grid
    id of `@Supply` are one grid by their name, so a field, its getter and the id of the same name are one
    grid, as in Studio;
  - a parameter or local variable is one grid within the method it is written in, lambdas and anonymous
    classes included (`EnclosingMethods`), where the compiler passes it as Kotlin's `$grid` parameter or
    Java's `val$grid` field. Variables of the same name in different methods are different grids;
  - `this`, and Kotlin's receiver variables of `apply`, `with` and `run` (`$this$...`), aren't counted:
    in the source those calls have no receiver, and Studio doesn't count them either.
- `JmixDataLoadInGridColumnRenderer` looks at the lambdas passed to a call that makes or configures a
  renderer: a constructor or method of a Vaadin `Renderer` subtype, or a method that returns one, such as
  `new ComponentRenderer<>(item -> ...)` or `LitRenderer.of(...).withProperty("x", item -> ...)`, and
  `Grid.addComponentColumn(item -> ...)`, which Vaadin implements as `addColumn(new ComponentRenderer<>(...))`.
  The lambda's body is read with `bodyInstructions`; data loads are those of `JmixDataLoadInRowLevelPredicate`.
  Method references and anonymous classes passed instead of a lambda aren't checked, as in Studio, and
  neither is a value provider (`grid.addColumn(item -> ...)`): it isn't a renderer, though it runs for every
  row as well.
- These three rules follow Studio as changed on its `feature/jmix-lint` branch (2026-11-30): Studio's
  releases count variables of the same name in different methods as one grid and a getter by its own name,
  don't look at `addComponentColumn` for data loads, and count `create()` and `getDataManager()` of a
  repository as data loads.

Flow UI descriptors (and, for some checks, their controllers):

| Rule | Checks |
|---|---|
| `JmixProvidedAttributeForFragmentInspection` | `provided="true"` on a data container or loader of a view or main view descriptor |
| `JmixPropertyFilterOperation` | `propertyFilter` whose operation doesn't fit the type of its property |
| `JmixFlowViewDescriptor` | Duplicate ids, ids that aren't Java identifiers, collection loaders that load every instance, `itemsQuery` without `:searchString`, nested data containers the fetch plan doesn't load, detail actions outside detail views, duplicate property names in a fetch plan, duplicate grid column ids, editable columns of a read-only loader, card title and header conflicts, more than one component where one is allowed, URL query parameters bound to a missing or wrong component, more than four components in a `boardRow`, form layout attributes that have no effect, and children the UI kits don't allow a component (too many, too many of a tag, class or limited element, of a class it doesn't allow, icon elements without one child). Not number attributes or the data binding of form fields, which need the properties of Studio's component library, icon sets (icons) or application properties (`dataStore`) |

- A controller's descriptor is the `value` (else `path`) of `@ViewDescriptor` or `@FragmentDescriptor` of
  the class or a superclass, relative to the class's package unless it starts with `/`, as Jmix resolves
  it; only descriptors among the module's resources are found. The reverse, the controllers of a
  descriptor, are the module's view and fragment classes whose descriptor it is. An id is found if any
  element of the descriptor has it; for a `@Subscribe` path such as `dataGrid.create`, the first part.
  Studio looks ids up in its component library, which knows which elements can be injected.
- A view descriptor that extends another is merged into it as Jmix merges them, and the rules read the
  merged descriptor (`DescriptorScope`). Jmix merges a descriptor into the one the `extends` attribute of its
  root names, a resource path, and so on up (`XmlInheritanceProcessor`; fragment descriptors don't have it).
  `DescriptorInheritance` looks a parent up among the module's resources, those of the modules of the build
  it depends on and the class directories and jars of the compile classpath, by its path without a leading
  `/` or `classpath:`. `DescriptorMerge` merges as `jmix-flowui` 3.0.3 does: an element of the extending
  descriptor is merged into a child of the element its parent was merged into, the roots first; a fetch plan
  property into the one with the same `name`, a fetch plan into the one with the same `name` and `entity` or
  `class`, else into the first fetch plan of a container with the same id, a button without an id by its
  `action`, a column without an id by its `property`, else `key`, an element with an id by its id, and any
  other element into the single child with its name. Merging adds the extending element's attributes and
  replaces the text if the extending element has any; an element that isn't matched is added, at its
  `ext:index` if it has one. So an element with a parent's id written under another parent is a second
  element with that id. Jmix throws for an `ext:index` out of range; the element then stays where it is,
  or is added at the end. Studio's `XmlInheritanceProcessor` merges Flow UI descriptors with the same
  locators; its `feature/jmix-lint` branch moves an element as Jmix does, removed first and then inserted at
  the index (before, one moved forward landed one place short), adds a new one at an index out of range at
  the end instead of dropping it, and reads `ext:index` in the `ext` namespace each descriptor declares, as
  Jmix's processor of each document does, not in the extending descriptor's alone (2026-12-04).
  When a parent isn't found, or the chain loops, the descriptors found are merged and an id that isn't found
  isn't reported missing. An element may then be one of the missing parent's that the descriptor repeats in
  part, so the checks that find something absent from an element aren't made (2026-12-02): a loader without
  a query, a nested container without a fetch plan or whose path the fetch plan doesn't load, auto-responsive
  attributes without `autoResponsive="true"` and an `itemsQuery` query without text (`JmixFlowViewDescriptor`),
  and every path of `JmixAttributeNotExistsInFetchPlan`. What the descriptors found have is still checked:
  ids, duplicates, children, attributes they give. A parent isn't found when its path is wrong, which Jmix
  fails on too, or when it is in a library that isn't on the compile classpath. Studio's `feature/jmix-lint`
  branch leaves out the same checks; it reads the descriptor alone then, without the parents it finds, so it
  sees fewer ids and duplicates than jmix-lint in that case.
- A finding about the merged descriptor is reported where the descriptor itself has what it is about: the
  attribute it gives (the last one merged), or for an element, the element it repeats; not where only a
  parent has it, which is the parent's own check's to report, or nobody's for a parent in a jar. So a column
  added to a grid of the parent is checked against the parent's data container with the fetch plan the
  descriptor adds to, a loader repeated to change an attribute has the parent's query, and a component
  repeated inside a tab that the parent makes lazy is in a lazy tab. An element of the parent that the
  descriptor repeats is reported in both when the merged element has the problem, such as an empty loader;
  a problem the descriptor makes for an element only the parent has, such as a fetch plan it changes for the
  parent's columns, isn't reported. This applies to the targets of `JmixInvalidEventHandler`,
  `JmixInvalidInstalledDelegate` and `JmixScreenControllerInjects`, the ids of
  `JmixUiControllerClassAnnotations`, the grids of `@Supply` renderers in
  `JmixTooManyComponentRenderersInGrid`, and every check of `JmixFlowViewDescriptor`,
  `JmixAttributeNotExistsInFetchPlan` and `JmixPropertyFilterOperation` (2026-12-02).
- Studio's releases look in the descriptor itself, except for the data containers of
  `AttributeNotExistsInFetchPlanInspection`. Its `feature/jmix-lint` branch merges the same way, with the
  `XmlInheritanceProcessor` it had for Classic UI screens and the view designer (2026-12-02): for Flow UI
  descriptors it matches as Jmix's Flow UI does (fetch plans and their properties, columns), it no longer
  copies the root's `extends`, it keeps for each merged tag the tag of the file it comes from
  (`ORIGINAL_ITEM`, which a child added to a tag no longer overwrites on it, and `COPY_ORIGINAL` for what is
  only copied), it stops at a loop, and the merged copy takes the descriptor's file for its module. Ids are
  looked up in the merged copy and return the tag of the file it comes from; the lazy tab of
  `InvalidEventHandlerInspection` and `ScreenControllerInjectsInspection`,
  `AttributeNotExistsInFetchPlanInspection`, `PropertyFilterOperationInspection` and the checks of
  `FlowViewDescriptorInspection` that jmix-lint has read the merged copy and report on the descriptor's own
  tag or attribute. The checks of `FlowViewDescriptorInspection` by the component library (the children a
  tag may have) stay on the descriptor's own tags. The class of a `fragment` or a generic `component` that
  the descriptor repeats without its `class` is the one a descriptor it extends gives, as jmix-lint reads it
  from the merged element: Studio's branch reads it from the merged tag in
  `ScreenControllerInjectsInspection` (`FlowViewInspectionsService.inspectField`),
  `InvalidEventHandlerInspection` and `InvalidInstalledDelegateInspection` since 2026-12-04; before, it read
  the repeated tag, which names none, and took `Fragment`. The merged copy is cached until a descriptor of
  the chain or the project's roots change, and until any PSI change while a parent isn't found (2026-12-04;
  before, until any PSI change); a tag of a file is found in it through a map built once with it
  (`InheritedDescriptor.merged`), not by walking it. The view designer's merged copy
  (`FlowView.getProcessedRootTag`) is kept apart, as "add attribute to views" writes into it (decided
  2026-12-04; Studio's `docs/merged-view-descriptors.md`). Renaming a controller field injected by its name
  renames the id of the element only where the descriptor alone declares it. For an element that a
  descriptor it extends declares, repeated or not, the id is kept and the field renamed alone: that
  descriptor, its controller and the other descriptors that extend it know the element by the id, one in a
  library can't be changed, and a repeated element with another id is merged as a new element
  (`ControllerInjectedFieldRenames`, 2026-12-04). A Java field's rename reports it as a conflict first. A
  Kotlin property's doesn't: Kotlin's own processor of a property comes before Studio's, which IntelliJ
  then only asks for more renames, not for conflicts. Since ids were looked up in the merged copy
  (2026-12-02), the rename changed the id in the parent's file; before, it found nothing and renamed the
  field alone. A Kotlin field whose `@ViewComponent` gives the id is renamed alone, as a Java one is;
  before, the id was renamed to the field's new name.
- A class whose descriptor isn't found, such as a base class of views, isn't checked for missing ids.
  Studio reports every id of such a class as missing; it doesn't since its `feature/jmix-lint` branch
  (2026-11-27). `@EditedEntityContainer` and `@LookupComponent` are inherited, so a base class of views
  or fragments counts as a UI controller there too.
- Only a lazy tab of a `tabSheet` other than its first is lazy, as Jmix's `TabSheetLoader` loads it;
  Studio's releases also take the first tab and tabs of `tabs`. Its `feature/jmix-lint` branch leaves the
  first tab out (2026-11-27), and for injected components the tabs of `tabs` too, which `tabs` doesn't load
  lazily, having no content; and it reads `lazy` in any case, as `Boolean.parseBoolean` does (2026-12-04).
  `JmixScreenControllerInjects` names the tab `tabSheet.tab`, as Studio names it in this message (the id it
  injects a tab with); when the tab sheet has no id, by the tab's id, where Studio's name is empty.
- `JmixScreenControllerInjects` checks the fields of a view or fragment controller whose descriptor is
  found, as Studio does. The id of a `@ViewComponent` is its `value`, else the field name; of an
  `@Autowired` field the field name. The field's class decides whether it is looked up, in Studio's
  order: a facet, a data container (`InstanceContainer`), a data loader, a data context, an action, a
  Vaadin component (or a class of the maps add-on); only containers, loaders, actions and components are,
  and a field whose class isn't on the classpath isn't. A `MessageBundle` belongs in a `@ViewComponent` field:
  `ViewElementsDependencyInjector` creates it. Until 3.0 Jmix also injects it into an `@Autowired` field:
  `ReflectionCacheManager.getAutowiringAnnotationClass` collects those, deprecated and "only needed for
  messageBundle bean". Jmix 3.0 removed that (commit `d5e547599f`, "Get rid of deprecated API"), and such a
  field keeps the bundle Spring creates, without a message group. The rule tells it by whether
  `ReflectionCacheManager` refers to `Autowired` (2.4.2 to 2.5.0 do, 3.0.2 to 3.1.1 don't; 2.8.0 does by its
  source) (2026-12-11); without `jmix-flowui` it assumes the latest version. Before 2.3 Jmix injected it into a
  field with either annotation, and Studio expects `@Autowired` there; the rule reported that case as an `INFO`
  until Jmix 2.5 became the minimum (2026-12-21).
- The class an element of a descriptor stands for comes from the UI kits on the compile classpath, as Studio's
  `FlowComponentLibrary` reads them (`ComponentLibrary`, 2026-12-02): the methods of the interfaces annotated
  `@StudioUiKit` (in `jmix-flowui-kit`, the add-ons and the module), annotated `@StudioComponent`,
  `@StudioElement`, `@StudioElementsGroup`, `@StudioAction`, `@StudioActionsGroup`, `@StudioDataComponent` or
  `@StudioFacet` with the element's name, namespace and class. The annotations are kept in the class files
  (`CLASS` retention) with the members they set only; a member they don't set has the default the annotation's
  declaration gives, read from the annotation's class as Studio's PSI reads it (`ProjectClasses.withDefaults`,
  2026-12-03): an actions group's element is `actions`, an element's `unlimitedCount` is true and a group's
  false. Jmix 2.5 writes the properties of an element inline, 3.0 in property groups, interfaces annotated
  `@StudioPropertyGroup` that extend others. What a component, element, facet, data component or action holds
  is composed as Studio composes it (2026-12-03): the elements, element groups and the actions group whose
  `target` names its class or a class it extends, its tag (`tag:`) or its identifier (`identifier:`), and
  whose `unsupportedTarget` doesn't; of several of one name, the one in its namespace or whose target names it
  (`filterOverriddenDescriptions`). A group holds the elements, or actions, whose class extends its
  `elementClassFqn` or `actionClassFqn`, unless it excludes them; in a component, those whose
  `unsupportedTarget` the component isn't. Before Jmix 2.7, told by the version in the name of the
  `jmix-flowui-kit` jar (the latest Jmix without one), a `properties` group doesn't target every component
  (Studio's `adjustTarget`). An element is looked up as Studio's `getDescription` does. First a component,
  facet or data component, or the `data` and `facets` elements Studio describes itself, by its name alone, as
  Jmix finds the loader of a component by the local name whatever the namespace (`LoaderResolver`: the
  components the application and the add-ons register, `CustomComponentsLoaderConfig`, then Jmix's own,
  `LayoutLoaderConfig`); the root `mainView` of a tabbed-mode main view, a name Jmix's main view has too, by
  its namespace. A name that an element or an element group has too is looked up in the element around it
  first, as the loader of a component reads the elements it has by their names (`CardLoader`, `ChartLoader`):
  it is that element whatever component has the name, and the component when the element around it has no such
  one or isn't known. These are the names of Studio's `ELEMENT_AS_COMPONENT_NAMES` (`collection`, `instance`,
  `component`, `icon` and others) and those the kits give both an element and a component: in Jmix 3.1.0's
  kits the `footer` of a card and of a login overlay, the `genericFilter` of URL query parameters, the
  `emphasis` and `anchor` of a chart's series, the `code` and `footer` of the AI chat's components, and others
  (2026-12-04). Else an element is looked up among what the element around it holds, that one looked up the
  same way up to the nearest element around that is described by its name alone, as the loader of a component
  reads the elements below it: a component whose name no element or element group has (Studio's
  `isAnchorName`), or the root (2026-12-04); else by its name in its namespace (a kit without one stands for
  Jmix's own view, fragment and main view namespaces), a component, facet, data component or group; the
  `actions` of a view, fragment or main view is the actions group that targets its controller's class. An
  element no kit reaches this way, such as one inside an element of an add-on that isn't on the classpath,
  isn't known; before 2026-12-03 jmix-lint took an element by the class of the element around it, or by its
  name alone when all elements of the name had one class. An action of an `actions` element is looked up by
  its `type`, the base action without one, among all actions, not only those of the group. Studio's releases
  look in the element around first for the names of `ELEMENT_AS_COMPONENT_NAMES` only, so that the `footer` of
  a card, for example, takes the description of the HTML component, and give such a name nothing when the
  element around isn't known; and they look the elements around up two levels (three in the maps namespace and
  inside an `icon`) and the outermost by its name, so that an element deeper below its component, such as the
  `emphasis` of the `markPoint` of a chart's series, isn't known, or takes the description of the component of
  its name. Its `feature/jmix-lint` branch does as jmix-lint does (`FlowComponentLibrary.getComponent` and
  `getDescriptionInTree`, 2026-12-04). Both looked a component up in its namespace for a day (2026-12-03);
  that was dropped, as Jmix doesn't, so that a kit without a namespace whose tags are written with a prefix,
  or one with a namespace whose tags are written without it, would load and not be found. The class Jmix
  creates is the one the attribute marked `useAsInjectionType` names (the `class` of a `fragment` or of a
  generic `component`) when it is on the classpath, else the kit's class; nested classes, which the kits name
  with a dot, are found too. The `editorActionsColumn` of Jmix's `dataGrid` and `treeDataGrid` is a
  `DataGridColumn` (`ComponentLibrary.createdClass`): the kit describes it with `EditorActionsColumn`, a class
  that isn't public and only describes the element, while `AbstractGridLoader.createEditColumn` adds the
  column with `addComponentColumn`, which returns a `DataGridColumn`. It is the type a field is injected with,
  the class whose events and delegates it has, and in Studio's `feature/jmix-lint` branch also the type its
  "Inject" action generates (`FlowComponentUtils.findEditorActionsColumnClass`, used by
  `FlowComponentTypeResolver`, `FlowInstallPointScanner` and the event and delegate types of
  `FlowComponentLibrary`, 2026-12-07). Before, both tools asked for the kit's class, which no field can have,
  and by reading Studio's "Inject" action generated a field of it, which wouldn't compile; the structure
  checks still take the kit's class. The editor column of `groupDataGrid` keeps the kit's class: the add-on's
  loader wasn't read. The kit of an add-on that isn't on the classpath names classes that aren't found, so its
  elements aren't compared; without `jmix-flowui-kit` nothing is. Measured on jmix-crm (Jmix 3.0.3): 501
  elements from 33 kits. The actions of the module and its classpath outside `io.jmix` are added as Studio
  adds them (`FlowActionUtils.findCustomActions`): classes annotated `@ActionType` that extend `BaseAction`
  and aren't abstract, as Jmix registers concrete classes only
  (`ActionsConfiguration.isCandidateViewController`); before 2026-12-04 both tools took an abstract base with
  the type of the action that extends it, so that the type had two classes and wasn't compared. One with the
  type of an action a kit describes replaces it, as in Jmix: `ActionsImpl` sorts the action configurations in
  the order of the modules, so that the application's actions override the standard ones. With two classes of
  one type, the one of the last module wins in Jmix; which that is isn't known here, so the action isn't
  compared (2026-12-02). Studio's releases keep the kit's class for a type a kit describes; its
  `feature/jmix-lint` branch takes the application's class in `FlowComponentTypeResolver`, which Studio also
  uses for the type of the fields it generates.
- The children a component allows (`DescriptorStructure`, 2026-12-03) follow Studio's
  `FlowViewDescriptorInspection.checkSubTags`, on the descriptor's own elements, not merged into the
  descriptors it extends. An icon element (`icon`, `clearButtonIcon`, `dropdownIcon`, `downloadButtonIcon`,
  `dropLabelIcon`, `uploadIcon`) has one child unless it has an `icon` attribute (an `uploadIcon` has one
  whatever its attributes): "<icon> tag should have exactly one subtag". A component, element, facet or data
  component has no more children than `availableChildren.totalChildrenCount` ("can not have more than 2 sub
  tag(s)"). A child that is one of its elements, element groups or its actions group appears once if it is
  an actions group, a group or an element with `unlimitedCount = false` ("can not have more than 1
  <columns>"); so does an element with `unlimitedCount = false` in an element group ("<columns> can not have
  more than 1 <editorActionsColumn>", which Jmix rejects when it loads the grid:
  `AbstractGridLoader.loadColumns`). Its other children, the components, are counted by their tag against
  each `availableTags` entry, or all together for `ANY_TAG`, and by their class against each
  `availableClasses` entry, or all together for `ANY_CLASS`, those with `enableInspection` only ("can not
  have more than 1 child tag of class …", "can not have sub tags"); with no `availableTags`, a component of
  none of the classes "can not be child of" it. The class of a child is the one a `fragment` or a generic
  `component` names, else its description's; one that isn't known isn't counted by class. Only the first
  count exceeded is reported, as in Studio. Studio's releases end the check at the first count exceeded of a
  component with several entries (a `return` inside a `forEach`), so that a child of a class none allows
  isn't reported then, and compare an `availableTags` entry with a namespace alias (`alias:name`, which the
  kit's documentation allows) with the local name, which never matches, and don't check the elements of a
  group; their `feature/jmix-lint` branch reports the child, compares the local name with the entry's name
  without the alias, as Jmix finds a component by its local name, and checks the elements of a group, as
  jmix-lint does (2026-12-03 and 2026-12-04). No kit of Jmix 3.0.3 has an entry with an alias. What the kits
  say makes some checks weaker or stronger than they look: the `content` of an `html` is an element of
  `Html` (unlimited), so the `availableTags` entry for it never counts anything; an `emptyStateComponent`
  with two components is reported twice, by its class entry and by the check of a single child, in Studio
  too; the `decal` of the charts kit, limited to one, is a member of the `decals` group of a chart's `aria`
  by its class, so two `decal` there are reported, though Jmix's XSD allows any number (Studio's designer
  offers one there too). And some get no check: three components in a `split`, a button directly in a
  `tabSheet`, a component inside a `button` or a `textField`, and two loaders or fetch plans in a `collection`
  aren't reported, by either tool, because the kits of Jmix 3.0.3 say nothing about them (review of 2026-12-03).
  The `ANY_TAG` entries with `maxCount = 0` of `h1` to `h6` and the other HTML
  components, which do take children, are turned off in Jmix 2.8 and 3.x with `enableInspection = false`.
  Jmix 2.5's kit has no `enableInspection`, so jmix-lint doesn't check such an entry from a kit without it.
  Studio checks it there ("<h2> can not have sub tags" on petclinic's main view); the difference is
  deliberate (2026-12-03).
- `JmixScreenControllerInjects` compares a field with the class of the object Jmix creates for its element
  (for an id such as `dataGrid.create` or `dataGrid.name`, the action or the column of the component), raw,
  as Studio's `FlowComponentTypeResolver` does: the field's class must be that class or a superclass or
  interface of it, and its type arguments aren't compared. An action without a `type` is a custom one, which
  a field of any subclass of `BaseAction` can hold. The message is Studio's: "Injected type is incorrect
  (should be `<simple name>`)". A wrong type is reported instead of a lazy tab. Jmix puts elements into
  `@ViewComponent` fields only (`ReflectionCacheManager.getAutowireElements`), so an `@Autowired` field is
  compared, and checked for a lazy tab, only when its class is one the missing element is reported for: a
  Spring bean such as `Notifications` in a field named like an element isn't. Studio's `feature/jmix-lint`
  branch does the same for Flow UI (2026-12-02); its releases compare any field.
- `JmixFlowViewController` compares the type argument of `Fragment` that a fragment controller extends
  with the class of the first element of its descriptor's `content`, as Studio's
  `FlowViewControllerInspection` does, and reports at the controller when that class isn't the type
  argument or a subclass of it: "Fragment content type (`T`) and XML content type (`element` : `Class`)
  don't match". A type argument that is a type variable, or a class that isn't on the classpath, isn't
  compared: a generic base class of fragments with a descriptor leaves the type to its subclasses. Studio's
  releases report a type variable; its `feature/jmix-lint` branch doesn't (2026-12-02).
- Only the fields a controller declares are checked, in both tools. Jmix also injects the fields of its
  superclasses (`ReflectionCacheManager` reads them all), so a `@ViewComponent` field of a base class
  without a descriptor of its own is never compared with the descriptors of its subclasses. Studio inspects
  one file at a time and would have to search the subclasses from the base class's file; jmix-lint doesn't
  report what Studio can't (decided 2026-12-01).
- `JmixInvalidEventHandler` and `JmixInvalidInstalledDelegate` accept a `@Subscribe` or `@Install` method in
  any subclass of `View` or `Fragment`, abstract or not, with `@ViewController` or without: a base class of
  views passes it on to its subclasses. And in an interface: Jmix reads the methods of a view with Spring's
  `ReflectionUtils.getUniqueDeclaredMethods`, which includes the default methods of the interfaces it
  implements. Any other class, abstract or not, is reported. Studio's releases accept, for event handlers
  only, any interface and any abstract class of a Flow UI module, and report a base class of views that
  isn't abstract; its `feature/jmix-lint` branch checks both as jmix-lint does (2026-12-01), and finds the
  installation point of a delegate of the data context there too (`FlowHandlerUtils.isInstalledMethod`,
  2026-12-04), where it reported "Unable to find installation point for delegate".
- In `JmixInvalidInstalledDelegate` a blank `to` targets the controller itself, as Jmix's
  `AutowireUtils.getViewTargetInstance` installs it, and a target isn't looked up when the class's
  descriptor isn't found. Studio's releases report both as a missing component; its `feature/jmix-lint`
  branch doesn't (2026-12-01), and doesn't report an unknown installation point for a target it can't look
  up either. The installation point of a blank `to` is a method of the controller's class, as in Jmix;
  Studio doesn't look there and reports it as unknown, so a view with a setter of its own for the delegate
  is reported by Studio only.
- Generic types are read from the signatures of the class files (`JvmType`): `ProjectClasses.hierarchy`
  gives the supertypes of a class with the values of their type variables, as Studio's
  `TypeConversionUtil.getSuperClassSubstitutor`, and puts them into the methods the class inherits. A
  functional interface is one whose abstract methods have one name, as Studio's
  `InstalledMethodsUtils.isFunctionalInterface` counts them, and its parameter types are those of its first
  abstract method (2026-12-02).
- The event type of `JmixInvalidEventHandler` follows Studio's `FlowSubscriptionDescriptionScanner` and
  `FlowComponentLibrary.findExpectedSubscribeEventTypeFqn` (`ComponentHandlers`). The class of the target
  is the one a `fragment` or a generic `component` names, else that of its element in the UI kits; for an
  id such as `dataGrid.create` or `dataGrid.name`, the action or the column. Its events come from the
  public methods of the class and its supertypes that return a `Registration` or a `Subscription` and take
  one listener: the listener's type argument, or the bound of a wildcard one, or for a `SelectionListener`
  the parameter of its method; an event class named `*Event` that extends `EventObject` or
  `ApplicationEvent`, or a `SelectionEvent`, not marked `@Internal` or `@StudioIgnore`. A method that isn't
  public counts for a component's event only. An event gets a subject, the method's name without `add`, if
  another method has its type; a handler with a subject is compared with the events of that subject only,
  and none with an unknown one. The parameter fits if its raw class is the event's, or one extends the
  other; a type variable, a wildcard or a class that isn't on the classpath fits anything. The message
  names the first event, which depends on the order of the supertypes: jmix-lint takes the class, then each
  supertype before its own supertypes, the superclass before the interfaces; Studio takes PSI's
  `getAllMethods`, so for a class with several events the two may name a different one. A part of a
  component other than an action or a column, and an id with `.@`, isn't checked.
- A part of a component that an id such as `dataGrid.create` or `dataGrid.name` names is found as Jmix's
  `getSubPart` finds it (`DescriptorElements.componentPart`): an action of the component's `actions`, or a
  column of its `columns` by its key, which `AbstractGridLoader` gives as its `key`, else its `property` (an
  `editorActionsColumn` without a key is `editorActionsColumn`); a property path is in brackets, as in
  `dataGrid.[customer.name]`. Studio finds them by the same ids (`FlowInjectHelper.getColumnLocalIdValue`). A
  part that a `dataGrid` or a `treeDataGrid` doesn't have is a missing target for `JmixInvalidEventHandler`,
  `JmixInvalidInstalledDelegate` and `JmixScreenControllerInjects`, as Jmix doesn't find it
  (`DescriptorElements.isMissingGridPart`): `AutowireUtils.findMethodTarget` gives none, and the injector
  throws for a required handler or delegate; `AbstractElementsDependencyInjector.doAutowiring` leaves the
  field null without an error (2026-12-03). Such a part is neither an action nor a column nor the id of an
  element inside the grid, such as an item of its context menu or a component of its empty-state component,
  which `DataGrid.getSubPart` finds too. When the grid's `columns` have `includeAll`, Jmix adds a column for
  each property of the container's fetch plan for a JPA entity (`_local` without one), else of the entity's
  meta class, that `exclude` doesn't name, by the property's name; of the declared columns it keeps those with
  a `property` (`AbstractGridLoader.loadColumnsByInclude`). A part is then missing if it is no property of the
  grid's entity, or one that `exclude` names, or a declared column without a `property`; the fetch plan isn't
  read, so a property it doesn't load is taken as a column (decided 2026-12-04: Studio's model of the built-in
  fetch plans differs from Jmix's, its `_local` leaves out the id). The entity is the class of the grid's data
  container, the entity a nested container's property refers to, or the one `metaClass` names; when it isn't
  known, as for key-value items, no part of such a grid is missing (`ViewControllers.isMissingGridPart`).
  Before 2026-12-04 no part of such a grid was. Another part, such as a tab or a component of a layout
  (`vbox.button`, which Jmix finds among the layout's components), and a path of more parts aren't looked up:
  the component is the target and isn't checked further (2026-12-03). Studio looks the whole id up among those
  it injects, so it reports a missing component for a part of another component that it doesn't inject, such
  as `formLayout.missing`, which jmix-lint doesn't check. Its releases report one for a part Jmix finds though
  Studio doesn't inject it by the path too: a column of `includeAll`, or an element with the id inside the
  component; its `feature/jmix-lint` branch doesn't, in the three inspections
  (`FlowViewDescriptorService.isUnresolvedComponentPart`, 2026-12-03), and checks a part of a grid with
  `includeAll` as jmix-lint does: against the entity's properties, and a declared column without a `property`
  as missing (`CommonUiDescriptorService.isSkippedElement`, 2026-12-04). A delegate of such a column has no
  installation point either, in both tools: Jmix doesn't create the column, as for one the grid doesn't declare
  (`InvalidInstalledDelegateInspection`, 2026-12-21; before, Studio found it on the column's class, and only
  its tests, which lacked Vaadin's `Grid`, didn't). Studio's tests of the three inspections have Vaadin's
  `Grid` on the classpath since 2026-12-21 (`vaadin { grid() }`), as the IDE does: the kit's `columns` group
  targets that class, so without it the component library has no columns, and a path to a declared column
  wasn't found. Their `testColumns` cover such paths: fields, handlers and delegates of a column by its
  property or its key and of an `editorActionsColumn`.
- The installation point and the parameter types of `JmixInvalidInstalledDelegate` follow Studio's
  `FlowHandlerUtils.findInstalledMethodInstallationPoint`, `FlowInstallPointDescriptionScanner`,
  `findExpectedInstallParameterTypeFqn` and the inspection's `isInvalidInstallationPoint`. The class is the
  one a `fragment` or a generic `component` names, as Jmix installs to the instance
  (`AbstractInstallDependencyInjector`), else that of the target's element in the UI kits, a column's
  included; `DataContext` for the data context, or the controller for a blank `to`. The installation point
  is `add<Subject>`, or without one `set<Subject>`, taking one functional interface, with the subject the
  class declares with `@InstallSubject` if the delegate gives none; for a path such as `dataGrid.@editor`,
  `get<Name>` or `add<Name>`. It must return nothing or a `Registration` (or be a generator of a grid
  column). The delegates the parameters are compared with are the public `set*` and `add*` methods (not
  `*Listener`) that take one functional interface; with a subject only that one's. Studio makes a raw type
  of a generic class, so a delegate that has the class's type variable in a type argument is raw: the
  `tooltipGenerator` of a `DataGrid` takes an `Object` ("Install handler must accept parameters:
  (java.lang.Object)"), the `validator` of a text field (`Validator<? super V>`) an `Object` too, the
  `loadDelegate` of a loader a `LoadContext`. A type variable that is still one, as the `T` of Vaadin's
  `Grid.Column<T>` whose `tooltipGenerator` a declared column has, is named by its erasure, `java.lang.Object`;
  Studio's `feature/jmix-lint` branch named it `T` until 2026-12-21 (`FlowComponentLibrary.rawCanonicalText`).
  A wildcard type argument of the delegate's functional
  interface is its bound, as Java parameterizes the type of a lambda (JLS 9.9), and an unbounded one the
  erasure of the type variable: the `validator` of a password field (`Validator<? super String>`) takes a
  `String`. Studio's releases keep the wildcard, so that a delegate of any type fits and the message names
  the wildcard ("(? super java.lang.String)"); its `feature/jmix-lint` branch takes the bound
  (`FunctionalInterfaceParameterizationUtil.getNonWildcardParameterization`, 2026-12-03). A missing target
  has no installation point either, which both tools report besides the missing component, as Studio does.
  An element whose class isn't known (a class a fragment names that isn't on the classpath included), a
  target of the host controller, a part of a component other than an action or a column, and a data context
  without a subject or `@InstallSubject` aren't checked for the installation point; Studio reports an
  unknown one for an element its component library doesn't know. Studio's releases look the installation
  point of a fragment or a generic component up on the class the metadata describes (`Fragment`,
  `Component`); its `feature/jmix-lint` branch on the class the element names, and doesn't report it when
  that class isn't found (2026-12-03). For the data context with a subject it doesn't have, Studio's
  releases took the save delegate by the `SaveContext` parameter and reported "Installation point must be a
  method with void return type…"; its `feature/jmix-lint` branch reports an unknown installation point, as
  jmix-lint does (2026-12-02).
- `JmixAttributeNotExistsInFetchPlan` follows Studio: an element with `dataContainer` names a container
  of the `data` element of the merged descriptor (nested ones included) that has a `class` and a fetch
  plan, inline or by its `fetchPlan` attribute; other containers aren't checked. With `columns`, the
  `property` and `id` attributes of everything in them are checked, else the `property` attributes of the
  element and of everything inside it. An element inside that names a data container of its own is
  left out, with everything inside it: it is checked against its own container. A path is checked if each
  property is an attribute of the entity, or of the entity the property before refers to; an attribute
  declared in an embeddable isn't reported. Flow UI has no `optionsContainer` and `captionProperty`, which
  Studio checks for Classic UI.
- A property that isn't persistent, such as a getter annotated `@JmixProperty`, ends the path that is
  checked: for a property of a fetch plan Jmix adds a field, and goes into its nested properties, only for
  a JPA property (`FetchGroupManager.processFetchPlan`), so what the getter reads under it can't be told
  from the fetch plan. The path, up to that property, is reported if the fetch plan doesn't load it
  (`includesPath`, as for nested containers) and its last attribute is persistent, or isn't and loads none
  of the paths its `@DependsOnProperties` names, which start at the entity that declares the attribute (Jmix
  adds them to the fetch plan when it has the property). Studio's releases check the whole path by the fetch
  plan written on such a property, leave in a field with a container of its own, and read the paths of
  `@DependsOnProperties` from the container's entity; its `feature/jmix-lint` branch checks as jmix-lint
  does (2026-12-01).
- The fetch plan that a fetch plan extends, or that a reference is loaded with, is looked up in the fetch plan
  configuration files of the module and of the Jmix modules on the compile classpath (add-ons such as
  `jmix-reports`, and the modules of the build it depends on), which their `module.properties` name in
  `jmix.core.fetch-plans-config`; theirs come first, as `FetchPlanRepositoryImpl` deploys them
  (`ModuleConfigs`, which also reads the menus of `JmixDesignTimeRoleScreenPolicy`). An entity name there, such
  as `report_Report`, is looked up among the entities of the compile classpath too. Nothing in their files is
  reported. A path through a fetch plan that still isn't found counts as loaded, and a container whose
  `fetchPlan` attribute names one isn't checked, as a descriptor whose parent isn't found isn't. For a fetch
  plan of an add-on or of another module the hint, as for a built-in one, is an inline fetch plan that extends
  it (2026-12-09). Studio finds the fetch plans of the project's modules only
  (`FetchPlanSearchImpl.isExistingConfigFile` needs the file's module), so it reports what an add-on's fetch
  plan loads; its levels aren't build failures.
- What Jmix loads whatever the fetch plan counts as loaded, as the id does: of a JPA entity, the `@Version`
  attribute, which EclipseLink's minimal fetch group has with the primary key; the soft-delete attributes
  (`@DeletedDate`, `@DeletedBy`) of an entity that has `@DeletedDate` (`MetadataTools.isSoftDeletable`), and
  the `@JmixGeneratedValue` UUID of an entity whose id isn't a UUID, which `FetchGroupManager.processFetchPlan`
  adds to every fetch group. Under a reference they count only if the reference is loaded. Studio's releases
  report them; its `feature/jmix-lint` branch doesn't (2026-12-09).
- `JmixPropertyFilterOperation` resolves the property through the `class` of the data container whose
  loader the filter, or the `genericFilter` around it, names, and offers the operations of Jmix's
  `PropertyFilterSupport.getAvailableOperations`: a primitive counts as its wrapper; date types add
  `IN_INTERVAL` and `DATE_EQUALS`, time types `IN_INTERVAL`; a to-many reference has only the collection
  operations; types Jmix has no list for get `EQUAL`, `NOT_EQUAL` and `IS_SET`. The operations depend on
  the Jmix version (sources of 2.2.0 to 3.1.1): `IN_LIST`, `NOT_IN_LIST` and `IN_INTERVAL` are constants
  of `PropertyFilter.Operation` since 2.3.0 (commented out in 2.2), `DATE_EQUALS` since 2.7.0, and since
  2.7.5 a `FileRef` property has `IS_SET` only, before that the default three. The rule offers only the
  constants of the project's `PropertyFilter.Operation` and tells the `FileRef` case by whether
  `PropertyFilterSupport` refers to `FileRef` (`ClassInfo.referencedClassNames`); without `jmix-flowui` it
  assumes the latest version (2026-12-17; before, `DATE_EQUALS` alone was told, and a Jmix 2.2 project was
  offered the 2.3 operations). Since Jmix 2.5 is the minimum (2026-12-21) only `DATE_EQUALS` and the `FileRef`
  case differ between the versions it supports; the code reads the constants as before. Element collections aren't checked. Studio's releases treat a primitive as
  an unknown type, lack `DATE_EQUALS`, the time types' `IN_INTERVAL` and the `FileRef` case, and allow the
  value operations on a to-many reference; its check for Flow UI matches since its `feature/jmix-lint`
  branch (2026-11-27 and 2026-11-30), where it tells the versions from the Jmix version of the descriptor's
  module (2026-12-04; before, of the attribute's module, which an entity of a jar doesn't have, so that the
  latest version was assumed). It still offers the 2.3 operations on Jmix 2.2, in the inspection and in the
  filter wizard: left as is (2026-12-17).
- `JmixProvidedAttributeForFragmentInspection` reports `provided="true"` only: Jmix reads the value with
  `Boolean.parseBoolean` and fails with "Host data holder is null" for `true` outside a fragment, on a
  loader as on a container. Studio's releases report the attribute whatever its value, on containers only,
  in any XML file with such elements; its `feature/jmix-lint` branch checks the value `true`, loaders and
  UI descriptors only. Before Jmix 2.3, which has no fragments, nothing reads the attribute; the rule reported
  an `INFO` then until Jmix 2.5 became the minimum (2026-12-21).

Resources:

| Rule | Checks |
|---|---|
| `JmixLintMalformedXml` | Menu or fetch plan configuration file that isn't well-formed XML (no Studio counterpart) |
| `JmixDuplicatedMenuItem` | Menu items with the same id, view or bean method in one menu file |
| `JmixMenuItemIcon` | `<icon>` without exactly one child, or a child with an empty `icon` attribute |
| `JmixFetchPlanClassAttribute` | `<fetchPlan>` without `class` and `entity` |
| `JmixFetchPlanNameAttribute` | `<fetchPlan>`, or an element inside it, without `name` |
| `JmixDuplicateFetchPlanProperty` | Same property name twice in a fetch plan or nested property |
| `JmixDuplicateFetchPlanName` | Same fetch plan name for the same entity (by class or entity name) in one file |
| `DuplicateMessageKeyInspection` | Same key in two message bundles of the module, same locale |
| `MissingMessagePropertyFileInspection` | `@MessageSourceBasenames` pack without a file for a locale the other bundles have |

Resources and classes:

| Rule | Checks |
|---|---|
| `JmixFetchPlanEntityReference` | Property with a `fetchPlan` attribute or nested properties whose attribute isn't a reference to an entity, in fetch plan configuration files and Flow UI view and fragment descriptors |
| `JmixUnnecessaryFetchPlanProperty` | Property that the extended fetch plan already includes, in fetch plan configuration files and Flow UI view and fragment descriptors |
| `JmixAttributeNotExistsInFetchPlan` | `property` of a component bound to a data container (`dataContainer`), or `property` and `id` of the columns of one, that the container's fetch plan doesn't load |
| `JmixDataModelLocalizedMessageMissing` | Entity or enum class, entity attribute or enum constant without a localized message in the module's message bundles |

- The entity of a fetch plan is its `class`, else its `entity` name among the module's entities; an
  inline fetch plan of a view, fragment or main view descriptor takes the `class` of its data container.
  Descriptors are recognized by the namespace of their root element, as Studio's
  `FlowUtils.isViewOrFragmentDescriptor` does. A property refers to
  an entity if the field with its name, in the class or its superclasses, or else the public getter
  annotated `@JmixProperty`, has a Jmix entity as its type or as its only type argument, a wildcard
  by its upper bound as Jmix's `MetaModelLoader` takes it (Studio's `EntitySearch.getPropertyReferenceClass`,
  which takes the bound since its `feature/jmix-lint` branch, 2026-11-27).
- `JmixUnnecessaryFetchPlanProperty` replicates Studio's model of the built-in fetch plans
  (`FetchPlanController`), not Jmix's: `_local` holds the attributes, inherited ones included, of a known
  datatype or enum that are persistent (any attribute of a DTO entity), but not the id; `_instance_name`
  the instance name attributes; `_base` both and the embedded attributes. A fetch plan of a configuration
  file includes its own properties and those of the fetch plan it extends, followed by name through the
  entity and its parent entities. Only fetch plans with a `class` are checked (in a configuration file),
  only the entity's own attributes, and not trait attributes (a `@JmixGeneratedValue` UUID, an `Integer`
  `@Version`, the tenant id, and the audit and soft delete attributes when the entity has both of a pair),
  as in Studio. Nested properties with a `fetchPlan` attribute are checked against that fetch plan of the
  referenced entity.
- A property that widens what the extended fetch plan loads isn't unnecessary, because Jmix merges it
  into the property that fetch plan already has (`FetchPlanBuilder.add`): one with nested properties, or
  a reference or embedded attribute with a `fetchPlan` other than the one the extended fetch plan gives
  it. The built-in fetch plans give what Jmix's `FetchPlanRepositoryImpl` builds, not Studio's model:
  `_base` gives `_base` (Studio's `FetchPlanController` gives the references of the instance name
  `_instance_name` there) and `_instance_name` gives `_instance_name`; a fetch plan of a configuration
  file gives the one its property names, and nothing comparable if the property has nested properties.
  A property without a `fetchPlan` and nested properties is still reported, and so is a `fetchPlan` on
  an attribute that isn't a reference. Studio does the same since its `feature/jmix-lint` branch
  (2026-11-27); its releases report every property the extended fetch plan has.
- `JmixDataModelLocalizedMessageMissing` checks top-level `@JmixEntity` classes and enums that implement
  `EnumClass`, as Studio does with the classes of each file. The keys are `<package>/<Class>` (not for a
  mapped superclass), `<package>/<Class>.<attribute>` and `<package>/<Enum>.<CONSTANT>`; a key counts if
  a file of any locale has it. Attributes are the fields written in the source that are neither static nor
  final (a Kotlin `val` isn't checked, as in Studio) and are persistent, a DTO attribute or annotated
  `@JmixProperty`, then the public getters annotated `@JmixProperty`. Studio's class-level
  `JmixDataModelAttributesLocalizationMissing` reports the same messages again for its quick fix and isn't
  ported.

Known differences from Studio:

- Field names containing `$` (compiler-generated, such as Kotlin's `name$delegate`) are ignored by
  `JmixEntityFieldWithoutAnnotation`.
- `JmixUnusedSaveResult` also reports a dropped result in a lambda whose interface returns nothing, such
  as `forEach(e -> dataManager.save(e))` or Kotlin's `forEach { dataManager.save(it) }`. Studio treats
  the last expression of a lambda as used, but the reload is wasted just the same.
- `JmixFlowViewController` ignores `@Route` without a value. It compares the content type of a fragment
  controller that extends `Fragment` itself, as Studio does; a subclass of another fragment controller isn't
  checked.
- A view's id is the one Jmix infers (`@ViewController` `value`, else `id`, else the class name). Studio's
  `FlowViewControllerService.getId` has no class name fallback, so for a view without an explicit id
  Studio's `JmixDesignTimeRoleAbsentScreenInspection` reports a role that names it.
- The classpath rules check every class of the module; Studio's entity name check looks at the top-level
  classes of a file.
- `JmixDuplicatedMenuItem` checks each menu file on its own. Studio merges the files listed in
  `jmix.ui.menu-config`. Items without an id, view or bean (for example `class` items) aren't
  compared; Studio groups them all under an empty identifier.
- The fetch plan rules check every `<fetchPlans>` file in the resources. Studio only checks the files
  listed in `jmix.core.fetch-plans-config`. `JmixDuplicateFetchPlanName` also compares fetch plans
  whose entity isn't a class of the module, by entity name.
- `DuplicateMessageKeyInspection` compares the default-locale files (`messages.properties`) too. Studio
  derives their locale from the file name in a way that never matches, so it skips them.
- `MissingMessagePropertyFileInspection` reports at the `@MessageSourceBasenames` line of the class.
  It also reads `@JmixModule` classes, not only the application class.
- The name length rules take their limit from `jmixLint { dbNameLengths }`, not from Studio's data
  store settings, and don't check that the data store named in `@Store` exists. Studio skips entities
  whose data store it can't find.
- `JmixToManyCollectionInitialization` doesn't check Kotlin primary-constructor properties with a default
  value: the value reaches the field through a constructor parameter, not as an initializer.
- `JmixEntityUniqueColumnIndex` reports the index at its `columnList` value; Studio highlights the
  `@Index` annotation.
- `JmixInternalElementUsage` and `JmixExperimentalElementUsage` don't check the parameters of lambdas
  compiled to methods of their own (Java lambdas, Kotlin lambdas that aren't inlined): in bytecode they
  can't be told from the variables the lambda captures. Studio checks them.
- The fetch plan rules look for the fetch plans that others extend in the module's configuration files.
  Studio finds those of all modules and add-ons on the classpath, and knows the datatypes add-ons define
  with `@DatatypeDef`; jmix-lint knows Studio's basic datatypes, enums, `FileRef` and the module's own
  `@DatatypeDef` classes. An attribute of another type isn't in `_local`.
- A fetch plan that names its entity by `entity` is resolved among the module's entities. Studio's
  `EntitySearch.findByName` also searches the libraries, so the fetch plans of a configuration file for
  an add-on's entity, named that way, are checked by Studio only.
- `JmixFetchPlanEntityReference` checks Flow UI descriptors as Studio does since its `feature/jmix-lint`
  branch (2026-11-27). Studio releases before that check fetch plan configuration files and Classic UI
  screen descriptors (out of scope here), not Flow UI ones.
- `JmixDataModelLocalizedMessageMissing` looks for messages in the module's bundles: the main bundle of
  its application or Jmix module class and the packs of their `@MessageSourceBasenames`. Studio also
  looks in the bundles of the Jmix modules the module depends on. A module without such a class isn't
  checked.
- `JmixDesignTimeReports` reads band and template annotations written inside an explicit
  `@RepeatableBandDef(...)` or `@RepeatableTemplateDef(...)` container; Studio doesn't, and its findings
  for them would point at the class.
- `JmixDesignTimeRoleScreenPolicy`: when the role grants no view itself, the finding points at its
  `@MenuPolicy`; Studio points at the first view policy, which can be in the role it extends.
- `JmixFlowViewDescriptor` counts duplicate ids in the scopes Studio does (a layout, the data components,
  the facets, one `actions` element, the tabs of one tab sheet), but leaves out the elements whose ids
  Studio composes with their owner's from its component library by name: component actions, grid columns,
  tabs, the items of menus and drop-down buttons, generic filters and map layers. Except for tabs, it leaves
  out everything below them too; Studio still visits the components nested in them, such as a button in a
  column's renderer, so jmix-lint can report fewer duplicates there, never more. It skips a nested data
  container that names its own fetch plan, and one whose root container's entity or own entity is a DTO
  entity, before reporting a missing fetch plan (Studio checks those of a REST data store).
  The checks that need the descriptor's controller, the load delegate of an empty loader and the detail
  view of a detail action, skip a descriptor whose controller isn't found in the module; Studio reports
  there.
- `JmixFlowViewDescriptor` checks the elements of the namespaces Studio does
  (`FlowNameSpaces.descriptorNamespaces`: the view, fragment and main view namespaces and those of the
  add-ons, such as maps and Vaadin board). Inside a drop-down button, user menu, map or generic filter, Studio
  composes ids with those of their owners from its component library and compares the whole subtree; jmix-lint
  compares siblings only, which have the same owner, so it can report fewer duplicates there, never more.
  Studio checks form layouts only in Jmix 2.1 and later; jmix-lint doesn't tell the versions apart there, and
  the attributes it checks (`labelsPosition`, `autoResponsive` and those that depend on it) don't exist
  before.
- `JmixTooManyComponentRenderersInGrid` tells local variables apart by method and name, not by the variable:
  in Kotlin, the implicit `it` of two inline lambdas in one function (`grid1.also { it... }`,
  `grid2.also { it... }`) is one grid to it. Studio resolves each `it` to its own lambda's parameter. Which
  name Studio gives a Kotlin property wasn't checked: its Kotlin tests of this inspection are switched off.
- `JmixDataLoadInRowLevelPredicate` checks row-level roles nested in another class too; Studio looks at the
  top-level classes of a file only.
- `JmixInvalidEventHandler` skips a parameter type whose class hierarchy isn't on the classpath; Studio
  reports an unresolved type.
- `JmixScreenControllerInjects` and `JmixInvalidInstalledDelegate` look a target up as
  `JmixInvalidEventHandler` does: any element of the descriptor with the id, and for an id such as
  `dataGrid.create` the component only, or none for a part a grid doesn't have (see "Rules"). Studio looks
  the whole id up among the elements its component library says can be injected, of the kind the field's
  class names, so jmix-lint can report fewer missing targets, never more. An action of a list type such as
  `list_create` in the view's own `actions`, which Jmix creates but its component library doesn't offer
  there, is a missing component in Studio and an injected type in jmix-lint. A tab of a tab sheet or of
  `tabs` is found by its own id, as Jmix finds it (`UiComponentUtils.findComponent`: `JmixTabSheet` gives
  its tabs as sub-parts, `JmixTabs` is a component container); Studio's releases know it only by
  `tabSheet.tab`, so `@ViewComponent private Tab mainTab` is a missing component there, as is a tab of a
  tab sheet without an id by any id. Its `feature/jmix-lint` branch finds it by either id, in a tab sheet
  without an id too (2026-12-02). Both report the injected type first and the lazy tab when the type fits
  or isn't known; Studio's releases don't report the lazy tab of an element whose class their component
  library doesn't know, its `feature/jmix-lint` branch does (2026-12-02).

All Studio inspections that are candidates, with effort and migration notes, are listed in
[INSPECTIONS.md](INSPECTIONS.md).

## Severity

Decided (2026-12-09): **a finding's severity says what it does at runtime**, so that `failOnSeverity = ERROR`,
the default, fails the build on what is broken, and an agent's `WARNING` on what is wrong.

- **`ERROR`**: Jmix or the database throws: when the application starts, when a view or the menu opens, or
  every time the code runs (a field that Jmix leaves null and the view uses, a delete that violates NOT NULL).
- **`WARNING`**: the application works, but wrongly: a handler or annotation that Jmix ignores, data or texts
  shown wrong, a query for each row, a failure on some databases only, or a check that can't be sure.
- **`INFO`**: nothing changes at runtime: redundant code, Studio's tooling, a risk on upgrades.
- **Only what Jmix's source shows is an `ERROR`**, each with a fixture. What wasn't confirmed is a `WARNING`:
  two `@Version` attributes (EclipseLink has no message for it), an attribute that clashes with a parent's,
  a repository's ID type, a JPQL keyword as an entity name, a board row of more than four, the children the
  UI kits allow.
- **Per check.** A rule that reports several things gives each its own severity (`Rule.finding(severity)`,
  `Problem.severity`); `RuleInfo.defaultSeverity` is the worst of them, SARIF's level of the rule:
  - `JmixInvalidEventHandler`: `ERROR` for a target that isn't found, is in a lazy tab or doesn't publish the
    event type (`DevelopmentException` when the view opens); `WARNING` outside a view or fragment and without
    one `EventObject` parameter, which Jmix never calls; `INFO` for a returned value, which it ignores.
  - `JmixInvalidInstalledDelegate`, `JmixUiControllerClassAnnotations`: `ERROR`, but `WARNING` outside a view
    or fragment. A `@LookupComponent` whose component isn't found fails only in a view opened for selection
    (a lookup dialog, the lookup action of an entity picker): `StandardListView.getLookupComponent` throws
    "does not declare @LookupComponent" from `setSelectionHandler`, `setupLookupComponent`,
    `setLookupComponentMultiSelect` (`LookupWindowBuilderProcessor`) and `handleSelection`, and from the view's
    own calls; navigated to as a list, the view works. Being opened for selection is what the annotation is
    for, so it stays an `ERROR`.
  - `JmixUniqueEntityName`: `ERROR` where the application fails to start: two JPA entities of one data store
    with one `@Entity` name (EclipseLink: "Entity name must be unique in a persistence unit"), and since Jmix
    3.1 any two entities with one name (`MetaModelLoader.createClass`: "Duplicate entity name"). Before 3.1
    Jmix registers the second class under the name in place of the first (`SessionImpl.registerClass`), a
    `WARNING`. The rule tells the versions by that message in the project's `MetaModelLoader`
    (`ClassInfo.stringConstants`); without `jmix-core` on the classpath it can't be sure, a `WARNING`.
  - `JmixScreenControllerInjects`: `ERROR` for a component that isn't found or is in a lazy tab (Jmix leaves
    the field null, `AbstractElementsDependencyInjector`) and a type that can't hold it. A `MessageBundle`
    injected with `@Autowired` is an `ERROR` since Jmix 3.0, whose `getMessage` throws "messageGroup is not
    set" for it, and an `INFO` in Jmix 2.x, which still injects it, deprecated (2026-12-11; a `WARNING` before).
  - `JmixAttributeNotExistsInFetchPlan`: `ERROR` when the first attribute of the path that the fetch plan
    doesn't load is a local one ("Cannot get unfetched attribute", `JmixEntityFetchGroup`); `WARNING` for a
    reference, which Jmix loads lazily (`JpaLazyLoadingListener`), a query for each instance. An attribute
    that isn't persistent is as severe as the worst of its `@DependsOnProperties`.
  - `JmixEntityColumnName`: `ERROR` for two writable fields with one column (EclipseLink: "Multiple writable
    mappings exist for the field"); `WARNING` for the discriminator's column and the length.
  - `JmixEntityIdMissing`: `ERROR` for a JPA entity (EclipseLink: "Entity class has no primary key
    specified"), `WARNING` for a DTO entity.
  - `JmixMandatoryAttributeUnlinkPolicy`: `ERROR` with `nullable = false` or `optional = false`, `WARNING`
    with `@NotNull` alone, whose column may allow null.
  - `JmixDuplicatedMenuItem`: `ERROR` for items with one id (`ListMenu`, `HorizontalMenu`: "Menu item with id
    ... already exists"), `WARNING` for menus with one path of ids, which `MenuConfig` merges.
  - `JmixMenuItemIcon`: `ERROR` for an `<icon>` without one child (`IconLoaderSupport`), `WARNING` for an
    empty `icon`. Both are an `INFO` before Jmix 2.8 (below).
  - `JmixProvidedAttributeForFragmentInspection`: `ERROR` ("Host data holder is null"), an `INFO` before Jmix
    2.3 (below).
  - `JmixFlowViewController`: `ERROR` for a fragment's content type (`FragmentLoader`) and a route that
    another view has: `ViewRegistry` registers one of them, the other can't be navigated to. `WARNING` when
    the view has the other's id, as an application replaces a view of an add-on.
  - `JmixFlowViewDescriptor`: `ERROR` for `itemsQuery` without `:searchString` ("Parameter 'searchString' is
    not used in the query"), a fetch plan property declared twice (`FetchPlanLoader`), fragment content of
    more than one element, a URL query parameter's component that isn't found or of another kind, a detail
    action outside a detail view, and grid columns with one key (Vaadin: "Duplicate key for columns");
    `INFO` for a card's heading level and ignored title, `labelsPosition`, auto-responsive attributes and ids
    that aren't Java identifiers; `WARNING` for the rest.
  - `JmixPropertyFilterOperation`: `ERROR` for an operation that isn't a constant of the project's
    `PropertyFilter.Operation` (`PropertyFilterLoader` reads it with `Enum.valueOf`, the view fails to open)
    and, since Jmix 3.0, for one the property doesn't have in a `genericFilter`: `PropertyFilter.setOperation`
    checks it ("Operation '%s' is not available for property '%s'") once the filter has its data loader and
    property, and `GenericFilterLoader` sets the loader before it loads the filter. A standalone filter gets
    its loader after its operation (`AbstractSingleFilterComponentLoader`), and Jmix 2.x doesn't check: the
    filter's query uses the operation, a `WARNING`. The rule tells 3.0 by that message in the project's
    `PropertyFilter` (`ClassInfo.stringConstants`); without `jmix-flowui` it assumes the latest version
    (2026-12-17; an `ERROR` for all before).
- **The other rules** have one severity. `ERROR`: `JmixUnknownPropertyDatatype`,
  `JmixDesignTimeRoleDuplicatedCode`, `JmixInstanceNameCyclicReferences`, the fetch plan configuration checks
  but duplicate names (a second plan with a name is ignored, a `WARNING`), `JmixDesignTimeReports`,
  `JmixRepositoryPageableParameterMissing` (Spring Data's "Paging query needs to have a Pageable parameter")
  and `JmixLintMalformedXml`. `INFO`: redundant declarations (`JmixRedundantAnnotation`,
  `JmixUnnecessaryFetchPlanProperty`, `JmixDesignTimeRoleEntityAttributePolicy`,
  `JmixDesignTimeRoleExcessPermission`), `@Internal` and `@Experimental` API, `JmixFlowThemeUtilityClasses`
  and `JmixTooManyComponentRenderersInGrid`. `WARNING`: the others. `SeveritiesTest` lists all of them.
- **Features older Jmix ignores** (2026-12-17, from the sources of 2.2.0 to 3.1.1): XML that uses a feature the
  project's Jmix doesn't have is ignored, so its checks are an `INFO`, with a hint that names the version, and
  keep Studio's message. `FlowUiFeature` tells the features by the bytecode of the project's `jmix-flowui`;
  without it the latest version is assumed:
  - `<icon>` elements in menus since 2.8 (`MenuConfig` uses `IconLoaderSupport`); before, `MenuConfig` reads
    only the `icon` attribute, and logs "Unknown tag" for an `<icon>` of a `<menu>`.

  Lazy tabs and `provided` data components, which Jmix 2.3 added, were features too until Jmix 2.5 became the
  minimum (2026-12-21). The other `ERROR`s hold in 2.2.0: the messages and the code behind them are the same, or the rule finds
  nothing there (fragments, `@ReportDef`). Duplicate role codes fail at startup in every version:
  `Collectors.toMap` in `AnnotatedResourceRoleProvider` before 3.0.3, `DuplicateRoleCodeException` since.
  Checked with planted problems: all three an `INFO` in petclinic at Jmix 2.2.3; at 2.4.4 the lazy tab and
  `provided` errors, the menu `<icon>` an `INFO`; in `jmix-crm` (3.0.3) errors, the same 192 findings.
- **Studio's levels stay** as they are: most of its inspections have the default, warning, and some register
  their problems as errors in code. jmix-lint differs there on purpose.
- Not chosen: every rule a `WARNING` (2026-11-10 to 2026-12-08), with which the default never failed a
  build and gave no signal.
- **Checked (2026-12-09)**: on the planted `jmix-crm` copy, the same 191 findings: 60 errors, 103 warnings and
  28 infos. Every error is a planted problem; the application's own code has none. Petclinic: 13 findings, 5
  of them errors, all planted but one warning: the caption of the enum `VisitTreatmentStatus` is under
  `io.jmix.petclinic.entity.visit.VisitTreatmentStatus`, not `.../visit/VisitTreatmentStatus` (found
  2026-12-11; petclinic at Jmix 2.4.4 has it too). After the fixes of the review that day (fetch plans of
  add-ons, attributes Jmix always loads, entity names by Jmix version) the same findings again. Jmix's
  `report-detail-view.xml` and `report-template-detail-view.xml`, copied into the `jmix-crm` copy for the run,
  have no finding (14 errors before), and a field planted in the first, `defaultTemplate.report.code`, is an
  error through `report.edit` and `template.edit` of the `jmix-reports` jar. Two DTO entities with one name are
  warnings in `jmix-crm` (Jmix 3.0.3) and errors in a Jmix 3.1.1 project. With the property filter
  severities (2026-12-17) the two standalone filters planted in `jmix-crm` are warnings, and one planted in a
  `genericFilter` an error: 192 findings, 60 errors, 104 warnings and 28 infos. In petclinic at Jmix 2.2.3 an
  `IN_LIST` filter is an error, at 2.4.4 it isn't reported; a `DATE_EQUALS` filter is an error before 2.7.

## Hints

Decided (2026-12-08): a finding may carry a `hint` (`Finding.hint`): what a fix needs that Studio's message
doesn't say. In the IDE, quick fixes, completion and navigation give that; an agent reading a report has only
the text, and a weaker model can't guess the valid subject of a delegate or the full name of a class.

- **The message stays Studio's**, so both tools say the same and baselines, which compare messages, don't
  change when a hint is added or improved. Hints are Jmix Lint only. Not chosen: longer messages in both
  tools (longer IDE tooltips for what quick fixes already do) or in Jmix Lint only (messages that differ from
  Studio's).
- **Where.** The console prints it on an indented `Hint:` line under the finding, the JSON report has
  `hint` next to `message`, SARIF has it in the result's `properties`. A baseline doesn't record it.
- **Valid values** (`Hints.alternatives`): up to 10 are listed in full, sorted; more are narrowed to the 3
  nearest and their number: first those that contain the value or that it contains (`LAT` and
  `DELIVERY_LAT`), then by edit distance with transpositions, letter case aside. "Did you mean" comes first
  when one is within one edit in three characters; that one also heads the list of the nearest, which otherwise
  could leave it out when three others overlap the value (2026-12-17). Class names are written as in source
  (`Outer.Inner`).
- **Which rules** (2026-12-08), all with data they already have:
  - `JmixInvalidInstalledDelegate`: the subjects of the target's class (a class without delegates: use
    `@Subscribe`), or for a missing target the ids below;
  - `JmixInvalidEventHandler`, `JmixScreenControllerInjects`, `JmixUiControllerClassAnnotations`: the ids of
    the merged descriptor of the kind the target or field needs (components, data containers, data loaders),
    or for a path such as `grid.part` the parts of the component (`TargetHints`), those that
    `isMissingGridPart` finds: with `includeAll`, the properties of the grid's entity that `exclude` doesn't
    name, and not a declared `column` without a `property`; for a wrong injected type, the full class Jmix
    creates;
  - `JmixDataModelLocalizedMessageMissing`: the key and the files of the main message bundle;
  - `JmixAttributeNotExistsInFetchPlan`: the path and the fetch plan to add it to (inline, or by name) of
    which data container; for a built-in fetch plan (`_base`, `_local`, `_instance_name`), which can't be
    changed, or one of an add-on or another module, an inline `fetchPlan` that extends it;
  - `JmixPropertyFilterOperation`: the operations of the property;
  - `JmixDesignTimeRoleAbsentScreenInspection`, `JmixUnknownPropertyDatatype`, `JmixIndexOfMissingColumn`: the
    existing menu items, view ids, datatype ids and columns;
  - `JmixIncorrectCreateEntity`, `JmixIncorrectCreateGuiComponent`: the bean to inject and the full class
    to create.
- **More rules** (2026-12-09):
  - the other element: `JmixDuplicatedVersionAnnotation` (the other `@Version`), `JmixEntityColumnName` (the
    fields with the column), `JmixUniqueEntityName` and `JmixUniqueTableName` (the other entity, and its
    module or jar), `JmixDuplicatedMenuItem` (the other items' lines, or that Jmix merges the menus),
    `JmixDuplicateFetchPlanName` (which plan Jmix uses), and duplicate ids of `JmixFlowViewDescriptor`;
  - the fix: `JmixDesignTimeRoleScreenPolicy` (the view id for `@ViewPolicy`),
    `JmixDesignTimeRoleEntityAttributePolicy`, `JmixMandatoryAttributeUnlinkPolicy`,
    `JmixReservedEntityAnnotationName` (the name with the prefix the module's names have),
    `JmixFetchEntityAttribute`, the Lombok rules, `JmixDeclaringEnumClass` (the field and accessors as
    Studio generates them), `JmixEntityFieldWithoutAnnotation` (the column as Studio names it),
    `JmixEntityIdMissing` (the id of the nearest entity of the same kind), and the fetch plan of a nested
    data container of `JmixFlowViewDescriptor`;
  - valid values: `JmixInstanceName` (the String attributes), `JmixInvalidEventHandler` (the events of the
    target), a URL query parameter's component of `JmixFlowViewDescriptor` (the component ids);
  - `JmixInternalElementUsage`, `JmixExperimentalElementUsage`: the class, or its package, that is marked.
- **Checked (2026-12-08)**: messages and findings of the planted `jmix-crm` copy unchanged (191), 63 of them
  with a hint; in `test-lint`, `@Install(subject = "validators")` gives "Did you mean `validator`?". With the
  rules of 2026-12-09, 102 of them have a hint.

## Source files

Bytecode has no positions for declarations and no comments, and source-retention annotations such as
`@SuppressWarnings` aren't in it at all. Source files are read with an own tokenizer and a declaration
outline (`io.jmix.lint.core.source`), for Java and Kotlin, with no parser library:

- `SourceLexer` splits a file into identifiers, literals, symbols and comments. It knows Java text
  blocks, Kotlin raw strings and string templates (nested ones too), nested Kotlin block comments and
  backtick names, so braces in strings and comments don't confuse what follows.
- `SourceOutline` lists the declarations: types (nested ones as children), functions, constructors,
  fields and properties (Kotlin primary-constructor properties, enum constants and record components
  included), each with the position of its name, its first and last line, annotations with their
  string arguments, and the Javadoc. Function bodies are skipped, so local declarations aren't listed.
  It also has the package, imports, Kotlin `@file:` annotations, and for Java the comment and
  annotations before the statement around a line.
- `SourceLocator` maps bytecode to the outline: a class by its binary name (`Outer$Inner`, `DefaultImpls`),
  overloads by the line of the method body, then by the number of parameters, Kotlin accessors and
  backing fields to the property, companion constants and `@JvmStatic` functions to the companion,
  top-level functions to the file facade (`FileKt` or `@file:JvmName`). `declares` still tells only
  functions written in the source, not accessors.

Checked on about 45,000 files (Jmix, Jmix Studio, parts of IntelliJ IDEA): no failures, about 4 s in
all. Every class and function header found by a line pattern was in the outline, except in anonymous
classes, initializer blocks and arguments of a superclass constructor, which the outline skips on
purpose.

Alternatives considered (2026-11-13):

- **JavaParser** reads Java only, adds about 1.5 MB to relocate, and lags behind new Java versions.
- **tree-sitter** (jtreesitter) needs JDK 23+ and native libraries for every platform; its Kotlin
  grammar failed 39 of its own 438 test cases.
- **Kotlin compiler PSI** is exact for Kotlin but adds tens of MB and would need the Worker API to
  isolate it from the Kotlin compiler of the user's build.

The tokenizer is about 250 lines and the outline about 1,000. If a case comes up that it gets wrong,
fix it there and add the case to `SourceOutlineTest`.

## Suppressions

A finding is suppressed with the markers IntelliJ IDEA uses, so a finding suppressed for a Studio
inspection in the IDE is suppressed for the rule with the same ID here. The rules follow IntelliJ
IDEA 2026.2 (`JavaSuppressionUtil`, `KotlinK2SuppressionChecker`, `DefaultXmlSuppressionProvider`,
`PropertiesInspectionSuppressor`); the KDoc of `InSourceSuppressions` lists them:

- **Java**: `//noinspection <ids>` right before the innermost statement (local variable declarations
  included); `@SuppressWarnings("<id>")` on a local variable or on any enclosing method, field or
  class; `@noinspection <ids>` in their Javadoc; `ALL` matches any rule. `@Generated`
  (`javax.annotation` or `javax.annotation.processing`) on an enclosing declaration suppresses all.
  A line comment before a declaration does nothing, as in IntelliJ.
- **Kotlin**: `@Suppress("<id>")` on any enclosing declaration, or `@file:Suppress`. The ID is compared
  ignoring case. There is no `ALL`, and `//noinspection` does nothing.
- **XML**: `<!--suppress <ids> -->` between the previous sibling element and the element of the
  finding (comments before an ancestor don't count), or before the root element for the whole file.
- **`.properties`**: a comment with `suppress` and `"<id>"` between the previous property and the
  property of the finding, or one that also contains `file` before the first property.

Decisions:

- Suppressed findings are never printed and never fail the build. `jmixLint` adds ", N suppressed" to
  its summary line. The JSON report lists them in `suppressed[]` with the marker
  (`suppression: {kind, marker}`) and counts them in `summary.suppressed`. SARIF lists them among the
  results with `suppressions: [{kind: "inSource", justification: <marker>}]`, so code-scanning tools
  show them as suppressed.
- Unknown IDs in markers are ignored: a marker can name IntelliJ inspections too. An unknown ID in
  `disabledRules` is most likely a typo, so it is a warning, not an error: `jmixLint` prints it on every
  run (JSON `warnings[]`, SARIF `toolConfigurationNotifications`).
- In-source markers came first. A baseline file for existing findings can come later, as SARIF
  suppressions of kind `external`.

Known differences from IntelliJ:

- Kotlin `@Suppress` on local declarations, statements and expressions isn't read: the outline skips
  function bodies. Neither are annotations on members of Java anonymous and local classes.
- `@SuppressWarnings` values must be string literals; constants aren't resolved.
- `@Generated` on a package (`package-info.java`) isn't read.
- `JmixLintMalformedXml` can't be suppressed: the file can't be parsed. It has no IDE counterpart either.
- A finding without a line (a class whose source file wasn't found) can only be suppressed for the
  whole file, in Kotlin, XML and `.properties` files.

## Output and agent usage

- Console: a summary line plus one line per finding (`file:line:column: SEVERITY [RuleId] message` after an
  empty line, then `    Hint: ...` if it has one, and an empty line after the last; see "Printed findings"),
  printed by `jmixLint` on every run, also when the analysis is up to date or comes from the build
  cache. Configuration warnings come first; the summary line ends with ", N suppressed" if any are.
- JSON: small, stable format for agents (`module`; `summary` with counts per severity and `suppressed`, and
  `baselined` and `fixed` with a baseline; `findings[]` with module, rule ID, severity, message, hint (if
  any), file, line, column, target; `suppressed[]`, the same plus `suppression`; `baselined[]` with a
  baseline; `ruleFailures[]`; `warnings[]`). With a baseline, `findings[]` and the counts per severity are the
  new findings only. Paths are relative to the root project; lines and columns start at 1.
- SARIF 2.1.0: for CI and code-scanning tools. Suppressed findings are results with `suppressions`; with a
  baseline, results have `baselineState` `new` or `unchanged`; a hint is in the result's `properties`.
- Agents run `./gradlew jmixLint` in a single-module project and `./gradlew jmixLintAll` at the root of a
  multi-module build or a composite, and read the JSON report. If compilation fails, they fix that first:
  bytecode rules need compiled classes. To see only the problems they add, they record a baseline of their own
  first (`jmixLintBaseline` or `jmixLintBaselineAll` with `--baseline=...` or `-PjmixLint.baseline=...`, see
  "Baseline"); `-PjmixLint.failOnSeverity=WARNING` or `--fail-on-severity=WARNING` makes the exit code tell
  whether new findings remain. Without the skills, the failure points to `jmixLintRules` and the options (see
  "Self-description").

## Printed findings

Decided (2026-12-08), from the open question of 2026-11 on a cap: `jmixLint` prints at most
`maxPrintedFindings` findings per module (default 50; 0 prints all; the Gradle property
`jmixLint.maxPrintedFindings` takes precedence, as for `failOnSeverity`). A project with hundreds of findings
otherwise floods the console, and an agent's context, on every run: the planted `jmix-crm` copy printed 191
findings and 63 hints, now 50 findings and a line for the rest (78 lines in all).

- **Order** (`ConsoleReporter`): errors first, then warnings and infos, each by file and line, so that a cap
  never hides an error behind warnings. A hint is printed under its finding and doesn't count.
- **The rest** is one line with how many more there are of each severity:
  `Jmix Lint: 200 more findings not printed (maxPrintedFindings = 50): 10 errors, 102 warnings, 88 infos.` The
  JSON report says which rules they are. Until 2026-12-18 the line named every rule with its count, about 1,500
  characters on the planted `jmix-crm`; a second line naming the three rules with the most was tried that day
  and dropped.
- **Not capped:** the summary line, the failure decision, the reports and the baseline. With a baseline,
  only new findings are printed, so the cap mostly matters on a first run.
- **Format:** one line per finding in the compiler's format, which IDE consoles link and CI problem matchers
  parse: `file:line:column: SEVERITY [RuleId] message`, with an empty line before each finding, so that a finding
  and its hint read as one block, and one after the last, before Jmix Lint's own lines. The hint follows on a
  `    Hint:` line, without the backticks that mark code (`ConsoleReporter.plain`): they help in the reports,
  rendered as Markdown, not in a terminal. The report's path is printed once, in the summary line; the remainder
  line and the failure no longer repeat it (2026-12-18; before, findings followed each other without a break,
  and the report's path was printed up to three times).
- **Links** (2026-12-18): the console prints a finding's file as an absolute path, and the report and a baseline as
  a `file://` URL (`JmixLintTask.link`), because those are the forms IntelliJ links. Checked in its Run window and
  terminal with a probe that printed one finding of the planted `jmix-crm` in several forms: a path relative to
  the project isn't a link, an absolute path is when a line number follows it, and `file://` and `file:/` URLs
  are, with a line number or without. Kotlin's `e: file:///path:line:column message` is a link too, and the Run
  window also lists it in its build tree, as a compiler error; not taken, as it is how IntelliJ reads Kotlin's
  output rather than a contract, and the line would lose the severity and the rule ID. The JSON and SARIF reports
  and the baseline keep paths relative to the root project, so that they don't depend on where the project is.
- **Quiet runs** (2026-12-18, from REVIEW.md item 49): when findings reach `failOnSeverity`, the summary line,
  which names the report, is printed at Gradle's quiet level, with `ignoreFailures` too, so that `-q`, which
  agents use to keep Gradle's output short, still says where the findings are; the failure doesn't name the
  report. Otherwise it is printed at the lifecycle level, and a quiet run that passes prints nothing. The
  findings stay at the lifecycle level: `-q` asks for less output, and the report has them. Not chosen: naming
  the report in the failure again, which repeats it on every failing run.
- Not chosen (2026-12-08 and 2026-12-18): grouping findings under their file's path, ESLint's "stylish", which
  repeats the path less but whose lines IDE consoles and problem matchers don't link; grouping by rule, where a
  line no longer says its severity and rule; javac's `file:line:column: error: message [RuleId]`, and findings
  indented under Jmix Lint's own lines, both tried and reverted on 2026-12-18; colours, which would reach agents
  and CI logs as escape codes.

## Self-description

Decided (2026-12-11): someone with only the build, such as an agent without the Jmix skills, learns about the
plugin from Gradle itself. The plugin's README and the skills aren't needed for that.

- **A failure says where to look.** The message of a failing `jmixLint` or `jmixLintAll`, and the warning
  with `ignoreFailures`, end with `About a rule: ./gradlew :jmixLintRules --rule <id>. Options of this task:
  ./gradlew help --task :jmixLint`, with the paths of that task's project (`JmixLintTask.moreAbout`). A run
  without failing findings doesn't print it.
- **Options.** `jmixLint` and `jmixLintAll` take `--fail-on-severity`, `--ignore-failures` (and Gradle's
  `--no-ignore-failures`), `--max-printed-findings` and `--baseline`; `jmixLintBaseline` and
  `jmixLintBaselineAll` take `--baseline`. `help --task` lists them, with the severities, and each says the
  Gradle property and the setting of `jmixLint { }` it overrides. Precedence: option, Gradle property,
  extension, default. `--baseline` of the `All` tasks names a file in every module, relative to it, as the
  property does (`treeRootDirectory` plus the module's directory). `--max-printed-findings` is a `String`
  option, parsed as the property is, so that an invalid value gets the same message.
- **`jmixLintRules`** (verification group, so `gradle tasks` lists it, in every project that applies the
  plugin) lists the rules by id with their `defaultSeverity` and name, marks those `disabledRules` turns off,
  and explains the severities in one line. `--rule <id>` prints the rule's name, description and severity; an
  unknown id fails with the nearest ids (`Hints.alternatives`). It prints at the quiet level, so `-q` keeps
  it. The description is `RuleInfo.description`; a longer explanation per rule (what it checks, why it
  matters at runtime, how to fix it) can be added to `RuleInfo` later and printed there.
- **Checked** on Gradle 9.8.2 (the functional tests) and 8.12.1 (petclinic, Jmix 2.5): `help --task
  jmixLint` lists the options with `--no-ignore-failures` and the severities, and a failing run ends with the
  line.
- Not chosen: Gradle's Problems API, still incubating and changing between the Gradle versions the plugin
  supports; describing workflows such as an agent's own baseline, which belong to the skills.

## Open questions

- **Versioning** against Jmix releases. Distribution is decided (see "Packaging").
