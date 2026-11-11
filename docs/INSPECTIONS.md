# Studio inspections: candidates for Jmix Lint

Which Jmix Studio inspections can run in jmix-lint, and what it takes to port each one.

Source: the inspection registrations in the Studio repo (`jmix-studio.xml`, `jmix-flowui.xml`,
`jmix-bpm.xml`, branch `master` at `84702fc4e2`, 2026-11-04). Studio has 93 inspections:

- 9 are implemented: `JmixEntityIdMissing`, `JmixInstanceName`, `JmixFetchEntityAttribute`,
  `JmixDuplicatedVersionAnnotation`, `JmixMandatoryAttributeUnlinkPolicy`,
  `JmixEntityFieldWithoutAnnotation`, `JmixManualEqualsHashcodeListener`, `JmixDeclaringEnumClass`,
  `JmixMappedSuperclassEntityWithoutInheritors` (see [DESIGN.md](DESIGN.md), "Rules");
- 63 are candidates, listed below by area;
- 21 are not candidates (see the end of this document).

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
- **XML**: view descriptors, `fetch-plans.xml`, `menu.xml` and BPMN files in the resource dirs;
- **properties**: message bundles and `application.properties`;
- **source**: the source text, through `SourceLocator`;
- **project-wide**: the full check compares several modules. Until the root report from DESIGN.md
  ("Multi-module builds") exists, such a rule checks a module against itself and its compile
  classpath.

## Data model

| Name | ID | Description | Migration |
|---|---|---|---|
| Entity name not unique | `JmixUniqueEntityName` | Entity name (`@JmixEntity(name)` or the class name) already used by another entity. | **Medium** · bytecode, project-wide. Names come from annotations. Entities of other modules and add-ons are on the compile classpath, but finding them needs a classpath scan; the `persistence.xml` in add-on jars lists JPA entities only. |
| Entity table name not unique | `JmixUniqueTableName` | `@Table` name already used by another entity of the same data store. | **Medium** · bytecode, project-wide. Same as `JmixUniqueEntityName`, grouped by `@Store`. |
| Reserved word used as entity or table name | `JmixReservedEntityAnnotationName` | SQL reserved word as a `@Table` name, JPQL reserved word as an `@Entity` name. | **Easy** · bytecode. Copy Studio's word lists. |
| Redundant @JmixProperty annotation | `JmixRedundantAnnotation` | `@JmixProperty` on a non-mandatory field of a DTO entity that doesn't use `annotatedPropertiesOnly`. | **Easy** · bytecode. Copy Studio's rule for mandatory attributes. |
| Misuse of the @ReplaceEntity annotation | `JmixReplaceEntityInSameProject` | `@ReplaceEntity` pointing at an entity of the same project; it is meant for add-on entities. | **Medium** · bytecode. The plugin must tell the rule which classpath entries are modules of the project; Gradle knows them as project dependencies. |
| Instance name cyclic references | `JmixInstanceNameCyclicReferences` | Instance names of entities that reference each other in a cycle. | **Medium** · bytecode. Follow `@InstanceName` fields and the `@DependsOnProperties` of instance name methods through reference attributes. Studio derives this from its fetch plan model. |
| Attribute clashes with a parent class attribute | `ClashingAttributeInspection` | Attribute name repeated from a parent entity or `@MappedSuperclass`. | **Medium** · bytecode. Field names over the superclass chain are easy; matching Studio's attribute model (traits, system attributes) is the work. |
| Duplicated entity column name and discriminator column name | `JmixEntityColumnName` | Two attributes, or an attribute and the discriminator, mapped to the same column. | **Medium** · bytecode. Needs Jmix's default column naming for attributes without `@Column(name)`, inherited ones included. |
| Index column marked both unique and non-unique | `JmixEntityUniqueColumnIndex` | Indexes on the same column disagree on `unique`. | **Easy** · bytecode. Reads `@Table(indexes)` only. |
| Index points to a non-existent column | `JmixIndexOfMissingColumn` | `@Index(columnList)` names a column the entity doesn't have. | **Medium** · bytecode. Same column naming as `JmixEntityColumnName`. |
| Table name is too long | `JmixTableNameLength` | Table name longer than the database allows. | **Medium** · bytecode, properties. The limit depends on the data store's database: detect it from the datasource URL in `application.properties`, or take it from a setting. |
| Index name is too long | `JmixIndexNameLength` | Index name longer than the database allows. | **Medium** · bytecode, properties. Same as `JmixTableNameLength`. |
| ToMany collection field initialization | `JmixToManyCollectionInitialization` | `@OneToMany` or `@ManyToMany` field initialized with an eager collection instead of `NotInstantiatedList` / `NotInstantiatedSet`. | **Medium** · instructions. Field initializers compile into constructors: look for a new `ArrayList` (and similar) stored into a to-many field, in Java and Kotlin. |
| Unknown datatype in @PropertyDatatype | `JmixUnknownPropertyDatatype` | `@PropertyDatatype` value that isn't the id of any `@DatatypeDef` in the project or its libraries. | **Medium** · bytecode, classpath. Needs the `@DatatypeDef` ids from jars: a scan, or the jmix-core datatypes plus the project's own. Studio level: `ERROR`. |
| Lombok @Data on a Jmix entity | `LombokDataInspection` | `@lombok.Data` on an entity, which generates field-based `equals()` / `hashCode()`. | **Easy** · source. Lombok annotations aren't kept in bytecode, so match the annotation in the entity's source. On Jmix 3.0 the generated methods are in the raw classes and may already trigger `JmixManualEqualsHashcodeListener` (not checked). |
| Lombok @EqualsAndHashCode on a Jmix entity | `LombokEqualsAndHashCodeInspection` | `@lombok.EqualsAndHashCode` on an entity. | **Easy** · source. Same as `LombokDataInspection`. |

