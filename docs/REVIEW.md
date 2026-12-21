# Review: open items

What the reviews found and nobody has fixed yet: items 6 and 7 and the smaller observations come from the
review of 2026-11-12; the notes on the data model rules under "Not checked by the review" from the review of
2026-11-25; the notes marked 2026-11-27 from the review of that day (seven code, role and report rules, and
three Studio fixes); the notes on the fetch plan and localization rules under "Not checked by the review" from
a second review on 2026-11-27 (three rules, and Studio's check of Flow UI descriptors); the notes on the Flow
UI view rules from the review of 2026-11-30 (five rules, and four Studio inspections); the notes on the rules
about method bodies and lambdas under "Not checked by the review" from a second review on 2026-11-30 (three
rules, the analysis of the operand stack behind them, and the new checks of `JmixFlowViewDescriptor`); the
notes on the rules that compare the module with its compile classpath from the review of 2026-12-01 (seven
rules, two extended ones, the classpath index behind them, and one Studio fix); the notes on
`JmixScreenControllerInjects`, `JmixInvalidInstalledDelegate` and `JmixAttributeNotExistsInFetchPlan` under
"Not checked by the review" from a second review on 2026-12-01 (those three rules, the classes that may hold
handlers, the fixes of items 29 and 30, and Studio's changes to five inspections); the notes on the fixes of
item 31 from a third review on 2026-12-01 (descriptors that extend another, in both tools, and the changes to
`JmixAttributeNotExistsInFetchPlan`); the notes on the fix of item 32 from the review of 2026-12-02 (the merge
of a descriptor into those it extends, in both tools); the notes on event types and installation points from
the review of 2026-12-03 (the generic types read from class files, the event type of
`JmixInvalidEventHandler`, the installation point and the parameter types of `JmixInvalidInstalledDelegate`,
and one Studio fix); the notes on the structure checks of `JmixFlowViewDescriptor` from a fourth review on
2026-12-03 (the children the UI kits allow a component, the component library reworked for them, and two
Studio changes); the notes on the lookup of an element in the element around it from the review of 2026-12-04
(the elements of an element group, `availableTags` entries with an alias, and the lookup of a component by its
name alone, in both tools); the notes noticed on 2026-12-04 and 2026-12-07 while fixing the notes of a second
review of 2026-12-04 (of Studio's `feature/jmix-lint` branch as a whole: its eleven commits since `master`,
read against Jmix's sources); and the note on included builds without the plugin from the review of
2026-12-08 (the uncommitted batch of that day: hints on findings, the baseline, the cap on printed findings, the
Gradle properties that take precedence over the extension, and `jmixLintAll` for multi-module builds and
composite projects).
The items that were fixed (class lookup, task wiring, malformed XML, duplicate findings,
`saveWithoutReload()`, silent up-to-date runs, suppressions, declaration positions and columns, Kotlin
data-class entities, `transient` fields, listeners in final classes; from the second review, items 9 to 14 on
the data model rules; from the third, items 15 to 21 and its smaller observations on the code and role rules
and on Studio; from the fourth, item 22 and its smaller observations on the fetch plan rules; from the fifth,
items 23 and 24 and two of its smaller observations on the Flow UI view rules; from the sixth, items 25 to 28
and its smaller observations on the rules about method bodies and lambdas; from the seventh, items 29 and 30
and three of its smaller observations on the classpath rules; from the eighth, item 31 and its smaller
observations on the three rules; from the ninth, item 32 on the elements of a descriptor that extends another;
from the tenth, item 33 on a descriptor whose parent isn't found; from the eleventh, item 34 and its smaller
observations on the component library; from the twelfth, items 35 and 36 on actions that replace standard ones
and tabs found by their own id; from the thirteenth, items 37 to 39 on the delegates of columns and of a
fragment's class and on raw delegates with a wildcard, and its smaller observations on a part a grid doesn't
have and on wildcards of a class that isn't generic; from the fourteenth, its smaller observation on a field
injected by a part a grid doesn't have; from the fifteenth, its smaller observations on the elements of an
element group and on Studio's lookup of components by their namespace; from the sixteenth, its smaller
observations on elements deeper than two levels below their component and on lines of DESIGN.md that weren't
wrapped; and from the seventeenth, items 42 to 44 on Studio's installation points, `ext` namespace and lazy
tabs, and its smaller observations on `ext:index`, abstract actions, the Jmix version of property filters,
`ORIGINAL_ITEM`, the lazy tab of a custom action and the nits, items 41 and 45 on the class of a repeated
`fragment` or `component` and on the cost of the merged descriptor, item 40 on renaming a field injected with
an element of a descriptor its view's descriptor extends, and its smaller observations on the parts of a grid
with `includeAll` and the columns of a `JOINED` subclass's table; from the eighteenth, item 46 on the type of
an `editorActionsColumn`; from the nineteenth, item 8 on a cap on printed findings, item 47 on the matching of
the baseline, and its smaller observations on the hints of grids with `includeAll` and of built-in fetch plans
and on the docs; from the twentieth, item 48 on the fetch plans of add-ons and the attributes Jmix always
loads, and its notes on the severities of a duplicated entity name, of `@LookupComponent` and of a component
that isn't found; and from the twenty-first, item 49 on the report of a quiet run, and its smaller observations
on the path of a baseline, the hint of a duplicated menu item and a comment line) are described in
[DESIGN.md](DESIGN.md) and not repeated here. Items keep their numbers when others are deleted.

State of the code these notes describe: for items 6 and 7, commit `cf8b4ab` plus the split into
`jmixLintAnalyze` and `jmixLint`; for the data model notes, commit `16a2bb6` plus the uncommitted batch of
twelve data model rules; for the notes of 2026-11-27, commit `e80cd78` plus the uncommitted batch of seven
rules, and Studio's `feature/jmix-lint` at `51ae128329` plus its uncommitted changes; for the fetch plan and
localization notes, commit `1c22e2a` plus the uncommitted batch of three rules, and Studio's
`feature/jmix-lint` at `a9b31a265c` plus its uncommitted change; for the Flow UI view notes, commit `cc79717`
plus the uncommitted batch of five rules, and Studio's `feature/jmix-lint` at `edcfd41dcc` plus its
uncommitted changes; for the notes on method bodies and lambdas, commit `7cad514` plus the uncommitted batch
of three rules, and Studio's `feature/jmix-lint` at `1988a37939`; for the notes on the classpath rules, commit
`455100e` plus the uncommitted batch of seven rules, and Studio's `feature/jmix-lint` at `b7c89359d9` plus its
uncommitted change; for item 31 and the notes of the second review of 2026-12-01, commit `25b991c` plus the
uncommitted batch of three rules, and Studio's `feature/jmix-lint` at `4e1afeb7e6` plus its uncommitted
changes; for the notes of the third review of 2026-12-01, the same commits plus the uncommitted fixes of item
31 in both; for the notes of 2026-12-02, the same commits plus the uncommitted fixes of items 31 and 32 in
both; for the notes of 2026-12-03, commit `1b30b5b` plus the uncommitted batch on event types and installation
points, and Studio's `feature/jmix-lint` at `7f4f95f975` plus its uncommitted change; for the notes on the
structure checks, commit `b0151da` plus the uncommitted batch, and Studio's `feature/jmix-lint` at
`a7d6bc8c86` plus its uncommitted changes; for the notes of 2026-12-04, the same commits plus the uncommitted
changes of that day in both; for the notes noticed while fixing them, jmix-lint's commit `a5b2e4f` and
Studio's `c64cc29ded`, each plus its uncommitted changes of 2026-12-07; for the notes of 2026-12-08, commit
`b32907a` plus the uncommitted batch of that day. Delete an item when it is fixed, and move anything decided into
DESIGN.md.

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

The review of 2026-11-25 ran the rules against the real libraries instead of stubs: `jakarta.persistence-api` 3.1.0,
`jmix-core`, `jmix-eclipselink` and `jmix-data` 3.0.3 and `spring-data-commons`, taken from the Gradle
cache (`~/.gradle/caches/modules-2/files-2.1`) and passed as `implementation fileTree('libs')`.
`NotInstantiatedList` extends EclipseLink's `IndirectList`, so compiling against it also needs EclipseLink
or a two-line stub of `org.eclipse.persistence.indirection.IndirectList`.

The review of 2026-11-27 added `jmix-flowui`, `jmix-security`, `jmix-security-flowui` and `jmix-reports`
3.0.3, `spring-beans`, `spring-context` and `spring-core` 7.0.9 and `jakarta.annotation-api` the same
way. The Classic UI case used stubs of `io.jmix.securityui.role.annotation.MenuPolicy` and `ScreenPolicy`
(with their containers) and `io.jmix.ui.screen.UiController`.

Kotlin sources can be compiled without the Kotlin Gradle plugin, with the compiler that ships in the
Gradle distribution (`<gradle>/lib/kotlin-*.jar`, main class `org.jetbrains.kotlin.cli.jvm.K2JVMCompiler`):
run it from `compileJava.doLast` with `-d` set to the Java classes directory, and add `src/main/kotlin`
to `sourceSets.main.java.srcDir`, so that the plugin sees both the classes and the sources. Spring 7 jars
need `-Xskip-metadata-version-check` with the Kotlin 2.0 compiler of Gradle 8.14.

Studio's inspection tests run from the command line with a JDK 25 (the review of 2026-11-30 used
`jbr-25.0.3`). With JDK 21, `:jmix-intellij:instrumentCode` fails with an `UnsupportedClassVersionError`
(class file version 69.0).

```
JAVA_HOME=<jdk 25> ./gradlew :jmix-flowui:test --tests "*FlowInvalidEventHandlerInspectionTest"
```

The Gradle projects are `jmix-flowui` (`modules/jmix-ui/jmix-flowui`), `jmix-uast-tests` and
`jmix-intellij`. Gradle keeps the result files of the last test run only, so an earlier run can't be
checked from `build/test-results` afterwards. The build succeeds when a test of `jmix-uast-tests` fails
(seen on 2026-12-02), so read the `failures` of the result files rather than the exit code. The test
data isn't an input of the test task: after a change to it alone, Gradle skips the run as up to date
unless it is given `--rerun`.

The second review of 2026-11-30 compiled the Vaadin and Jmix UI stubs of `jmix-lint-core/src/test/java`
(`com/vaadin`, `io/jmix/flowui`) into a jar and used it with the real `jmix-core`, `jmix-security` and
Spring jars. Kotlin compiler flags (`-Xjvm-default=all`, `-Xjvm-default=all-compatibility`,
`-Xlambdas=class`) were added to the compiler command line described above.

`FrameAnalyzer` was checked with a small Java program on the classpath of the plugin jar, which contains
Javassist as `io.jmix.lint.shaded.javassist`, its `bytecode.analysis.Analyzer` included. For every method
of the given jars the program calls `FrameAnalyzer(classFile, method).analyze()` and counts exceptions and
null results. At every call it compares each known receiver and argument with the type Javassist's
`Analyzer` has in that stack slot: the class of a `Construction`, the return type of a `CallResult`, the
type of a `Field`, and for a `Local` the type of that variable. On about 339,000 methods (`jmix-core`,
`jmix-data`, `jmix-eclipselink`, `jmix-flowui`, `jmix-security` and `jmix-reports` 3.0.3, three Spring
7.0.9 jars, `kotlin-stdlib` and `kotlin-compiler-embeddable` 2.0.21, Groovy 3.0.24 and the plugin jar)
there was no exception, 41 null results, all for methods with `jsr` or `ret`, and no reachable call
without a frame. Of 1.75 million values 275 had another type than expected; the hundred or so that were
looked at have a cast between the value and the call.

The review of 2026-12-01 used a build of two modules, `addon` and `app`, where `app` has
`implementation project(':addon')`. Both had the plugin applied from the root's `buildscript` classpath
and the real `jmix-core`, `jmix-data`, `jmix-security`, `jmix-security-flowui` and `jmix-reports` 3.0.3
jars as `api fileTree(...)`; `@SpringBootApplication` was a stub with the real name. `--info` prints what
the classpath index found and how long it took. The constant pool scanner was compared with Javassist's
`ClassFile` by a small Java program on the classpath of the plugin jar: on 36,650 class files of Jmix,
Spring, Kotlin and Groovy jars the class and superclass names were equal and no class with one of the
indexed annotations was missed. The same program cut class files short at about 300 lengths each for
item 30.

The second review of 2026-12-01 compiled the stubs again, with those added for the data components,
`MessageBundle` and `ViewElementsDependencyInjector`, and ran the two-module build with a jar of
truncated class files on its classpath (a class file cut at every third length from 11 to 400 bytes) to
check the fixes of items 29 and 30.

The third review of 2026-12-01 added to the single-module project three descriptors that extend one of
the module (item 32) and a view of computed attributes, and read how Jmix merges descriptors in the
sources of `jmix-flowui` 3.0.3 (`io.jmix.flowui.sys.XmlInheritanceProcessor`), from the sources jar in
the Gradle cache.

The review of 2026-12-02 added a descriptor that repeats elements of its parent (a container with one
more fetch plan property and a loader without a query, a column, a button in a lazy tab, `ext:index`,
`extends="classpath:/..."`) and the descriptor of item 33, whose parent doesn't exist.

## 6. Documentation that no longer matches the code

- **DESIGN.md, "Open questions"**: "runs on Gradle 8.12.1 (Jmix 2.5) with all 26 rules" is a data point
  from 2026-11-11. It hasn't been repeated with the 27 rules and the two tasks.
- **DESIGN.md, data model rules**: "These two rules, `JmixEntityColumnName` and
  `JmixToManyCollectionInitialization` follow Studio's inspections as changed on its `feature/jmix-lint`
  branch (2026-11-25)". On that date the changes to `IndexOfMissingColumnInspection`,
  `InstanceNameCyclicReferencesInspection`, `EntityColumnNameInspection` and
  `ToManyCollectionInitializationInspection` were uncommitted in the Studio working tree. Check the
  paragraph again when they are merged, or if they change on the way. The same goes for the paragraph
  on `JmixReassignmentInjectVariable` and the role rules (2026-11-26: `SpringUtils.isInjected`,
  `DesignTimeRoleExcessPermissionInspection`, `DesignTimeRoleScreenPolicyInspection`; 2026-11-27:
  `ReassignmentInjectVariableInspection` finding the assigned field and leaving out `static` ones, the
  inferred view id in `DesignTimeRoleScreenPolicyInspection`, `ResourceRolePolicyType.getUiType`), and
  for the other Studio changes of 2026-11-27 (`SpringUtils.METHOD_ANNOTATIONS` with the `jakarta`
  annotations, `viewClasses` in `ResourceRolePsi` and the two role writers, and Flow UI descriptors in
  `FetchPlanEntityReferenceInspection`), and the paragraphs on the fetch plan rules (2026-11-27:
  properties that widen the extended fetch plan in `UnnecessaryFetchPlanPropertyInspection`, the wildcard
  bound in `EntitySearch.getPropertyReferenceClass`), and on the Flow UI view rules (2026-11-27,
  uncommitted: provided loaders and UI descriptors only in `ProvidedAttributeForFragmentInspection`, Flow
  UI operations in `PropertyFilterOperationInspection` and `IN_INTERVAL` for time types in
  `PropertyFilterWizardSupport`, the lazy tab and the controller without a descriptor in
  `InvalidEventHandlerInspection`, base classes and controllers without a descriptor in
  `UiControllerClassAnnotationsInspection`; 2026-11-30: only `provided="true"`, DTO entities before the
  missing fetch plan in `FlowViewDescriptorInspection`, the Jmix versions of `DATE_EQUALS` and of the
  `FileRef` operations in `PropertyFilterWizardSupport` with `PlatformVersion.jmix_2_7_5_plus`), and on the
  rules about method bodies and lambdas (2026-11-30, uncommitted: grids by variable and getters by property
  in `TooManyColumnComponentRenderersInspection`, `addComponentColumn` in
  `DataLoadInGridColumnRendererInspection`, `create()` and `getDataManager()` in `DataLoadCallInspection`), and
  on the classpath rules (2026-12-01, uncommitted: an entity name declared in both annotations counted once
  in `UniqueEntityNameInspection`; the module's scope, table names compared ignoring case unless quoted,
  and the entity's own superclasses and subclasses skipped in `UniqueTableNameInspection`; the module's
  scope in `ReplaceEntityInSameProjectInspection`), and on the rules of the component-library group
  (2026-12-01, uncommitted: the classes that may hold handlers in `InvalidEventHandlerInspection` and
  `InvalidInstalledDelegateInspection`; a blank `to` and targets of classes without a descriptor in
  `InvalidInstalledDelegateInspection`; the descriptors a view descriptor extends in
  `FlowViewDescriptorService`, `FlowViewDescriptorElementSearch`, `FlowInstallPointScanner` and the
  inspections that look ids up; paths that end at a property that isn't persistent, `@DependsOnProperties`
  from the declaring entity and fields with a container of their own in
  `AttributeNotExistsInFetchPlanInspection`; 2026-12-02, committed as `209eee440f`: Flow UI descriptors merged as Jmix
  merges them in `XmlInheritanceProcessor`, and the merged copy read by `FlowViewDescriptorElementSearch`,
  `FlowViewDescriptorService`, `FlowInstallPointScanner`, `FlowViewDescriptorInspection`,
  `AttributeNotExistsInFetchPlanInspection`, `PropertyFilterOperationInspection` and the lazy tab of
  `InvalidEventHandlerInspection` and `ScreenControllerInjectsInspection`; uncommitted: the lazy tab of an element whose
  class the component library doesn't know in `FlowViewInspectionsService`, with new tests of the injected
  type and of the fragment content type; `@Autowired` fields of other types than components, actions, data
  containers and loaders not compared in `ScreenControllerInjectsInspection`; a type variable not compared in
  `FlowViewControllerInspection`; a tab of a tab sheet or of tabs found by its own id, in a tab sheet
  without an id too, in `FlowViewDescriptorService.findReferencedElement`; an action of the application
  that replaces a standard one in `FlowComponentTypeResolver`, with `FlowActionUtils.findReplacingActionsClasses`;
  the data context's delegate by its `SaveContext` parameter only without a subject in
  `FlowHandlerUtils.findSpecifiedInstallPointBaseMethod`, with new tests of the installation points and
  parameter types of `InvalidInstalledDelegateInspection`; 2026-12-03, uncommitted: the installation point
  of a fragment or a generic component on the class it names in `FlowInstallPointScanner.findInstallPointClass`,
  with `FlowComponentLibrary.namesComponentClass`, and no unknown installation point for one whose class
  isn't found in `InvalidInstalledDelegateInspection`; 2026-12-03, uncommitted: the bound of a wildcard type
  argument in `FlowComponentLibrary.extractSamSignature`, and no missing component or installation point
  for a path Jmix finds though Studio doesn't inject it (`CommonUiDescriptorService.isUnresolvedComponentPart`)
  in `InvalidInstalledDelegateInspection`, `InvalidEventHandlerInspection` and
  `ScreenControllerInjectsInspection`, with `testParts` of their tests; 2026-12-03 and 2026-12-04,
  uncommitted: in `FlowComponentLibrary.getComponent` a tag whose name an element or an element group has
  too looked up in the element around it first, and the component when that isn't known
  (`isElementAsComponentName`); the elements around a tag looked up to the nearest component whose name no
  element has, or the root, instead of two levels (`getDescriptionInTree`, `isAnchorName`); in
  `FlowViewDescriptorInspection.checkSubTags` a child of a class none allows reported after a count is
  exceeded, `availableTags` entries with a namespace alias compared by the local name, and the elements of a
  group (`checkLimitedElements`), with the new `FlowDescriptorStructureInspectionTest`; 2026-12-04,
  uncommitted: the installation point of the data context in a base class of views or an interface
  (`FlowHandlerUtils.isInstalledMethod`, `FlowInstallPointScanner.findInstallPointClass`), only the tabs of a
  tab sheet lazy and `lazy` read in any case (`FlowComponentUtils.isLazyTab`), the lazy tab of a custom
  action (`FlowViewInspectionsService.inspectField`), each descriptor's `ext` namespace and `ext:index` as
  Jmix moves and adds elements (`XmlInheritanceProcessor`), the original tag in
  `URoleScreenElementAccessReferenceProvider` and `AttributesContainerInfo`, the Jmix version of the
  descriptor's module in `PropertyFilterWizardSupport.getAvailableOperations`, abstract `@ActionType`
  classes left out in `FlowActionUtils`, with `testLazyTabs`, `testExtIndex` and new cases of `testActions`
  and `testTargets`; the class of a repeated `fragment` or `component` read from the merged tag in
  `FlowViewInspectionsService.inspectField`, `InvalidEventHandlerInspection` and
  `InvalidInstalledDelegateInspection`, with cases in their `testExtends`; the merged descriptor cached by the
  files of its chain (`FlowViewDescriptorElementSearch.inheritedDescriptor`) and a tag found in it by a map
  (`InheritedDescriptor.merged`), with the new `FlowViewDescriptorElementSearchTest`; the id of an element
  that a descriptor the view's descriptor extends declares kept when a controller field injected with it is
  renamed, with a conflict for a Java field, and a Kotlin field whose `@ViewComponent` gives the id
  renamed alone (`ControllerInjectedFieldRenames`, `CommonUiDescriptorService.findExtendedDescriptor`,
  `XmlInheritanceProcessor.findExtendedFile`), with new cases of `FlowRenameDescriptorComponentTest`;
  2026-12-07, uncommitted: the columns of the entity's table as the DDL generation sees them in
  `IndexOfMissingColumnInspection`, with `testInheritance`; a part of a grid with `includeAll` checked against
  the properties of its entity and its `exclude`, and a declared column without a property that it leaves out
  (`FlowViewDescriptorService.isUnresolvedComponentPart`, `CommonUiDescriptorService.isSkippedElement`), with
  `testIncludeAll` of the three inspections' tests and the new `FlowViewDescriptorServiceTest`; the
  `editorActionsColumn` of Jmix's grids taken as a `DataGridColumn`
  (`FlowComponentUtils.findEditorActionsColumnClass`, in `FlowComponentTypeResolver`,
  `FlowInstallPointScanner` and `FlowComponentLibrary`), with the new `EditorActionsColumnClassTest`).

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

On the Flow UI view rules and the Studio inspections they follow (review of 2026-11-30):

- **Seven findings in the real views of the planted `jmix-crm` copy** (**Run**): "Empty collection loader
  will load all instances of the entity" for the lookup collections of `invoice-detail-view.xml`,
  `invoice-list-view.xml`, `order-list-view.xml` and `payment-list-view.xml`, which have
  `<loader readOnly="true"/>` and no query, delegate or pagination. Studio's check gives the same by
  reading. Worth a look by whoever owns the project; nothing to change in the rule.

On the rules that compare the module with its compile classpath (review of 2026-12-01). All **Read**
unless marked:

- **The classpath is scanned for every module, entities or not.** `UniqueEntityNameRule` and
  `UniqueTableNameRule` ask for `scopeEntities()` before they look at the module's own entities, so the
  index is built even for a module without any. It isn't shared between the modules of a build: each one
  reads the same jars again. On the planted `jmix-crm` copy the scan took about 2 seconds of the 3.4 the
  rules ran (**Run**: 112,570 classes in 387 entries); DESIGN.md says about a second.

On event types and installation points (review of 2026-12-03):

- **A delegate with a wrong parameter type of a generic component isn't reported** (**Run**): a
  `validator` delegate that takes an `Integer` for a text field of strings gets no finding, because a
  generic class is taken raw and its delegate takes an `Object`. This is the parity with Studio that
  DESIGN.md describes; it is kept here so that the limit is visible. A field that isn't generic, such as a
  password field (`Validator<? super String>`), is checked since the fix of the wildcards (2026-12-03).
- **Studio's fix in `FlowHandlerUtils`** (a delegate of the data context with a subject it doesn't have
  is an unknown installation point, not the save delegate) is one condition, and `testDataContext` of
  `InvalidInstalledDelegateFlowUiInspectionTest` covers it (**Run**).

On the structure checks of `JmixFlowViewDescriptor` (fourth review of 2026-12-03):

- **The check is only as strong as the kits** (**Run**): three components in a `split`, a button directly
  in a `tabSheet`, a component inside a `button` or a `textField`, and two loaders or fetch plans in a
  `collection` get no finding, because the kits of Jmix 3.0.3 say nothing about them. Both tools behave
  the same; it is kept here so that the limit is visible.

Noticed while fixing the notes of the second review of 2026-12-04 (on 2026-12-04 and 2026-12-07):

- **A basic element collection counts as a column of the owner's table in jmix-lint** (**Read**).
  `EntityColumns.kt` gives an `@ElementCollection` of a basic or enum type a column, as Studio's
  `isPotentiallyHaveColumn` does; `LiquibaseGeneratorManager.getTableAttributes` leaves it out, as its column
  is in the collection table. An index of the owner on that column isn't reported. Whether Studio's inspection
  leaves it out depends on the cardinality its entity model gives an element collection, which wasn't looked
  at.
- **Studio's tests don't find a column by its path** (**Run**). In `jmix-uast-tests` the component library
  describes a `dataGrid` without its `columns` group (a plain `FlowComponentDescriptionDto`), so
  `FlowViewDescriptorService.findReferencedElement` doesn't find `dataGrid.name` for a declared column, and a
  field of a checked type, a handler or a delegate that refers to one is reported missing. No test of the
  three inspections has one. So the check of a column that `includeAll` leaves out
  (`CommonUiDescriptorService.isSkippedElement`) is tested by `FlowViewDescriptorServiceTest`, not through the
  inspections, and so is the class of an `editorActionsColumn` (`EditorActionsColumnClassTest`: the class, the
  injected type and the event types); the installation point class (`FlowInstallPointScanner`) isn't tested at
  all. Whether Studio finds a declared column in the IDE wasn't checked: the real jmix-crm refers to columns
  by `@Supply` only, which the inspections don't check.

On `jmixLintAll` (review of 2026-12-08):

- **`jmixLintAll` fails by default in a build that includes one without the plugin** (**Run**): with an
  included `build-logic`, whether `settings.gradle` includes it inside `pluginManagement` or outside, it stops
  with "Task with name 'jmixLintAnalyzeBuild' not found in project ':build-logic'" (`jmixLintAnalyzeAll` until
  2026-12-17). README.md and DESIGN.md say
  so, and how to leave a build out (`includedBuilds`). It is kept here because builds of convention plugins
  are common, and the default, all included builds, takes them for builds to check.

## Not checked by the review

- A Jmix 2.x project beyond petclinic (Jmix 2.5), which has been run with every batch since, last on
  2026-11-30, and reports only what was planted in it and one real warning (see DESIGN.md, "Severity"), and
  petclinic at Jmix 2.4.4 and 2.2.3 (2026-12-11).
- Any Kotlin project. The Kotlin findings above come from single files compiled by hand.
- Gradle versions other than 9.8.2 (the build) and 8.14.3 (throwaway projects). The TestKit version
  matrix from DESIGN.md's open questions doesn't exist yet.
- Windows: path separators in reports, line endings in the source and XML line lookups.
- How closely the entity rules follow Studio's entity model (`EntityPsi` attributes against raw fields)
  beyond the cases in the fixtures.

For the data model rules (review of 2026-11-25):

- Studio wasn't run on a project. The review read its sources on `feature/jmix-lint`; the fixes of
  items 12 to 14 added their cases to Studio's inspection tests (`jmix-uast-tests`), Java and Kotlin.
- Kotlin beyond the fixtures. All the cases the review ran were Java.
- A Jmix 2.x project. The rules ran on throwaway projects and on the planted `jmix-crm` copy (Jmix 3.0.3),
  where they reported only the planted problems and nothing in the real entities.
- `dbNameLengths` in a multi-module build beyond the one functional test, for example when the root
  project doesn't apply the plugin.

For the rules and Studio fixes of 2026-11-27:

- Studio wasn't run on a project. What Studio does with an implicit `it` and an add-on's menu comes from
  reading its sources; the other cases are in its inspection tests (`jmix-uast-tests`).
- Whether the role designer removed a `@ViewPolicy` that has only `viewClasses` before the fix of
  2026-11-27. The fix has tests (`JavaResourceRoleFlowTest`, `KtResourceRoleFlowTest`) that keep it.
- `JmixDesignTimeReports` beyond its fixtures. Its checks, messages and anchors were compared with
  `DesignTimeReportsInspection` and `ReportDefModel` by reading and match. `@BandDef(streaming)` isn't in
  Jmix 3.0.3 (`jmix-reports` jar), so the streaming checks ran against the stubs only.
- Kotlin code with several local variable table entries for one variable (suspend functions,
  `try`/`finally`). The API usage rules merge findings with the same location, or without a line the
  same target, so one finding is expected; not run.

For the fetch plan and localization rules (second review of 2026-11-27):

- Studio wasn't run. `FetchPlanEntityReferenceInspection`, `UnnecessaryFetchPlanPropertyInspection`,
  `FetchPlanController`, `FetchPlan.getParent` and `getPropertyEx`, `EntityTrait` and
  `DataModelLocalizedMessageMissingInspection` were compared with the rules by reading; the messages
  match. Studio's tests (the new Flow one for both platforms, the Classic one and the
  unnecessary-property one) passed on 2026-11-27 by their result files, not run again by the review.
