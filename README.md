# Jmix Lint

Checks Jmix projects for common mistakes from the command line, using a subset of the
Jmix Studio inspections. Built for AI agents and CI; the same rule IDs
as in Studio.

> Status: early development. 67 rules so far; see [docs/DESIGN.md](docs/DESIGN.md#rules) for the list.

## Usage

```groovy
plugins {
    id 'io.jmix' version '...'
    id 'io.jmix.lint' version '...'
}

jmixLint {
    failOnSeverity = io.jmix.lint.core.Severity.ERROR // default
    ignoreFailures = false                            // default; true only warns, never fails
    disabledRules = ['JmixEntityIdMissing']           // an unknown id is reported as a warning
    runOnCheck = false                                // default; true runs jmixLint with check/build
    maxPrintedFindings = 50                           // default; findings printed per module, 0 prints all
    dbNameLengths = [main: 63, legacy: 30]            // longest table, index and column names per data store
    baseline = file('jmix-lint-baseline.json')        // default, used if it exists; see "Baseline"
}
```

`dbNameLengths` takes the data store names of `@Store` (`main` without it). A data store that isn't
listed gets 63, Jmix Studio's default; 0 means no limit. Studio's modes are `POSTGRES` = 63, `ORACLE` = 30
and `UNLIMITED` = 0. Subprojects use the root project's value unless they set their own.

```bash
./gradlew jmixLint
```

In a multi-module build, add `--continue` so that every module is checked even if one fails, or run
`jmixLintAll` (below).

For one run, the options of `jmixLint` take precedence over the settings in `jmixLint { }`:
`--fail-on-severity` (`INFO`, `WARNING` or `ERROR`, in any case), `--ignore-failures` and
`--no-ignore-failures`, `--max-printed-findings` (a number, 0 for all) and `--baseline` (see "Baseline").
`./gradlew help --task jmixLint` lists them. This lets an agent fail on warnings without changing the build:

```bash
./gradlew jmixLint --fail-on-severity=WARNING
```

The Gradle properties `jmixLint.failOnSeverity`, `jmixLint.ignoreFailures` (`true` or `false`),
`jmixLint.maxPrintedFindings` and `jmixLint.baseline` do the same, also for `jmixLint` run by `check`; an
option takes precedence over them.

`./gradlew jmixLintRules` lists the rules with their severity, and `./gradlew jmixLintRules --rule <id>`
describes one. A failing run ends with both commands.

A finding's severity says what it does when the application runs:

- `ERROR`: Jmix or the database throws: the application doesn't start, a view or the menu doesn't open, or
  the code fails every time it runs (an injected component that isn't in the descriptor, an `itemsQuery`
  without `:searchString`, a field that the fetch plan doesn't load);
- `WARNING`: the application works, but wrongly: a handler that Jmix ignores, a menu item that a role
  hides, a query for each row of a grid, names that only some databases accept;
- `INFO`: nothing changes at runtime: redundant declarations, `@Internal` API.

So the default `failOnSeverity = ERROR` fails on what is broken. A rule that checks several things reports
each with its own severity; the design doc lists them ("Severity").

Each module writes its reports to `<module>/build/reports/jmix-lint/`, with file paths relative to the
root project:

- `jmix-lint.json` — simple format for agents and scripts
- `jmix-lint.sarif` — SARIF 2.1.0 for CI and code-scanning tools

`jmixLint` prints at most `maxPrintedFindings` findings per module, errors first, then a line with how many
more there are of each rule; the summary line, the failure and the reports count all of them.

Messages are the same as Studio's. Where a message doesn't say what a fix needs, the finding has a hint: the
valid values ("Did you mean `validator`?"), full class names, or the exact message key and files. The console
prints it under the finding, and the JSON report has it as `hint`:

```
src/main/java/com/company/view/UserDetailView.java:104:18: ERROR [JmixInvalidInstalledDelegate] Unable to find installation point for delegate
    Hint: Did you mean `validator`? Valid subjects of `io.jmix.flowui.component.textfield.JmixPasswordField`: `statusChangeHandler`, `validator`.
```

`jmixLint` reads the compiled classes **before** entity enhancement and never triggers it.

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
Gradle property `jmixLint.baseline`, a path relative to the module's directory. A file set any of these ways
must exist. This lets an agent record its own baseline when it starts a task, without touching the project's
one, and then see only the problems it adds:

```bash
./gradlew jmixLintBaseline -PjmixLint.baseline=build/agent-baseline.json
# ... changes ...
./gradlew jmixLint -PjmixLint.baseline=build/agent-baseline.json -PjmixLint.failOnSeverity=WARNING --continue
```

## Multi-module builds and composite projects

Applied to a root project with subprojects or included builds, the plugin adds `jmixLintAll`: it checks every
module that applies the plugin, those of included builds too, and writes one report,
`build/reports/jmix-lint-all/jmix-lint.json` (and `.sarif`), with each finding's module. It prints one list,
within one `maxPrintedFindings`, and fails once, by the root's settings. A module's findings don't keep it from
reporting the others, so `--continue` isn't needed. `jmixLintBaselineAll` records every module's baseline. Both
take the options of `jmixLint` and `jmixLintBaseline`; `--baseline` names a file in every module.

```bash
./gradlew jmixLintAll
```

In a composite project (Studio's composite projects join builds with `includeBuild`), declare the plugin in
every build: the root that includes the others, and each included build's root project. Paths in reports are
relative to the directory you run Gradle in, and modules are named by their path in the composite
(`:alpha:alpha`).

```groovy
// build.gradle of the composite's root
plugins {
    id 'io.jmix.lint' version '...'
}

ext.jmixCompositeProjectRoot = true

jmixLint {
    failOnSeverity = io.jmix.lint.core.Severity.WARNING  // for jmixLintAll run here
    includedBuilds = ['alpha', 'omega']                  // default: all
}
```

An included build without the plugin fails the run with "Task with name 'jmixLintAnalyzeAll' not found in
project ':<build>'": apply the plugin to its root project, or leave it out of `includedBuilds`. Use one plugin
version in all builds of a composite.

## Suppressing findings

Rule IDs are the Jmix Studio inspection names, and findings are suppressed the way IntelliJ IDEA
suppresses inspections, so one marker works in the IDE and here:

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
every form and the differences from the IDE.

See [docs/DESIGN.md](docs/DESIGN.md) for how it works and [AGENTS.md](AGENTS.md) for contributing.