## Application code

| Name | ID | Description | Migration |
|---|---|---|---|
| Unused DataManager.save() result | `JmixUnusedSaveResult` | `DataManager.save()` result discarded; `saveWithoutReload()` avoids the reload. | **Easy** · instructions. A `save` call followed by `pop`. A lambda that returns the result compiles to a return, so it isn't reported. |
| Persistent entity creation | `JmixIncorrectCreateEntity` | Entity created with its constructor instead of `DataManager` or `Metadata`. | **Easy** · instructions. `new` of a class annotated `@JmixEntity`, except `KeyValueEntity`. |
| Manual assignment to injected field | `JmixReassignmentInjectVariable` | Assignment to a field the container injects. | **Easy** · instructions. `putfield` to an injected field; copy Studio's rule for what counts as injected (`SpringUtils.isInjected`). |
| Invalid event listener | `JmixInvalidEventListener` | `@EventListener` or `@TransactionalEventListener` method declared `final` (the Kotlin default). | **Easy** · bytecode. The final flag in bytecode is exact, also after Kotlin's all-open plugin. |
| Data load in row-level predicate policy | `JmixDataLoadInRowLevelPredicate` | Data loading inside a `@PredicateRowLevelPolicy` method, which runs for every row. | **Medium** · instructions. The predicate is a lambda: follow `invokedynamic` to the lambda method and look for `DataManager` or repository loads there. Lambdas are where ASM may be easier than Javassist (DESIGN.md, "Bytecode library"). |
| Missing Pageable parameter in a query returning Page | `JmixRepositoryPageableParameterMissing` | Jmix data repository method returning `Page` without a `Pageable` parameter. | **Easy** · bytecode. Method signatures of repository interfaces. |
| Data repository ID type does not match entity ID type | `JmixRepositoryIdType` | Repository ID type argument differs from the type of the entity's ID attribute. | **Easy** · bytecode. Generic signature of `JmixDataRepository<E, ID>` and the entity's ID field. |
| Usage of Jmix @Internal elements | `JmixInternalElementUsage` | Application code uses Jmix API marked `@Internal`. | **Medium** · bytecode, classpath. The annotation has runtime retention, so library classes carry it. Check the types in supertypes, annotations, fields, method signatures and local variables (local variable table) of project classes. |
| Usage of Jmix @Experimental elements | `JmixExperimentalElementUsage` | Application code uses Jmix API marked `@Experimental`. | **Medium** · bytecode, classpath. Same rule as `JmixInternalElementUsage` with another annotation. |
| RuntimeException created without a message | `JmixRuntimeException` | `new RuntimeException()` with no message, or with a cause only. | **Easy** · instructions. Off by default in Studio; generic Java style, low priority. |
| Using org.slf4j.Logger | `JmixUsingLogger` | `System.out` / `System.err` printing or `printStackTrace()` instead of a logger. | **Easy** · instructions. Off by default in Studio; generic Java style, low priority. |
| Apache Commons Logging call loses the exception stack trace | `JmixLogExceptionLosesStacktrace` | Exception passed as the message of a Commons Logging call. | **Medium** · instructions. Needs operand types on the stack (Javassist `Analyzer`). Commons Logging is rare in Jmix 2.x and later code, so low priority. |