- DTO entities. Jmix's `_local` leaves out a read-only property of an entity that isn't a JPA entity
  unless it is marked to be included (`FetchPlanRepositoryImpl.isPersistent`); Studio's model of `_local`,
  which the rule copies, holds every attribute of a DTO entity. A fetch plan of a DTO entity that
  extends `_local` and lists such a property would be reported though the property is needed. Read.
- A fetch plan that redefines a name it extends (`name="_base" extends="_base"`, or two shared fetch
  plans with one name in different files) and an entity that replaces its parent. Studio's
  `FetchPlan.getParent` has special cases for both (`getParentFetchPlanWithSameName`,
  `isReplaceParent`) that `EntityFetchPlans.parent` follows only in part.
- Messages in a module without an application or Jmix module class, and bundles named by
  `@MessageSourceBasenames`, beyond the fixtures.

For the Flow UI view rules (review of 2026-11-30):

- Studio wasn't run on a project. Its tests were: the four new Flow UI tests of `jmix-flowui` on both
  platforms, and `InvalidEventHandlerTest`, `InvalidEventHandlerFlowUiInspectionTest`,
  `UiControllerClassAnnotationsInspectionTest` and `PropertyFilterWizardSupportTest` of
  `jmix-uast-tests`, all passing with the uncommitted changes.
