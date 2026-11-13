# Review: open items

What the review of 2026-11-12 found and nobody has fixed yet. The items that were fixed (class lookup,
task wiring, malformed XML, duplicate findings, `saveWithoutReload()`, silent up-to-date runs,
suppressions, declaration positions and columns, Kotlin data-class entities, `transient` fields) are
described in [DESIGN.md](DESIGN.md) and not repeated here. Items keep their numbers when others are deleted.

State of the code these notes describe: commit `cf8b4ab` plus the split into `jmixLintAnalyze` and
`jmixLint`. Delete an item when it is fixed, and move anything decided into DESIGN.md.

Each item says how it was checked:

- **Run**: reproduced by running the built plugin jar on a small throwaway Gradle project.
- **Read**: seen in the code, not run.
- **Reasoned**: an argument that hasn't been tested.

## How to reproduce

The built jar can be applied to a throwaway project without publishing it:

```groovy
buildscript { dependencies { classpath files('<repo>/jmix-lint-gradle-plugin/build/libs/jmix-lint-gradle-plugin-<version>.jar') } }
apply plugin: 'java'
apply plugin: 'io.jmix.lint'
dependencies { implementation files('libs/stubs') } // a directory of compiled stub classes
```

Jmix, Spring and JPA types can be stubs with the real names, as in `jmix-lint-core/src/test/java`.
Give stub annotations the `@Target` of the real ones (`FIELD` and `METHOD` for the JPA annotations).
Without it, Kotlin puts an annotation written on a constructor property on the constructor parameter
instead of the field, and the entity rules report things that aren't there.

## 5. `JmixInvalidEventListener` in final classes

**What happens.** The rule reports every `final` method annotated with `@EventListener` or
`@TransactionalEventListener`, outside views and fragments. Kotlin classes and methods are final by
default, and DESIGN.md notes that the Jmix Kotlin template doesn't apply the all-open plugin. So every
listener method of a Kotlin bean is reported.

**The argument (Reasoned, not tested).** The problem the rule is about needs a class-based proxy: the
call lands on the proxy subclass, whose injected fields are null. A final class can't be subclassed. If
Spring needs such a proxy for it (`@Transactional` and so on), the application fails at startup with an
error about the final class; if it doesn't, a final listener method does no harm. Either way the
finding doesn't describe a problem in a final class, and following it (making the method `open` while
the class stays final) changes nothing.

**Not checked.** That Spring really can't call a final listener method wrongly in a final class in any
setup, for example with interface-based (JDK) proxies when `proxyTargetClass` is off. Whether the
all-open (`kotlin-spring`) plugin is absent from the current Jmix Kotlin templates.

**Suggested fix.** Add `ClassInfo.isFinal` and skip methods whose class is final. Before that, test the
argument on a small Spring Boot application: a final Kotlin `@Component` with a listener, with and
without `@Transactional`. Studio has the same behaviour, so this would be another deliberate difference.

## 6. Documentation that no longer matches the code

- **DESIGN.md, "Open questions"**: "runs on Gradle 8.12.1 (Jmix 2.5) with all 26 rules" is a data point
  from 2026-11-11. It hasn't been repeated with the 27 rules and the two tasks.
- **DESIGN.md, "Known differences"**: two entries describe differences that uncommitted changes in the
  Studio working tree (`jmix-studio-branch`, seen 2026-11-13) remove. When those are committed, delete
  or reword the entries:
  - `JmixInvalidEventListener` "skips `View` and `Fragment` subclasses ... Studio reports them":
    `EventListenerMethodInspection` there now skips views and fragments too.
  - `JmixIncorrectCreateEntity` "Studio excludes CUBA's `KeyValueEntity` instead ... (a Studio bug)":
    `IncorrectCreateEntity` there now excludes `io.jmix.core.entity.KeyValueEntity`.

## 7. Studio: `JmixUnusedSaveResult` on Jmix 2.0 to 2.5

Not a jmix-lint item; recorded here because the review found it.

`UnusedDataManagerSaveResultInspection` in Studio runs when the module is Jmix 2.0 or later
(`isJmix2Plus`). Its message and its quick fix (`ReplaceWithSaveWithoutReloadFixFactory`) use
`saveWithoutReload()`, which exists since Jmix 2.6: `void saveWithoutReload(Object... entities)` in
`UnconstrainedDataManager`, jmix commit `2c73991b02` (issue #4377), first tag `v2.6.0-RC1`. On Jmix 2.0
to 2.5 the inspection suggests a method that doesn't exist, and the quick fix produces code that doesn't
compile.

jmix-lint now checks that the method exists on the project's `DataManager`. Studio could check the
version (2.6) or resolve the method the same way.

## 8. Deferred: a cap on printed findings

Raised when `jmixLint` started printing on every run; put off on 2026-11-13. It is written up in
DESIGN.md under "Open questions" ("A cap on printed findings").

## Smaller observations

None of these was raised as a review finding. They were noticed while reading the code and are kept
here so they aren't lost. All **Read** unless marked.

- **A crashing rule doesn't fail the build.** `LintEngine` records the exception as a rule failure,
  `jmixLint` prints a warning, the build succeeds. In CI, a rule that always crashes is a rule that is
  silently off. Consider failing `jmixLint` on rule failures unless `ignoreFailures` is set.
- **Only `Exception` is caught.** A `LinkageError` or `StackOverflowError` in a rule (deep recursion in
  `XmlElement.descendants()` on a pathological file, for example) ends the task instead of being
  recorded as a rule failure.
- **Targets of resource findings contain line numbers** (`...fetch-plans.xml#fetchPlan@12`). If the
  planned baseline file identifies findings by rule and target, these change whenever a line is added
  above them.
- **XML is always decoded as UTF-8** (`XmlParser.read`), whatever the encoding declaration says. A file
  in another encoding gets wrong text or a parse error, which `JmixLintMalformedXml` then reports.
- **Files outside the module directory are reported with absolute paths** (`LintContext.relativePath`).
  With a source directory outside the module, the cached report contains a path from the machine that
  produced it.
- **`ProjectResources.rootElements`** uses `getOrPut` with nullable values. `getOrPut` treats a stored
  null as missing, so the root element of a file that isn't XML with a readable root is looked up again
  on every call. A matter of speed only.
- **Framework type names are tested against stubs only.** The constants in `JmixNames.kt` and the stubs
  in `src/test/java` were written from the same assumptions, so a wrong package name would switch a rule
  off and no test would fail. On 2026-11-12 all of them were compared by hand with the constants in the
  Studio sources and matched. A test that resolves each name in real Jmix 2.x and 3.x jars would keep it
  that way.

## Not checked by the review

- A Jmix 2.x project after the fixes (petclinic, Jmix 2.5, was last run on 2026-11-11, before them).
- Any Kotlin project. The Kotlin findings above come from single files compiled by hand.
- Gradle versions other than 9.8.2 (the build) and 8.14.3 (throwaway projects). The TestKit version
  matrix from DESIGN.md's open questions doesn't exist yet.
- Windows: path separators in reports, line endings in the source and XML line lookups.
- How closely the entity rules follow Studio's entity model (`EntityPsi` attributes against raw fields)
  beyond the cases in the fixtures.
