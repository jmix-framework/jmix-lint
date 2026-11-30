# Studio inspections: candidates for Jmix Lint

Which Jmix Studio inspections can run in jmix-lint, and what it takes to port each one.

Source: the inspection registrations in the Studio repo (`jmix-studio.xml`, `jmix-flowui.xml` and
`jmix-bpm.xml`, branch `master` at `84702fc4e2`, 2026-11-04). Studio has 93 inspections there:

- 52 are implemented: the 9 entity rules of the first batch, 16 of the second, 12 data model rules
  of the third, 6 application code, role and report rules of the fourth, 3 fetch plan and
  localization rules of the fifth, 3 Flow UI view rules of the sixth, and 3 rules about method bodies
  and lambdas of the seventh (see [DESIGN.md](DESIGN.md), "Rules");
- 15 are candidates, listed below by area. Four of them, `JmixFlowViewController`,
  `JmixFlowViewDescriptor`, `JmixInvalidEventHandler` and `JmixDesignTimeReports`, are partly
  implemented;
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
- **project-wide**: the full check compares several modules. Until the root report from DESIGN.md
  ("Multi-module builds") exists, such a rule checks a module against itself and its compile
  classpath.

## Data model

The rest of this area is implemented. What remains needs the entities of the whole project and its
libraries (see DESIGN.md, "Remaining data model inspections").

| Name | ID | Description | Migration |
|---|---|---|---|
| Entity name not unique | `JmixUniqueEntityName` | Entity name (`@JmixEntity(name)` or `@Entity(name)`) already used by another entity. | **Medium** · bytecode, project-wide. Studio compares every entity in the module's scope, jars included: entities of other modules and add-ons are on the compile classpath, but finding them needs a classpath scan; the `persistence.xml` in add-on jars lists JPA entities only. |
| Entity table name not unique | `JmixUniqueTableName` | `@Table` name already used by another entity of the same data store. | **Medium** · bytecode, project-wide. Same as `JmixUniqueEntityName`, grouped by `@Store`; Studio compares the project's entities. |
| Misuse of the @ReplaceEntity annotation | `JmixReplaceEntityInSameProject` | `@ReplaceEntity` pointing at an entity of the same project; it is meant for add-on entities. | **Medium** · bytecode. The plugin must tell the rule which classpath entries are modules of the project; Gradle knows them as project dependencies. |
| Unknown datatype in @PropertyDatatype | `JmixUnknownPropertyDatatype` | `@PropertyDatatype` value that isn't the id of any `@DatatypeDef` in the project or its libraries. | **Medium** · bytecode, classpath. Needs the `@DatatypeDef` ids from jars: a scan, or the jmix-core datatypes plus the project's own. Studio level: `ERROR`. |

## Security roles

Design-time resource roles are interfaces with policy annotations, so everything these rules need is
in bytecode. The checks within one role are implemented; what remains compares roles or views across
the project.

| Name | ID | Description | Migration |
|---|---|---|---|
| Duplicated resource role code | `JmixDesignTimeRoleDuplicatedCode` | Two roles with the same code. | **Easy** · bytecode, project-wide. Studio level: `ERROR`. |
| Duplicated resource role name | `JmixDesignTimeRoleDuplicatedName` | Two roles with the same name. | **Easy** · bytecode, project-wide. |
| Role policy refers to a missing view | `JmixDesignTimeRoleAbsentScreenInspection` | `@ViewPolicy` or `@MenuPolicy` naming a view that doesn't exist. | **Medium** · bytecode, XML. View ids from `@ViewController` in project and add-on classes, menu ids from `menu.xml`. |

## Reports

| Name | ID | Description | Migration |
|---|---|---|---|
| Invalid report definition | `JmixDesignTimeReports` | Checks `@ReportDef` classes: report code, bands, streaming bands, templates, input parameters and delegate methods. | **Partly implemented**: everything but the duplicated report code, which is **Medium** · bytecode, project-wide: Studio compares every report class of the project. |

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
| View controller semantics | `JmixFlowViewController` | Duplicated `@Route` value; fragment controller type that doesn't match the descriptor's content. | **Partly implemented**: duplicated routes within the module. Left: routes of other modules and add-ons (project-wide, classpath index) and the fragment type, which is **Hard**: it maps the root XML element to a component class. |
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
4. **Classpath index**: annotated classes in dependencies (entities, `@DatatypeDef`,
   `@ViewController`), cached per jar.
5. **Project-wide checks**: the root report planned in DESIGN.md ("Multi-module builds").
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