- Controllers on a real classpath beyond the planted `jmix-crm` copy (28 descriptors, no false report
  from the controller rules) and petclinic. The throwaway project of the review had descriptors and
  entities only; the controller cases are those of the fixtures, which use stubs of the Jmix and Vaadin
  classes.
- Kotlin controllers beyond the one fixture.
- Which other elements Studio's component library gives composite ids (`hasCompositeInjectId`: the
  children of any element group that isn't the view). jmix-lint counts the components of a layout that
  aren't in its own list as having plain ids; a duplicate inside such a group would be reported by
  jmix-lint and not by Studio. None turned up in the two projects.
- A handler parameter that is an abstract event class or an interface other than `SelectionEvent`.
  Studio's `EventsPsiUtils.isEventClass` and the rule reject it ("must have single argument with type
  that extends java.util.EventObject"); whether Jmix subscribes such a handler wasn't checked.
- A property filter on a type without a Jmix datatype. Jmix throws for it; the rule gives the default
  operations.

For the rules about method bodies and lambdas (second review of 2026-11-30):

- Studio wasn't run, and its tests weren't run again: it has no changes in this batch.
  `DataLoadCallInspection`, `DataLoadInRowLevelPredicateInspection`,
  `DataLoadInGridColumnRendererInspection`, `TooManyColumnComponentRenderersInspection` and the parts of
  `FlowViewDescriptorInspection` behind the new descriptor checks were compared with the rules by reading;
  the messages match.
