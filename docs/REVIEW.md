# Review: open items

What the review of 2026-11-12 found and nobody has fixed yet. The items that were fixed (class lookup,
task wiring, malformed XML, duplicate findings, `saveWithoutReload()`, silent up-to-date runs) are
described in [DESIGN.md](DESIGN.md) and not repeated here.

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

## 1. Suppressions are not read

**What happens.** DESIGN.md ("Rules") says rule IDs are the Studio short names "so results,
suppressions and docs match across the IDE and the linter". Nothing in the engine reads suppressions.
A finding that a developer suppressed in the IDE is still reported by `jmixLint`. The only control is
`jmixLint { disabledRules = [...] }`, which switches a rule off for the whole module.

Also, a rule ID in `disabledRules` that doesn't exist is ignored without a message (**Run**:
`disabledRules = ['JmixNoSuchRule']` changed nothing and printed nothing). A typo there leaves the rule
on, and nobody notices. See `LintEngine.run`.

**Why it matters.** An agent can't mark a false positive as accepted in one place. It either leaves the
warning, which then shows on every run, or "fixes" code that was right. For people, the IDE and the
linter disagree about what is suppressed.

**Checked.** Read: no code looks for suppression markers.

**Suggested fix.**

- Honour the markers IntelliJ writes, since the IDs are the same. As far as I know they are the
  following; confirm each against IntelliJ before implementing:
  - Java: `@SuppressWarnings("RuleId")` on a class, field or method, and `//noinspection RuleId` on the
    line before a statement;
  - Kotlin: `@Suppress("RuleId")` and `//noinspection RuleId`;
  - XML: `<!--suppress RuleId -->` before the element;
  - `.properties`: `# suppress inspection "RuleId"` before the property.
- `@SuppressWarnings` and `@Suppress` have source retention, so they aren't in bytecode. This needs the
  source text: find the declaration with `SourceLocator` and look at the lines above it. The engine is
  the natural place: after a rule returns its findings, drop those whose location is suppressed, so
  rules don't change.
- Warn about unknown IDs in `disabledRules` (in the analysis task, and in the JSON report so that
  `jmixLint` can print it on every run).

**To decide.** Whether a suppressed finding disappears or is kept in the JSON report with a
`suppressed` flag. How this relates to the baseline file planned in DESIGN.md ("Running with `check`").

## 2. Kotlin data-class entities: generated methods have no line numbers

**What happens.** DESIGN.md ("Build integration") and the KDoc of `Enhancement.isGeneratedMethod` in
`ClassModel.kt` say that javac and kotlinc always emit line numbers, so a method without them in an
enhanced class was added by the enhancer. For Kotlin this is wrong: the `equals()`, `hashCode()`,
`toString()` and `copy()` that the compiler generates for a `data class` have no line number table.

Consequences for a `@JmixEntity @Entity data class`:

- **Raw classes (Jmix 3.0 and later).** `JmixManualEqualsHashcodeListener` reports `equals()` and
  `hashCode()`, as DESIGN.md's "Known differences" intends, but without a line. `JmixIncorrectCreateEntity`
  also reports the generated `copy()`, because it contains `new DataEntity(...)`: a finding on code the
  developer didn't write and can't change, also without a line.
