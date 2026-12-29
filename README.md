# Jmix Lint

Jmix Lint is a Gradle plugin that checks Jmix projects for Jmix-specific mistakes without an IDE: entities,
fetch plans, Flow UI views and fragments, menus, message bundles, security roles and reports. Its rules are ports
of Jmix Studio inspections, with the same IDs and messages, so a finding means the same in the IDE and on the
command line. It is built for AI coding agents and CI.

> Status: early development, version 0.2. 67 rules so far; `./gradlew jmixLintRules` lists them, and
> [docs/DESIGN.md](docs/DESIGN.md#implemented) describes each.

## Requirements

- **Jmix 2.5 or later**, Flow UI. Classic UI (Jmix 1.x) isn't supported.
- **Gradle 8.11 or later**, which Jmix 2.5 and later use. Checked with Gradle 8.12 (Jmix 2.5) to 9.8 (Jmix 3.1).
- **Java 17** or later, as Jmix 2 requires.
- Java and Kotlin code of the module's `main` source set. Tests aren't checked.

## Getting started

Add the plugin next to the `io.jmix` plugin, in every module to check:

```groovy
plugins {
    id 'io.jmix' version '...'
    id 'io.jmix.lint' version '...'
}
```

```kotlin
plugins {
    id("io.jmix") version "..."
    id("io.jmix.lint") version "..."
}
```

Use the latest release as the `io.jmix.lint` version, for example `id('io.jmix.lint') version '0.2.0'`.

In a build with several modules, apply it to the root project too, so that it has `jmixLintAll` (see "Multi-module
builds and composite projects"):

```groovy
// build.gradle of the root project
plugins {
    id 'io.jmix.lint' version '...'
}

subprojects {
    apply plugin: 'io.jmix.lint'
}
```

With `buildscript { }`, as in Studio's add-on projects, put `io.jmix.lint:jmix-lint-gradle-plugin` on its classpath
and apply the plugin the same way.

Releases go to the Gradle Plugin Portal, as those of the `io.jmix` plugin do.

Then run:

```bash
./gradlew jmixLint
```

`jmixLint` compiles the module, since most rules read its compiled classes, and prints one line per finding,
the most severe first, then a summary:

```

/home/dev/company/src/main/java/com/company/view/OrderListView.java:31:24: ERROR [JmixScreenControllerInjects] Component cannot be found in view descriptor
    Hint: Did you mean ordersDataGrid? Valid component ids: createBtn, editBtn, ordersDataGrid.

/home/dev/company/src/main/java/com/company/view/UserDetailView.java:104:18: ERROR [JmixInvalidInstalledDelegate] Unable to find installation point for delegate
    Hint: Did you mean validator? Valid subjects of io.jmix.flowui.component.textfield.JmixPasswordField: statusChangeHandler, validator.

/home/dev/company/src/main/java/com/company/entity/Customer.java:12:14: WARNING [JmixDataModelLocalizedMessageMissing] Localized message not found for entity class "Customer"
    Hint: Add the key com.company.entity/Customer to src/main/resources/com/company/messages_en.properties.

/home/dev/company/src/main/resources/com/company/view/order/order-list-view.xml:32:90: WARNING [JmixPropertyFilterOperation] Non-appropriate operation type "GREATER" for the property "number"
    Hint: Valid operations for number: CONTAINS, ENDS_WITH, EQUAL, IN_LIST, IS_SET, NOT_CONTAINS, NOT_EQUAL, NOT_IN_LIST, STARTS_WITH.

Jmix Lint: 67 rules, 2 errors, 2 warnings, 0 infos. Report: file:///home/dev/company/build/reports/jmix-lint/jmix-lint.json
```

The build fails if a finding is an error (see "Severity"). A failure ends with where to learn more:

```
About a rule: ./gradlew :jmixLintRules --rule <id>. Options of this task: ./gradlew help --task :jmixLint
```

To check an existing project with many findings and fail only on new ones, record a baseline first (see
"Baseline").

## Tasks

| Task | What it does |
|---|---|
| `jmixLint` | Checks the module: prints the findings, writes the reports and fails on errors |
| `jmixLintBaseline` | Records the module's current findings as its baseline |
| `jmixLintRules` | Lists the rules with their severity; `--rule <id>` describes one |
| `jmixLintAll` | Checks every module of the build and of the builds it includes, in one report (on a root project with subprojects or included builds) |
| `jmixLintBaselineAll` | Records the baseline of every module (where `jmixLintAll` is) |

`./gradlew help --task jmixLint` lists the options of a task.

## What it checks

The rule IDs are the Jmix Studio inspection names (`JmixEntityIdMissing`, `JmixDuplicatedMenuItem`, ...), and
the messages are Studio's. The rules cover:

- **Entities**: identifiers, instance names, fetch types, JPA mappings, column, table and index names and their
  length per database, entity names unique across the module, its dependencies and add-ons.
- **Application code**: `DataManager.save()` results that are dropped, entities and UI components created with
  `new`, repository signatures, `@Internal` and `@Experimental` API.
- **Design-time security roles**: duplicate codes and names, contradicting or excessive policies, menu items and
  views the policies name.
- **Flow UI view and fragment controllers**: `@Subscribe`, `@Install` and `@ViewComponent` targets missing from
  the descriptor or of the wrong type, routes, controller annotations, data loads in grid renderers.
- **Flow UI view and fragment descriptors**: duplicate ids, property filter operations, `itemsQuery`, URL query
  parameters, fetch plans of data containers, attributes that the fetch plan doesn't load.
- **Fetch plans, menus and message bundles**: duplicate properties, names and keys, references that aren't
  entities, menu icons, missing localized messages of entities and enums.
- **Reports**: design-time report definitions (`@ReportDef`).

Only Jmix-specific mistakes are checked. Generic Java style is left to general-purpose linters.

Rules read the project's Jmix version from the Jmix jars on its classpath, and follow what that version does.
For example, `DATE_EQUALS` is a property filter operation since Jmix 2.7, and a `MessageBundle` injected with
`@Autowired` has no messages since Jmix 3.0. Without Jmix on the classpath, most rules assume the latest
version.

## Severity

A finding's severity says what it does when the application runs:

- `ERROR`: Jmix or the database throws: the application doesn't start, a view or the menu doesn't open, or
  the code fails every time it runs (an injected component that isn't in the descriptor, an `itemsQuery`
  without `:searchString`, a field that the fetch plan doesn't load);
- `WARNING`: the application works, but wrongly, or it may fail where Jmix's source doesn't confirm that it
  does: a handler that Jmix ignores, a menu item that a role hides, a query for each row of a grid, names that
  only some databases accept, two `@Version` attributes;
- `INFO`: nothing changes at runtime: redundant declarations, `@Internal` API, XML that the project's Jmix
  version ignores.

So the default `failOnSeverity = ERROR` fails on what is broken. A rule that checks several things reports
each with its own severity, and some severities depend on the project's Jmix version: Jmix ignores `<icon>`
elements in the menu before 2.8, so an empty one is an `INFO` there and a `WARNING` since. `jmixLintRules`
shows the highest severity of each rule; the design doc lists every case
([Severity](docs/DESIGN.md#severity)). Severities are Jmix Lint's own: Studio shows most inspections as
warnings.

## Configuration

Every setting is optional:

```groovy
jmixLint {
    failOnSeverity = io.jmix.lint.core.Severity.ERROR // default; findings at or above it fail the build
    ignoreFailures = false                            // default; true only warns, never fails
    disabledRules = ['JmixEntityIdMissing']           // an unknown id is reported as a warning
    runOnCheck = false                                // default; true runs jmixLint with check and build
    maxPrintedFindings = 50                           // default; findings printed per module, 0 prints all
    dbNameLengths = [main: 63, legacy: 30]            // longest table, index and column names per data store
    baseline = file('lint/baseline.json')             // default: jmix-lint-baseline.json, used if it exists
    reportsDir = layout.buildDirectory.dir('reports/jmix-lint') // default
}
```

In a Kotlin build script:

```kotlin
import io.jmix.lint.core.Severity

jmixLint {
    failOnSeverity = Severity.WARNING
    disabledRules = setOf("JmixEntityIdMissing")
    dbNameLengths = mapOf("main" to 63, "legacy" to 30)
}
```

- `dbNameLengths` takes the data store names of `@Store` (`main` without it). A data store that isn't listed
  gets 63, Jmix Studio's default; 0 means no limit. Studio's modes are `POSTGRES` = 63, `ORACLE` = 30 and
  `UNLIMITED` = 0. Subprojects use the root project's value unless they set their own.
- `baseline`, when set, must name an existing file; the default file is used only if it exists.
- `includedBuilds` is a setting of composite projects (see "Multi-module builds and composite projects").

### Options and Gradle properties

For one run, an option of the task or a Gradle property overrides the setting, for example to make an agent's
run fail on warnings without changing the build:

```bash
./gradlew jmixLint --fail-on-severity=WARNING
./gradlew jmixLint -PjmixLint.failOnSeverity=WARNING
```

| Setting | Option | Gradle property |
|---|---|---|
| `failOnSeverity` | `--fail-on-severity` (`INFO`, `WARNING` or `ERROR`, in any case) | `jmixLint.failOnSeverity` |
| `ignoreFailures` | `--ignore-failures`, `--no-ignore-failures` | `jmixLint.ignoreFailures` (`true` or `false`) |
| `maxPrintedFindings` | `--max-printed-findings` (0 for all) | `jmixLint.maxPrintedFindings` |
| `baseline` | `--baseline` (also of `jmixLintBaseline`) | `jmixLint.baseline` |

An option takes precedence over a property, and a property over the setting. Options apply only to the tasks
named on the command line; properties apply also to `jmixLint` run by `check`. An invalid value fails the run
and names the valid ones.

## Output

Each finding is one line in the compiler's format, `file:line:column: SEVERITY [RuleId] message`, which IDE
consoles link and CI problem matchers parse, after an empty line; another empty line follows the last finding.
The console prints the file's absolute path and the report as a `file://` URL, the forms IntelliJ's Run window
and terminal turn into links; the reports name files relative to the root project.

Where a message doesn't say what a fix needs, the finding has a hint: the valid values ("Did you mean
`validator`?"), full class names, the exact message key and file, or the Jmix version a feature needs. The
console prints it on a `Hint:` line under the finding, without the backticks that mark code in the reports.

`jmixLint` prints at most `maxPrintedFindings` findings per module, errors first, then a line with how many more
there are of each severity. The summary line, the failure and the reports count all of them:

```
Jmix Lint: 200 more findings not printed (maxPrintedFindings = 50): 10 errors, 102 warnings, 88 infos.
Jmix Lint: 67 rules, 60 errors, 102 warnings, 88 infos, 6 suppressed. Report: file:///home/dev/company/build/reports/jmix-lint/jmix-lint.json
```

Each module writes its reports to `<module>/build/reports/jmix-lint/`:

- `jmix-lint.json`: a simple format for agents and scripts;
- `jmix-lint.sarif`: SARIF 2.1.0 for CI and code-scanning tools.

A finding in the JSON report:

```json
{
  "module": ":",
  "ruleId": "JmixDataModelLocalizedMessageMissing",
  "severity": "WARNING",
  "message": "Localized message not found for entity class \"Owner\"",
  "hint": "Add the key `com.company.entity/Owner` to `src/main/resources/com/company/messages_en.properties`.",
  "file": "src/main/java/com/company/entity/Owner.java",
  "line": 18,
  "column": 14,
  "target": "com.company.entity.Owner"
}
```

The report also has `summary` (errors, warnings, infos and suppressed findings), `rules` (the rules that ran),
`suppressed`, `baselined` with a baseline, `ruleFailures` and `warnings` (such as an unknown id in
`disabledRules`).

A rule that crashes doesn't fail the build: `jmixLint` prints `Jmix Lint rule <id> failed: ...` as a warning, the
other rules still run, and the report lists the rule under `ruleFailures`. Its checks didn't run, so a passing
build doesn't mean they passed. Please report such a failure.

## Baseline

To check a project that already has findings and fail only on new ones, record the current findings in a
baseline and commit it:

```bash
./gradlew jmixLintBaseline
```

It writes each module's findings, suppressed ones aside, to `jmix-lint-baseline.json` in the module's
directory. From then on, `jmixLint` prints and fails only on findings the baseline doesn't record, the new
ones. The JSON report lists them under `findings` and the others under `baselined`; the summary line says how
many are in the baseline. A finding stays matched when lines are added or removed above it; one whose message
changed, or of a field, method or file that was renamed, is new. Run `jmixLintBaseline` again to update the
file, and after upgrading Jmix Lint, whose messages may change; `jmixLint` says when findings of the baseline
are no longer found.

Another file can be set with `baseline` in `jmixLint { }`, or for one run with the option `--baseline` or the
Gradle property `jmixLint.baseline`, a path relative to the module's directory. This lets an agent record its
own baseline when it starts a task, without touching the project's one, and then see only the problems it
adds:

```bash
./gradlew jmixLintBaseline --baseline=build/agent-baseline.json
# ... changes ...
./gradlew jmixLint --baseline=build/agent-baseline.json --fail-on-severity=WARNING
```

In a multi-module build or a composite, run `jmixLintBaselineAll` and `jmixLintAll` the same way.

## Multi-module builds and composite projects

Each module that applies the plugin has its own `jmixLint` and its own reports. To check all modules at once, run
`jmixLintAll` at the root.

Applied to a root project with subprojects or included builds, the plugin adds `jmixLintAll`; a single-module
build has `jmixLint` only. The root must apply the plugin itself, not only declare it with `apply false`; it
doesn't need the Java plugin. `jmixLintAll` checks every module that applies the plugin, those of included
builds too, and writes one report,
`build/reports/jmix-lint-all/jmix-lint.json` (and `.sarif`), with each finding's module. It prints one list,
within one `maxPrintedFindings`, and fails once, by the root's settings. A module's findings don't keep it from
reporting the others. `jmixLintBaselineAll` records every module's baseline. Both
take the options of `jmixLint` and `jmixLintBaseline`; `--baseline` names a file in every module.

```bash
./gradlew jmixLintAll
```

Rules that compare a module with others, such as unique entity names, compare it with the modules it depends
on and the add-ons on its classpath, as Studio compares a file with its module's dependencies.

In a composite project (Studio's composite projects join builds with `includeBuild`), declare the plugin in
every build: the root that includes the others, and each included build's root project. Paths in reports are
relative to the root of the composite, and modules are named by their path in the composite (`:alpha:alpha`).

```groovy
// build.gradle of the composite's root
plugins {
    id 'io.jmix.lint' version '...'
}

jmixLint {
    failOnSeverity = io.jmix.lint.core.Severity.WARNING  // for jmixLintAll run here
    includedBuilds = ['alpha', 'omega']                  // default: all
}
```

An included build without the plugin fails the run with "Task with name 'jmixLintAnalyzeBuild' not found in
project ':<build>'": apply the plugin to its root project, or leave it out of `includedBuilds`. Use one plugin
version in all builds of a composite.

## Suppressing findings

Findings are suppressed the way IntelliJ IDEA suppresses inspections, so one marker works in the IDE and here:

```java
//noinspection JmixUnusedSaveResult
dataManager.save(order);

@SuppressWarnings("JmixEntityIdMissing")
@JmixEntity
public class Draft { ... }
```

```kotlin
@Suppress("JmixUnusedSaveResult")
fun store(order: Order) {
    dataManager.save(order)
}
```

```xml
<!--suppress JmixDuplicatedMenuItem -->
<item view="Order.list"/>
```

```properties
# suppress inspection "DuplicateMessageKeyInspection"
title=Orders
```

Suppressed findings don't fail the build. `jmixLint` counts them in its summary line, and the reports
list them with the marker that suppresses them. See [Suppressions](docs/DESIGN.md#suppressions) for
every form and the differences from the IDE. To turn a rule off for the whole module, use `disabledRules`.

## In the build and in CI

- `jmixLint` isn't part of `check` by default, so that a plugin upgrade with new rules can't break builds on
  code nobody touched. Set `runOnCheck = true` to run it with `check` and `build`, with a baseline in a project
  that has findings.
- The analysis is cacheable and works with the configuration cache: an unchanged module isn't analyzed again.
  `jmixLint` still prints the findings and fails on every run.
- `jmixLint` depends on the compile tasks only. With Jmix 3 it reads the classes before entity enhancement and
  never triggers it; Jmix 2 enhances the classes in place, and the rules ignore what enhancement adds.
- For code scanning, upload the SARIF reports; suppressed and baselined findings are marked in them.
- After upgrading Jmix Lint, check the project before you rely on the build: a new version can add rules, and a
  new check reports errors from its first release where Jmix's source shows that the application fails. Their
  findings are new even with a baseline, and messages that changed make findings of the baseline new too.
  Review them, then record the baseline again (`jmixLintBaseline`) if the project keeps them.

## AI agents

An agent that changes a Jmix project runs Jmix Lint when the change is complete, not after each edit: every run
compiles the project and analyzes all of it.

1. Before the first edit, record its own baseline:
   `./gradlew jmixLintBaseline --baseline=build/agent-baseline.json`.
2. Make the change.
3. Run `./gradlew jmixLint --baseline=build/agent-baseline.json --fail-on-severity=WARNING`. It compiles first,
   so compilation errors come first. The exit code says whether the change added problems; the console, or the
   JSON report, says which, with hints.
4. Fix them and run it again until it passes. A finding the agent considers wrong is reported to the user, not
   suppressed.

In a multi-module build or a composite, the agent runs `jmixLintBaselineAll` and `jmixLintAll` at the root
instead, and reads the one report, `build/reports/jmix-lint-all/jmix-lint.json`.

An agent without instructions about Jmix Lint learns about it from Gradle: a failure names `jmixLintRules` and
`help --task jmixLint`, which describe the rules and the options. The skills of the
[Jmix agent toolkit](https://github.com/jmix-framework/jmix-agent-toolkit) teach agents to run Jmix Lint.

## Limitations

- Only the `main` source set is checked: test code often creates entities or drops results on purpose.
- Rules need compiled classes; a module that doesn't compile can't be checked.
- Only the classes compiled into the Java classes directory (`build/classes/java/main`) are checked. The
  `io.jmix` plugin compiles Kotlin there, and since Jmix 3.0 Groovy too; so the Kotlin classes of a module
  without `io.jmix`, and the Groovy classes of a Jmix 2.x module, aren't checked.
- Classic UI, BPM and generic Java style aren't checked.
- A rule's severity can't be changed, and files or packages can't be excluded: turn a rule off with
  `disabledRules`, or suppress single findings.
- Some rules check less than their Studio inspection, or differently: see "Known differences from Studio" in
  [docs/DESIGN.md](docs/DESIGN.md#implemented).

See [docs/DESIGN.md](docs/DESIGN.md) for how it works and [AGENTS.md](AGENTS.md) for contributing.

## License

Jmix Lint is licensed under the [Apache License 2.0](LICENSE.txt), as the Jmix framework and its Gradle plugin
are.