- Kotlin before 2.0. The lambdas compiled to classes came from the 2.0.21 compiler with
  `-Xlambdas=class`.
- The real Vaadin classes beyond the planted files of the `jmix-crm` copy (`PlantedGridSetup.java`,
  `PlantedPredicateRole.java`, `planted-components-view.xml`), where all planted problems are reported
  and nothing else is. The throwaway project used the stubs of `src/test/java` for Vaadin and the Jmix
  UI.
- What `FrameAnalyzer` says beyond types. The comparison with Javassist's `Analyzer` (see "How to
  reproduce") shows that a value is in the stack slot the analysis puts it in, by its type; it can't tell
  two fields or variables of one type apart. Methods with `jsr` or `ret` aren't analysed, by design.
- `this.addComponentColumn(...)` in a class that extends `DataGrid`. jmix-lint doesn't count it
  (**Run**); what Studio's `gridKeyOf` (`gridIdOf` at the time of the review) gives for `this` wasn't checked.

For the rules that compare the module with its compile classpath (review of 2026-12-01):

- Studio wasn't run on a project. `UniqueEntityNameInspection`, `UniqueTableNameInspection`,
  `ReplaceEntityInSameProjectInspection`, `UnknownPropertyDatatypeInspection`,
  `DesignTimeRoleDuplicatedCodeInspection`, `DesignTimeRoleDuplicatedNameInspection`,
  `DesignTimeRoleAbsentScreenInspection` with `BaseDesignTimeRoleInspection`, `EntityUtil.getTable` and
  `DatatypeClassSearch` were compared with the rules by reading; the messages match.
  `UniqueEntityNameInspectionTest` passed with the uncommitted fix (**Run**, JDK 25).