## Security roles

Design-time resource roles are interfaces with policy annotations, so everything these rules need is
in bytecode.

| Name | ID | Description | Migration |
|---|---|---|---|
| Duplicated resource role code | `JmixDesignTimeRoleDuplicatedCode` | Two roles with the same code. | **Easy** · bytecode, project-wide. Studio level: `ERROR`. |
| Duplicated resource role name | `JmixDesignTimeRoleDuplicatedName` | Two roles with the same name. | **Easy** · bytecode, project-wide. |
| Role policy refers to a missing view | `JmixDesignTimeRoleAbsentScreenInspection` | `@ViewPolicy` or `@MenuPolicy` naming a view that doesn't exist. | **Medium** · bytecode, XML. View ids from `@ViewController` in project and add-on classes, menu ids from `menu.xml`. |
| Invalid entity attribute policy in a resource role | `JmixDesignTimeRoleEntityAttributePolicy` | Attribute policy for an attribute the entity doesn't have, or granting more than the entity policy. | **Medium** · bytecode. Attributes from the class model; copy Studio's access level comparison. |
| Invalid view policy in a resource role | `JmixDesignTimeRoleScreenPolicy` | `@MenuPolicy` without a matching `@ViewPolicy`; duplicated or contradicting view policies. | **Medium** · bytecode, XML (menu ids). |
| Excess permission | `JmixDesignTimeRoleExcessPermission` | Permission already granted elsewhere in the same role, for example by a wildcard. | **Medium** · bytecode. Copy Studio's coverage logic. |

## Reports

| Name | ID | Description | Migration |
|---|---|---|---|
| Invalid report definition | `JmixDesignTimeReports` | Checks `@ReportDef` classes: report code, bands, streaming bands, templates, input parameters and delegate methods. | **Medium** · bytecode, project-wide for duplicated report codes. About 20 checks, all on annotations and method signatures: large but mechanical. |

## Localization

| Name | ID | Description | Migration |
|---|---|---|---|
| Localized message not found | `JmixDataModelLocalizedMessageMissing` | Entity, enum or attribute without a localized message. | **Medium** · bytecode, properties. Classes and attributes from bytecode, keys from the module's message bundles. Useful for agents: new entities often come without messages. |
| Multiple attribute localized messages not found | `JmixDataModelAttributesLocalizationMissing` | Class with two or more attributes missing messages, reported once per class. | **Medium** · bytecode, properties. Same data as `JmixDataModelLocalizedMessageMissing`. Studio has it for a bulk quick fix; in a linter it mostly duplicates that rule, so port one of the two. |
| Missing message bundle file | `MissingMessagePropertyFileInspection` | Module without a `messages_xx.properties` file for a locale in `jmix.core.available-locales`. | **Easy** · properties. Read the locales from `application.properties` (or `.yml`) and list the bundle files. |
| Duplicate message key in message bundles | `DuplicateMessageKeyInspection` | Same key in two message bundles of the same locale in a module. | **Easy** · properties. |

## Fetch plans

Shared fetch plans live in fetch plan config files (`fetch-plans.xml`, set by
`jmix.core.fetch-plans-config`). Studio checks them and Classic UI descriptors; only the last two
rules also check Flow view descriptors.

