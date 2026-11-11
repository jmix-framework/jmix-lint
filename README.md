# Jmix Lint

Checks Jmix projects for common mistakes from the command line, using a subset of the
Jmix Studio inspections. Built for AI agents and CI; the same rule IDs
as in Studio.

> Status: early development. Nine entity rules so far, all reported as warnings; see
> [docs/DESIGN.md](docs/DESIGN.md#rules) for the list.

## Usage

```groovy
plugins {
    id 'io.jmix' version '...'
    id 'io.jmix.lint' version '...'
}

jmixLint {
    failOnSeverity = io.jmix.lint.core.Severity.ERROR // default
    ignoreFailures = false                            // default
    disabledRules = ['JmixEntityIdMissing']
    runOnCheck = false                                // default; true runs jmixLint with check/build
}
```

```bash
./gradlew jmixLint
```

In a multi-module build, add `--continue` so that every module is checked even if one fails.

Each module writes its reports to `<module>/build/reports/jmix-lint/`, with file paths relative to the
root project:

- `jmix-lint.json` — simple format for agents and scripts
- `jmix-lint.sarif` — SARIF 2.1.0 for CI and code-scanning tools

`jmixLint` reads the compiled classes **before** entity enhancement and never triggers it.

See [docs/DESIGN.md](docs/DESIGN.md) for how it works and [AGENTS.md](AGENTS.md) for contributing.