- A composite build. The plugin takes the artifacts with a `ProjectComponentIdentifier`, which the
  projects of an included build have too (**Reasoned**).
- A Kotlin module as the project dependency, and a dependency consumed as a jar. A module with two class
  directories is covered since by a functional test with a Groovy and Java module (2026-12-01).
- That the tests of both repositories fail when each fix is undone, as the author of the batch reports.
- What Studio's `FlowViewControllerService.getId` gives a view without an id, and `isApplication` of a
  module: DESIGN.md's account of both was taken as it is.
- The unique report code beyond the fixture and the planted `jmix-crm` copy; the throwaway project had no
  reports.
- Menus with `jmix.ui.composite-menu` switched off, where Jmix doesn't merge the menus of add-ons. The
  rule always reads them.

For `JmixScreenControllerInjects`, `JmixInvalidInstalledDelegate` and `JmixAttributeNotExistsInFetchPlan`
(second review of 2026-12-01):

- Studio wasn't run on a project. A view whose descriptor extends another (item 31, since fixed) is
  covered by its tests since 2026-12-01, not by a run.
  `ScreenControllerInjectsInspection` with `InjectedComponentInspectionBase`,
  `InvalidInstalledDelegateInspection`, `InvalidEventHandlerInspection` and
  `AttributeNotExistsInFetchPlanInspection` were compared with the rules by reading; the messages match.
  Their tests passed with the uncommitted changes (**Run**, JDK 25):
  `AttributeNotExistsInFlowUiFetchPlanInspectionTest`, `InvalidEventHandlerFlowUiInspectionTest`,
  `InvalidEventHandlerTest`, `InvalidInstalledDelegateFlowUiInspectionTest` and
  `ScreenControllerInjectsFlowUiInspectionTest`, and for the changes committed in `4e1afeb7e6`,
  `UniqueTableNameInspectionTest` and `ReplaceEntityInSameProjectInspectionTest`.