| Name | ID | Description | Migration |
|---|---|---|---|
| Required "class" attribute of the fetch plan | `JmixFetchPlanClassAttribute` | `fetchPlan` without a `class` attribute. | **Easy** · XML. |
| Required "name" attribute of the fetch plan inside fetch plan config | `JmixFetchPlanNameAttribute` | `fetchPlan` without a `name` attribute in a fetch plan config. | **Easy** · XML. |
| Duplicate fetch plan property | `JmixDuplicateFetchPlanProperty` | Property declared twice in one fetch plan. | **Easy** · XML. |
| Fetch plan name already exist for entity | `JmixDuplicateFetchPlanName` | Same fetch plan name for the same entity in another fetch plan config. | **Easy** · XML, across the module's config files. |
| Fetch plan property does not point to entity | `JmixFetchPlanEntityReference` | Property with nested properties or a `fetchPlan` attribute that isn't a reference. | **Medium** · XML, bytecode. Resolve property types through the entity classes. |
| Unnecessary fetch plan property | `JmixUnnecessaryFetchPlanProperty` | Property already included by the extended fetch plan (`_base`, `_instance_name`, ...). | **Medium** · XML, bytecode. Replicate the contents of Jmix's built-in fetch plans and `extends`. Also covers Flow view descriptors. |
| Attribute is not included into the fetch plan | `JmixAttributeNotExistsInFetchPlan` | UI component shows an attribute that its container's fetch plan doesn't load. | **Hard** · XML, bytecode. Needs to know which component attributes bind entity properties (Studio's component library) plus fetch plan resolution. Valuable but costly. |

## Menu

| Name | ID | Description | Migration |
|---|---|---|---|
| Duplicated menu item | `JmixDuplicatedMenuItem` | Same item twice in `menu.xml`. | **Easy** · XML. Studio level: `ERROR`. |
| Menu item icon | `JmixMenuItemIcon` | `icon` element without exactly one child, or with an empty icon attribute. | **Easy** · XML. Studio level: `ERROR`. |

## Views (Flow UI)

| Name | ID | Description | Migration |
|---|---|---|---|
| View descriptor semantics | `JmixFlowViewDescriptor` | Semantic errors the XSD can't express: misplaced components, conflicting attributes, broken data references, duplicate ids and property names, component-specific rules. | **Hard** as a whole, **Easy** to **Medium** in parts. Structure checks need Studio's component metadata. Duplicate ids and property names, id naming, `dataStore`, loaders and queries are plain XML (plus entity classes) and can be ported first. |
| View controller semantics | `JmixFlowViewController` | Duplicated `@Route` value; fragment controller type that doesn't match the descriptor's content. | **Easy** for duplicated routes (bytecode, project-wide). **Hard** for the fragment type: it maps the root XML element to a component class. |
| Non-constant CSS class field in @ThemeUtilityClasses | `JmixFlowThemeUtilityClasses` | Non-constant `String` field in a `@ThemeUtilityClasses` class. | **Easy** · bytecode. |
| Incorrect "provided" attribute of data containers and loaders | `JmixProvidedAttributeForFragmentInspection` | `provided` on a data container or loader outside a fragment descriptor. | **Easy** · XML. Covers Flow and Classic fragments. |
| Non-appropriate operation type for the property | `JmixPropertyFilterOperation` | `propertyFilter` operation that doesn't fit the property type. | **Medium** · XML, bytecode. Property type through the container's entity class; copy Studio's operation table. |
| UI Controller class annotations problems | `JmixUiControllerClassAnnotations` | `@EditedEntityContainer` or `@LookupComponent` naming a missing id, or used outside a UI controller. | **Medium** · bytecode, XML. Find the descriptor from `@ViewDescriptor` and check the ids. |
| @Transactional in a view or fragment | `TransactionalAnnotationUsageInspection` | `@Transactional` in a view or fragment controller, where it has no effect. | **Easy** · bytecode. Controllers found by superclass (`View`, `Fragment`). |
| Manually created UI component | `JmixIncorrectCreateGuiComponent` | Jmix UI component created with its constructor instead of `UiComponents.create()`. | **Easy** · instructions. `new` of an `io.jmix.*` class that extends Vaadin's `Component`. |
| Too many ComponentRenderers in grid | `JmixTooManyComponentRenderersInGrid` | Grid with more than 3 `ComponentRenderer`s. | **Medium** · bytecode, instructions. `@Supply` renderer methods are easy to count; `addComponentColumn` calls need the grid field each call is made on. |
| Invalid event handler | `JmixInvalidEventHandler` | `@Subscribe` method with a wrong signature, an unknown target, or a target in a lazy tab. | **Medium** for target checks (bytecode, XML ids). **Hard** for the expected event type, which comes from Studio's component library. |
| Screen controller injects | `JmixScreenControllerInjects` | Injected field whose type doesn't match the descriptor element, missing component, component in a lazy tab. | **Hard** · bytecode, XML. Needs the XML element to class mapping from Studio's component library. |
| Injected component without type parameter | `JmixInjectedComponentGenerics` | Raw type for an injected generic component (Java only). | **Hard** · bytecode, XML. Raw types are visible in bytecode, but the expected type comes from Studio's component library. |
| Invalid installed delegate | `JmixInvalidInstalledDelegate` | `@Install` method whose signature doesn't match the extension point. | **Hard** · bytecode, XML. Needs the extension point signatures of each component and subject. |
| Data loading in grid column renderer | `JmixDataLoadInGridColumnRenderer` | `DataManager` or repository loads inside a grid column renderer. | **Hard** · instructions. Renderers are lambdas: needs `invokedynamic` tracing and recognising that the lambda is a renderer. |

## BPM

| Name | ID | Description | Migration |
|---|---|---|---|
| Bean has incorrect method params | `BeanMethodParamsFix` | BPMN service task whose `springBean` parameters don't match the bean method. | **Medium** · XML, bytecode. Parse the BPMN files in the resources, resolve the bean name to a class (`@Component` / `@Service` value or class name). Parameter names need `-parameters` (set by Spring Boot's Gradle plugin) or debug info. |

