# Studio inspections: candidates for Jmix Lint

Which Jmix Studio inspections can run in jmix-lint, and what it takes to port each one.

Source: the inspection registrations in the Studio repo (`jmix-studio.xml`, `jmix-flowui.xml` and
`jmix-bpm.xml`, branch `master` at `84702fc4e2`, 2026-11-04). Studio has 93 inspections there:

- 60 are implemented: the 9 entity rules of the first batch, 16 of the second, 12 data model rules
  of the third, 6 application code, role and report rules of the fourth, 3 fetch plan and
  localization rules of the fifth, 3 Flow UI view rules of the sixth, 3 rules about method bodies
  and lambdas of the seventh, and 8 of the eighth, which compare the module with its compile
  classpath: 7 new rules and the unique report code, the last part of `JmixDesignTimeReports` (see
  [DESIGN.md](DESIGN.md), "Rules");
- 7 are candidates, listed below by area. Three of them, `JmixFlowViewController`,
  `JmixFlowViewDescriptor` and `JmixInvalidEventHandler`, are partly implemented;
- 26 are not candidates (see the end of this document).

## How to read the tables

- **ID** is the Studio short name. jmix-lint uses it as the rule ID.
- **Migration** starts with the effort and the inputs the rule needs.
- Where Studio reports at `ERROR` level, the table says so. jmix-lint still ships every new rule as
  `WARNING` first (DESIGN.md, "Running with `check`").

Effort:

- **Easy**: annotations and signatures of a few classes, a simple instruction pattern (a call, a
  `new`), or one XML or `.properties` file. Studio's logic can be copied as is.
- **Medium**: joins several inputs (classes with XML, resources or application properties), follows
  a lambda, or replicates a piece of Jmix or Studio logic (column naming, database limits, fetch plan
  contents).
- **Hard**: needs Studio's component library (which XML element is which class, its events and
  extension points), or data flow through method bodies.

Inputs:

- **bytecode**: class, field and method signatures and annotations (`ProjectClasses`);
- **instructions**: method bodies (Javassist `CodeIterator`, `Analyzer` for operand types);
- **XML**: view descriptors, `fetch-plans.xml` and `menu.xml` in the resource dirs;
- **properties**: message bundles and `application.properties`;
- **source**: the source text, through `SourceLocator`;
- **project-wide**: the check compares several modules. Like Studio, which searches a file's resolve
  scope, such a rule compares the module with its compile classpath: the modules of the build it
  depends on, add-ons and libraries (DESIGN.md, "Multi-module builds").

## Data model

Implemented, including `JmixUniqueEntityName`, `JmixUniqueTableName`, `JmixReplaceEntityInSameProject`
and `JmixUnknownPropertyDatatype`, which compare the module's entities with those of its compile
classpath.

## Security roles

Implemented, including `JmixDesignTimeRoleDuplicatedCode`, `JmixDesignTimeRoleDuplicatedName` and
`JmixDesignTimeRoleAbsentScreenInspection`, which compare the module's roles with the roles, views and
menus of its compile classpath.

## Reports

Implemented: `JmixDesignTimeReports`, the unique report code included.

## Localization

Implemented: `JmixDataModelLocalizedMessageMissing`. Its class-level twin
`JmixDataModelAttributesLocalizationMissing` isn't a candidate (see the end of this document).

## Fetch plans

Shared fetch plans live in fetch plan config files (`fetch-plans.xml`, set by
`jmix.core.fetch-plans-config`). The four plain fetch plan config checks, `JmixFetchPlanEntityReference`
and `JmixUnnecessaryFetchPlanProperty` are implemented.