- The `MessageBundle` check on Jmix before 2.3. The rule tells the version by whether
  `ViewElementsDependencyInjector` refers to `MessageBundle`; that was seen in `jmix-flowui` 3.0.3 and in
  the stub, and petclinic (Jmix 2.5) reports nothing. No project with an older Jmix was at hand.
- The real Vaadin and Jmix UI classes beyond the planted `jmix-crm` copy, where the three rules report
  the planted problems and, in the real code, nothing since a path ends at a property that isn't
  persistent (2026-12-01; before, the `order.client` column of `payment-list-view.xml`). The throwaway
  project used the stubs of `src/test/java`.

For the fixes of item 31 and of the notes on `JmixAttributeNotExistsInFetchPlan` (third review of
2026-12-01):

- Studio wasn't run on a project. Its changes (`FlowViewDescriptorElementSearch.descriptorChain` and
  `isDescriptorChainComplete`, and their use in `FlowViewDescriptorService`, `FlowInstallPointScanner`,
  `InvalidEventHandlerInspection`, `InvalidInstalledDelegateInspection`,
  `ScreenControllerInjectsInspection`, `UiControllerClassAnnotationsInspection`,
  `AttributeNotExistsInFetchPlanInspection` and `FlowViewDescriptorInspection`) were compared with
  `DescriptorInheritance` and the rules by reading. Eight test classes of `jmix-uast-tests` passed with
  them (**Run**, JDK 25, 19 tests): `AttributeNotExistsInFlowUiFetchPlanInspectionTest`,
  `InvalidEventHandlerFlowUiInspectionTest`, `InvalidEventHandlerTest`,
  `InvalidInstalledDelegateFlowUiInspectionTest`, `InvalidInstalledDelegateInspectionTest`,
  `ScreenControllerInjectsFlowUiInspectionTest`, `ScreenControllerInjectsInspectionTest` and
  `UiControllerClassAnnotationsInspectionTest`. `descriptorChain` has since been replaced by the merge of
  2026-12-02 (DESIGN.md).