## Shared infrastructure

Most candidates need one of these, so each is worth building once:

1. **Instruction scanning**: a helper over Javassist's `CodeIterator` for calls, `new`, `putfield` and
   discarded results, plus lambda targets of `invokedynamic`.
2. **Resource model**: find view descriptors, fetch plan configs, `menu.xml`, BPMN files and message
   bundles in the resource dirs, and parse XML with line numbers.
3. **Application properties**: `jmix.core.available-locales`, `jmix.core.fetch-plans-config`, menu
   config, datasource URLs.
4. **Classpath index**: annotated classes in dependencies (entities, `@DatatypeDef`,
   `@ViewController`), cached per jar.
5. **Project-wide checks**: the root report planned in DESIGN.md ("Multi-module builds").
6. **Component library**: Studio's XML element to class mapping with events and extension points.
   Only the **Hard** rules need it; out of scope for now.

## Suggested next batch

Easy rules that need no new infrastructure beyond instruction scanning and XML parsing:

- application code: `JmixUnusedSaveResult`, `JmixIncorrectCreateEntity`, `JmixRepositoryIdType`,
  `JmixRepositoryPageableParameterMissing`, `JmixInvalidEventListener`;
- views: `TransactionalAnnotationUsageInspection`, `JmixIncorrectCreateGuiComponent`,
  `JmixFlowThemeUtilityClasses`, duplicated routes from `JmixFlowViewController`;
- XML and properties: `JmixDuplicatedMenuItem`, `JmixMenuItemIcon`, the four plain fetch plan checks,
  `DuplicateMessageKeyInspection`, `MissingMessagePropertyFileInspection`.

Then `JmixDataModelLocalizedMessageMissing`, the first rule that joins classes with resources.

## Not candidates

| Reason | IDs |
|---|---|
| Classic UI only (Jmix 1.x): they check Classic screen descriptors, extended screens, composite components or Classic `@Install`. Some have Flow counterparts inside `JmixFlowViewDescriptor`. | `JmixWindowLayout`, `JmixUnnecessaryFetchPlanAttributeInDataContainer`, `JmixPropertyPaths`, `JmixGridLayout`, `JmixForm`, `JmixAssembleBaseScreen`, `JmixTagNameExtendedScreens`, `JmixLocationExtendedScreens`, `JmixDuplicatePropertyExtendedScreens`, `JmixExtIndex`, `JmixDataStoreAttribute`, `JmixDataContainerSemantics`, `JmixConflictingSizes`, `JmixIncorrectHierarchyPropertyType`, `JmixJavaIdentifier`, `JmixCompositeComponent`, `JmixActionTrackSelection`, `JmixUniqueActionId`, `JmixUniquePropertyName`, `JmixInstalledMethodsClashed` |
| Checks Spring MVC controllers despite its name; needs its own review before porting. | `UnhandledControllerExceptionInspection` |