- **Classes enhanced in place (Jmix 2.x).** The class implements an enhancement marker interface, so
  `isGeneratedMethod` drops every method without line numbers, the data-class ones included. Both
  findings disappear. The documented behaviour ("also reports the `equals()` / `hashCode()` that Kotlin
  generates for a `data class` entity") holds on Jmix 3 only.

**Checked.** Run. A data-class entity compiled with Kotlin 2.0.21 (`javap -l` shows no
`LineNumberTable` for the four methods), linted as it is and again after adding the
`io.jmix.core.entity.JmixEntityEntryEnhanced` interface with Javassist. First run: one
`JmixIncorrectCreateEntity` and two `JmixManualEqualsHashcodeListener`, all without a line. Second run:
none of the three.

```kotlin
@JmixEntity
@Entity
data class DataEntity(
    @Id @Column(name = "ID") var id: Long? = null,
    @Column(name = "NAME") var name: String? = null,
)
```

There is no fixture for this: `EqualsEntitiesKt.kt` has a hand-written `equals()` only.

**Why it matters.** Low frequency (Jmix advises against data classes for entities), but the result
depends on the Jmix version, one finding is a false positive, and the stated rule about line numbers
is what the enhancement filter rests on.

**Suggested fix.**

- Correct the statement in DESIGN.md and in the KDoc.
- `JmixIncorrectCreateEntity`: skip instructions in methods that have no line numbers, or at least
  `copy` and `copy$default` of a Kotlin class. A `new` the developer wrote always has a line.
- `JmixManualEqualsHashcodeListener`: decide what the rule should say for a data class, then make both
  Jmix versions agree. One option: report the class once ("data class entity: Kotlin generates
  `equals()` and `hashCode()` from all properties"), found through `kotlin.Metadata` or through `copy` +
  `component1`, independent of line numbers.
- Add a Kotlin data-class fixture, raw and enhanced (`RuleFixtures.enhance`).

## 3. Class-level findings can point at a comment

**What happens.** `SourceLocator.classLine` takes the first line of the file that matches
`\b(class|interface|enum|object|record)\s+<Name>\b`. A Javadoc or comment above the declaration that
mentions "class Customer" matches first.

**Checked.** Run. For this file, `JmixEntityIdMissing` and `JmixInstanceName` were reported at line 8;
the class is declared at line 14.

```java
/**
 * The class Customer is the root of the sales model.   <- line 8, reported
 * Unlike the legacy class Order it has no version.
 */
@JmixEntity
@Table(name = "CUSTOMER")
@Entity
public class Customer {                                  <- line 14
```

**Why it matters.** The line is a few lines off, in the same file, so it is a small error. But member
lines are searched starting from the class line, and SARIF viewers and agents jump to it.

**Suggested fix.** Skip lines that are comments: lines starting with `*`, `/*` or `//` after trimming,
and anything inside a `/* ... */` block. The same file has two related, smaller cases (**Read**, except
where noted):

- A field declared together with another one (`private String note, comment;`) has no line: the
  pattern expects the type right before the name. **Run**: `comment` was reported with the file only.
- The Java field pattern accepts `Type name,`, so a constructor parameter with the same type and name
  as a field, declared above the field, would be taken for the field.

## 4. `JmixEntityFieldWithoutAnnotation` reports `transient` fields

**What happens.** A field with the Java `transient` modifier and no annotation is reported ("Field
'cache' has no JPA annotation"). JPA doesn't persist `transient` fields, so there is nothing to
annotate. The rule checks `isStatic` and the annotations only (`needsPersistenceAnnotation`);
`FieldInfo` has no `isTransient`. Kotlin's `@kotlin.jvm.Transient` compiles to the same modifier and
would be reported too (**Reasoned**).

**Checked.** Run, with `private transient Object cache;` in a JPA entity.

**Same in Studio.** `EntityFieldWithoutAnnotation.isNeedsPersistenceAnnotation` has the same condition,
so this is a faithful port. Changing it here is a deliberate difference; changing it in Studio as well
keeps the two in line.

**Suggested fix.** Add `FieldInfo.isTransient` (access flag `TRANSIENT`) and skip such fields. List it
under "Known differences" in DESIGN.md unless Studio changes too.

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

- **README.md** says "Nine entity rules so far". There are 27 rules.
- **DESIGN.md, "Approach" table**: "StAX parser that keeps line/column". The parser is SAX
  (`XmlParser` in `Xml.kt`); element and attribute lines are found by searching the text backwards from
  the position SAX reports. StAX only reads the root element name.
- **Column.** The JSON format documents a `column` field ("Output and agent usage"), and `Location` has
  one, but no rule sets it. Either drop it from the documented format or fill it for XML.
- **DESIGN.md, "Build integration"** and the KDoc of `Enhancement.isGeneratedMethod`: "javac and kotlinc
  emit them by default". See item 2.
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
