/*
 * Copyright 2026 Haulmont.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.jmix.lint.core.rules

import io.jmix.lint.core.rules.RuleFixtures.assertMatchesExpectations
import io.jmix.lint.core.rules.entity.ClashingAttributeRule
import io.jmix.lint.core.rules.entity.EntityColumnNameRule
import io.jmix.lint.core.rules.entity.EntityUniqueColumnIndexRule
import io.jmix.lint.core.rules.entity.IndexNameLengthRule
import io.jmix.lint.core.rules.entity.IndexOfMissingColumnRule
import io.jmix.lint.core.rules.entity.InstanceNameCyclicReferencesRule
import io.jmix.lint.core.rules.entity.LombokDataRule
import io.jmix.lint.core.rules.entity.LombokEqualsAndHashCodeRule
import io.jmix.lint.core.rules.entity.RedundantAnnotationRule
import io.jmix.lint.core.rules.entity.ReservedEntityAnnotationNameRule
import io.jmix.lint.core.rules.entity.TableNameLengthRule
import io.jmix.lint.core.rules.entity.ToManyCollectionInitializationRule
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class DataModelRulesTest {

    @Test
    fun `reserved words as table and entity names`() {
        val messages = assertMatchesExpectations(ReservedEntityAnnotationNameRule(), "reserved").map { it.message }.toSet()

        assertEquals(
            setOf(
                "SQL reserved word \"ORDER\" cannot be used as a table name",
                "SQL reserved word \"user\" cannot be used as a table name",
                "SQL reserved word \"TABLE\" cannot be used as a table name",
                "JPQL reserved word \"Select\" cannot be used as an entity name",
                "JPQL reserved word \"Where\" cannot be used as an entity name",
            ),
            messages,
        )
    }

    @Test
    fun `redundant JmixProperty on a DTO entity`() {
        val messages = assertMatchesExpectations(RedundantAnnotationRule(), "redundant").map { it.message }.toSet()

        assertEquals(setOf("Field 'name' has redundant @JmixProperty annotation"), messages)
    }

    @Test
    fun `index column unique in the field and not unique in the index`() {
        val findings = assertMatchesExpectations(EntityUniqueColumnIndexRule(), "uniqueindex")

        assertEquals(setOf("Same index column marked as unique and not unique."), findings.map { it.message }.toSet())
    }

    @Test
    fun `Lombok annotations on Java entities`() {
        assertMatchesExpectations(LombokDataRule(), "lombok")
        assertMatchesExpectations(LombokEqualsAndHashCodeRule(), "lombok")
    }

    @Test
    fun `duplicated column names and the discriminator column`() {
        val messages = assertMatchesExpectations(EntityColumnNameRule(), "columnname").map { it.message }.toSet()

        assertEquals(
            setOf(
                "Attribute with the column name TITLE not unique for class io.jmix.lint.fixtures.columnname.Document",
                "Attribute with the column name TITLE not unique for class io.jmix.lint.fixtures.columnname.DocumentKt",
                "Attribute with the column name KIND equals discriminator column name for class io.jmix.lint.fixtures.columnname.Shape",
                "Discriminator column name equals one or more attribute with the column name KIND for class " +
                    "io.jmix.lint.fixtures.columnname.Shape",
                "Attribute with the column name DTYPE equals discriminator column name for class io.jmix.lint.fixtures.columnname.Vehicle",
            ),
            messages,
        )
    }

    @Test
    fun `names longer than the database of the data store accepts`() {
        val limits = mapOf("legacy" to 30, "archive" to 0)

        val tables = assertMatchesExpectations(TableNameLengthRule(), "namelength", dbNameLengths = limits)
        assertMatchesExpectations(IndexNameLengthRule(), "namelength", dbNameLengths = limits)
        val columns = assertMatchesExpectations(EntityColumnNameRule(), "namelength", dbNameLengths = limits)

        assertEquals(
            "The length of the table name is greater than the selected database identifiers length mode setting " +
                "(31 > 30, data store 'legacy')",
            tables.single { it.target == "$NAME_LENGTH.LegacyEntity" }.message,
        )
        assertEquals(
            "The length of the column name is greater than the selected database identifiers length mode setting " +
                "(64 > 63, data store 'main')",
            columns.single().message,
        )
        // Without settings every data store gets 63: legacy's 31 characters fit, archive's 70 don't
        assertEquals(
            setOf("$NAME_LENGTH.LongNamesOrder", "$NAME_LENGTH.LongNamesOrderKt", "$NAME_LENGTH.ArchiveEntity"),
            RuleFixtures.run(TableNameLengthRule(), "namelength").map { it.target }.toSet(),
        )
    }

    @Test
    fun `index of a column the entity doesn't have`() {
        val messages = assertMatchesExpectations(IndexOfMissingColumnRule(), "indexmissing").map { it.message }.toSet()

        assertEquals(
            setOf(
                "Index points to a non-existent column: MISSING_COLUMN",
                "Index points to a non-existent column: LAT",
                "Index points to a non-existent column: DTYPE",
                "Index points to a non-existent column: NO_SUCH_COLUMN",
                "Index points to a non-existent column: ABSENT_COLUMN",
                "Index points to a non-existent column: MISSING_KT",
                "Index points to a non-existent column: MACHINE_CODE",
                "Index points to a non-existent column: SERIAL_NUMBER",
                "Index points to a non-existent column: INVOICE_ID",
                "Index points to a non-existent column: TAGS",
                "Index points to a non-existent column: LABEL_VALUE",
                "Index points to a non-existent column: STAMPS",
                "Index points to a non-existent column: TAGS_KT",
            ),
            messages,
        )
    }

    @Test
    fun `instance names that form a cyclic fetch plan`() {
        val messages = assertMatchesExpectations(InstanceNameCyclicReferencesRule(), "instancecycle")
            .associate { it.target to it.message }

        val prefix = "Instance name attributes form cyclic _instance_name fetch plan: "
        assertEquals(prefix + "second", messages["io.jmix.lint.fixtures.instancecycle.FirstEntity"])
        assertEquals(prefix + "node", messages["io.jmix.lint.fixtures.instancecycle.Leaf"])
        assertEquals(prefix + "members", messages["io.jmix.lint.fixtures.instancecycle.Team"])
        assertEquals(prefix + "capital", messages["io.jmix.lint.fixtures.instancecycle.Country"])
    }

    @Test
    fun `to-many fields initialized with a collection`() {
        val findings = assertMatchesExpectations(ToManyCollectionInitializationRule(), "tomany")

        assertEquals(
            "ToMany field 'lines' is initialized with an eager collection; use a NotInstantiated collection",
            findings.first { it.target == "io.jmix.lint.fixtures.tomany.ToManyOrder#lines" }.message,
        )
    }

    @Test
    fun `attribute declared again in a child entity`() {
        val messages = assertMatchesExpectations(ClashingAttributeRule(), "clashing").associate { it.target to it.message }

        assertEquals(
            "Attribute 'name' conflicts with attribute with the same name in parent class 'BaseEntity'",
            messages["io.jmix.lint.fixtures.clashing.ChildEntity#name"],
        )
        assertEquals(
            "Attribute 'code' conflicts with attribute with the same name in parent class 'ChildEntity'",
            messages["io.jmix.lint.fixtures.clashing.GrandChildEntity#code"],
        )
    }

    private companion object {
        const val NAME_LENGTH = "io.jmix.lint.fixtures.namelength"
    }
}