- The change to `FlowViewDescriptorInspection`, a URL query parameter whose component isn't found when a
  parent descriptor isn't found either, is from reading only: no test has that case. Its tests are in
  `jmix-uast-tests` (`EmptyCollectionLoaderInspectionTest` and others), whose full run passed on 2026-12-01
  (495 tests, by the author's account; the review's later targeted run replaced its result files).
- A parent descriptor in a module of the build that the module depends on. The lookup reads the resources
  of those modules (`projectResources`) by reading; the throwaway project had the parent in the module
  itself, and the planted `jmix-crm` copy in a jar (`jmix-security-flowui`), where it is found (**Run**).
- The `ext:index` attribute and elements matched without an id (a single element of the same name, a
  button by its action, a column by its property or key). They change where and into what an element is
  merged, not whether an id exists.

For the fix of item 32 (review of 2026-12-02):

- Studio wasn't run on a project. `InheritedDescriptor`, the changes to `XmlInheritanceProcessor` (the
  locators for Flow UI descriptors, `getOriginalTag`) and their use in the inspections were compared with
  `DescriptorMerge` and `DescriptorScope.own` by reading. Ten test classes of `jmix-uast-tests` passed with
  them (**Run**, JDK 25, 25 tests): `AttributeNotExistsInFlowUiFetchPlanInspectionTest` with `testMerge`,
  `EmptyCollectionLoaderInspectionTest` with `testExtends`, `InvalidEventHandlerFlowUiInspectionTest`,
  `InvalidEventHandlerTest`, `InvalidInstalledDelegateFlowUiInspectionTest`,
  `InvalidInstalledDelegateInspectionTest`, `ScreenControllerInjectsFlowUiInspectionTest`,
  `ScreenControllerInjectsInspectionTest`, `UiControllerClassAnnotationsInspectionTest` and
  `PropertyFilterWizardSupportTest`.