| Name | ID | Description | Migration |
|---|---|---|---|
| Attribute is not included into the fetch plan | `JmixAttributeNotExistsInFetchPlan` | UI component shows an attribute that its container's fetch plan doesn't load. | **Hard** · XML, bytecode. Needs to know which component attributes bind entity properties (Studio's component library) plus fetch plan resolution. Valuable but costly. |

## Views (Flow UI)

Implemented: `JmixProvidedAttributeForFragmentInspection`, `JmixPropertyFilterOperation`,
`JmixUiControllerClassAnnotations`, `JmixTooManyComponentRenderersInGrid` and
`JmixDataLoadInGridColumnRenderer`.

| Name | ID | Description | Migration |
|---|---|---|---|
| View descriptor semantics | `JmixFlowViewDescriptor` | Semantic errors the XSD can't express: misplaced components, conflicting attributes, broken data references, duplicate ids and property names, component-specific rules. | **Partly implemented**: everything that needs plain XML only (see DESIGN.md, "Rules"). Left: `dataStore` is **Medium** (needs the data stores of the application properties); icons are **Medium** (needs the icon sets of Vaadin and Jmix); number attributes, the data binding of form fields and the structure checks (sub-tags a component allows) are **Hard**: they need Studio's component metadata. |
| View controller semantics | `JmixFlowViewController` | Duplicated `@Route` value; fragment controller type that doesn't match the descriptor's content. | **Partly implemented**: duplicated routes in the module and its compile classpath. Left: the fragment type, which is **Hard**: it maps the root XML element to a component class. |
| Invalid event handler | `JmixInvalidEventHandler` | `@Subscribe` method with a wrong signature, an unknown target, or a target in a lazy tab. | **Partly implemented**: everything but the event type the target expects, which is **Hard**: it comes from Studio's component library. |
| Screen controller injects | `JmixScreenControllerInjects` | Injected field whose type doesn't match the descriptor element, missing component, component in a lazy tab. | **Hard** · bytecode, XML. Needs the XML element to class mapping from Studio's component library. |
| Injected component without type parameter | `JmixInjectedComponentGenerics` | Raw type for an injected generic component (Java only). | **Hard** · bytecode, XML. Raw types are visible in bytecode, but the expected type comes from Studio's component library. |
| Invalid installed delegate | `JmixInvalidInstalledDelegate` | `@Install` method whose signature doesn't match the extension point. | **Hard** · bytecode, XML. Needs the extension point signatures of each component and subject. |

## Shared infrastructure

Most candidates need one of these, so each is worth building once:

1. **Instruction scanning** (done, as `ClassInfo.instructions`): calls with dropped results, `new`,
   field stores, lambdas created with `invokedynamic`, where the receiver and arguments of a call come
   from (`FrameAnalyzer`), and the instructions of a method with its lambdas and anonymous classes
   (`bodyInstructions`).
2. **Resource model** (done, as `ProjectResources`): XML and `.properties` files with line numbers,
   menu and fetch plan configs, message bundles, and Flow UI view and fragment descriptors recognized
   by their root element (`ViewDescriptors`) and joined with their controllers (`ViewControllers`),
   without a model of their components.
3. **Application properties**: `jmix.core.available-locales`, `jmix.core.fetch-plans-config`, menu
   config, datasource URLs.
4. **Classpath index** (done, as `ClasspathIndex`): the annotated classes of the compile classpath
   (entities, `@DatatypeDef`, roles, reports, views, routes, application classes) and its class
   hierarchy, with the entries that are other modules of the build.
5. **Project-wide checks** (done, per module): a rule compares the module with its compile
   classpath, as Studio compares a file with its resolve scope. A combined report at the root
   isn't built (DESIGN.md, "Multi-module builds").
6. **Component library**: Studio's XML element to class mapping with events and extension points.
   Only the **Hard** rules need it; out of scope for now.

## Not candidates

| Reason | IDs |
|---|---|
| Classic UI only (Jmix 1.x): they check Classic screen descriptors, extended screens, composite components or Classic `@Install`. Some have Flow counterparts inside `JmixFlowViewDescriptor`. | `JmixWindowLayout`, `JmixUnnecessaryFetchPlanAttributeInDataContainer`, `JmixPropertyPaths`, `JmixGridLayout`, `JmixForm`, `JmixAssembleBaseScreen`, `JmixTagNameExtendedScreens`, `JmixLocationExtendedScreens`, `JmixDuplicatePropertyExtendedScreens`, `JmixExtIndex`, `JmixDataStoreAttribute`, `JmixDataContainerSemantics`, `JmixConflictingSizes`, `JmixIncorrectHierarchyPropertyType`, `JmixJavaIdentifier`, `JmixCompositeComponent`, `JmixActionTrackSelection`, `JmixUniqueActionId`, `JmixUniquePropertyName`, `JmixInstalledMethodsClashed` |
| Checks Spring MVC controllers despite its name; needs its own review before porting. | `UnhandledControllerExceptionInspection` |
| BPM add-on: BPMN process files are out of scope. | `BeanMethodParamsFix` |
| Generic Java style, not specific to Jmix: Jmix Lint checks Jmix defects only. Off by default in Studio, except the last. | `JmixRuntimeException`, `JmixUsingLogger`, `JmixLogExceptionLosesStacktrace` |
| Reports the messages of `JmixDataModelLocalizedMessageMissing` again, once per class, for Studio's bulk quick fix. | `JmixDataModelAttributesLocalizationMissing` |