- `DescriptorMerge` against Jmix by running Jmix. It was compared with the source of
  `io.jmix.flowui.sys.XmlInheritanceProcessor` 3.0.3 by reading: the same locators, in the same order.

For event types and installation points (review of 2026-12-03):

- Studio's full suites and the mutations of the batch. The review ran seven test classes of
  `jmix-uast-tests` (**Run**, JDK 25, 21 tests): `InvalidEventHandlerFlowUiInspectionTest`,
  `InvalidEventHandlerTest`, `InvalidInstalledDelegateFlowUiInspectionTest` with `testDataContext` and
  `testTypes`, `InvalidInstalledDelegateInspectionTest`, `ScreenControllerInjectsFlowUiInspectionTest`,
  `ScreenControllerInjectsInspectionTest` and `FragmentContentTypeInspectionTest`.
- Studio on a project with a delegate of a column or of a fragment's class. What items 37 and 38 (since
  fixed) said about Studio came from reading. Studio's `testTypes` of `InvalidInstalledDelegateFlowUiInspectionTest`
  has a delegate of a fragment's class since the fix; none of a column, whose Vaadin class isn't on the
  classpath of Studio's tests.
- Kotlin controllers. The handlers and delegates the review ran were Java.
- A Jmix 2.x project beyond petclinic (Jmix 2.5), which reports nothing new. The review's own cases ran
  on Jmix 3.0.3: 25 handlers and 22 delegates that fit their targets got no finding, and the 7 handlers
  of a wrong event type were all found.
- Components of add-ons (charts, maps) as targets of handlers and delegates.

For Studio's `feature/jmix-lint` branch as a whole (second review of 2026-12-04):

- Studio wasn't run, and neither were its tests: items 40 to 45 (since fixed) and the notes above are from
  reading. IntelliJ IDEA reported no errors in `XmlInheritanceProcessor`, `FlowViewDescriptorInspection`,
  `FlowComponentLibrary` and `InvalidInstalledDelegateInspection`.
- Jmix's behaviour was read in the sources of Jmix's `master` (`9636164`, 2026-11-26), not 3.0.3:
  `XmlInheritanceProcessor`, `TabSheetLoader`, `TabsLoader`, `ActionsImpl` with `ActionsConfiguration` and
  `FlowuiAutoConfiguration`, `PropertyFilterSupport`, `DataComponentsLoaderSupport.checkProvided`,
  `ViewDescriptorUtils.getInferredViewId`, `FetchPlanRepositoryImpl`, `ReflectionCacheManager`,
  `DataGrid.getSubPart`, `AutowireUtils` and `ResourcesImpl.getResource`. The branch agrees with them except
  where items 43 and 44 and the notes above say.
- About twenty statements of DESIGN.md about Studio's `feature/jmix-lint` branch were compared with its code
  and match, except the one on the Jmix version of the property filter operations.
