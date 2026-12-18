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

import io.jmix.lint.core.Severity
import io.jmix.lint.core.rules.RuleFixtures.assertMatchesExpectations
import io.jmix.lint.core.rules.entity.DeclaringEnumClassRule
import io.jmix.lint.core.rules.entity.DuplicatedVersionAnnotationRule
import io.jmix.lint.core.rules.entity.EntityFieldWithoutAnnotationRule
import io.jmix.lint.core.rules.entity.EntityIdMissingRule
import io.jmix.lint.core.rules.entity.FetchEntityAttributeRule
import io.jmix.lint.core.rules.entity.InstanceNameRule
import io.jmix.lint.core.rules.entity.MandatoryAttributeUnlinkPolicyRule
import io.jmix.lint.core.rules.entity.ManualEqualsHashCodeRule
import io.jmix.lint.core.rules.entity.MappedSuperclassWithoutInheritorsRule
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

class EntityRulesTest {

    @Test
    fun `entity without id`() {
        val findings = assertMatchesExpectations(EntityIdMissingRule(), "idmissing")

        assertEquals(
            setOf("io.jmix.lint.fixtures.idmissing.NoIdEntity", "io.jmix.lint.fixtures.idmissing.DtoWithoutId",
                "io.jmix.lint.fixtures.idmissing.NoIdEntityKt"),
            findings.map { it.target }.toSet(),
        )
        // EclipseLink can't start without the id of a JPA entity; a DTO entity works without one
        assertEquals(
            mapOf(
                "io.jmix.lint.fixtures.idmissing.NoIdEntity" to Severity.ERROR,
                "io.jmix.lint.fixtures.idmissing.DtoWithoutId" to Severity.WARNING,
                "io.jmix.lint.fixtures.idmissing.NoIdEntityKt" to Severity.ERROR,
            ),
            findings.associate { it.target to it.severity },
        )
    }

    @Test
    fun `entity without instance name`() {
        assertMatchesExpectations(InstanceNameRule(), "instancename")
    }

    @Test
    fun `unsupported fetch types`() {
        val messages = assertMatchesExpectations(FetchEntityAttributeRule(), "fetch")
            .associate { it.target to it.message }

        assertEquals(
            "Jmix framework doesn't support LAZY fetch type for datatype fields",
            messages["io.jmix.lint.fixtures.fetch.FetchOrder#note"],
        )
        assertEquals(
            "Implicit fetch type. Default fetch type for this relationship is 'EAGER'. " +
                "It is recommended to control entity graph fetching by using fetch plans",
            messages["io.jmix.lint.fixtures.fetch.FetchOrder#customer"],
        )
        assertEquals(
            "Jmix framework doesn't support EAGER fetch type for relations",
            messages["io.jmix.lint.fixtures.fetch.FetchOrder#customers"],
        )
    }

    @Test
    fun `duplicated version`() {
        assertMatchesExpectations(DuplicatedVersionAnnotationRule(), "version")
    }

    @Test
    fun `mandatory reference with UNLINK policy`() {
        val messages = assertMatchesExpectations(MandatoryAttributeUnlinkPolicyRule(), "unlink")
            .associate { it.target to it.message }

        assertEquals(
            "@ManyToOne(optional = false) is incompatible with @OnDelete(DeletePolicy.UNLINK): unlinking sets the " +
                "attribute to null and violates the not-null constraint of its column",
            messages["io.jmix.lint.fixtures.unlink.UnlinkOrder#customer"],
        )
        assertEquals(
            "@NotNull is incompatible with @OnDeleteInverse(DeletePolicy.UNLINK): unlinking sets the attribute to " +
                "null and violates the not-null constraint of its column",
            messages["io.jmix.lint.fixtures.unlink.UnlinkOrder#invoice"],
        )
        assertEquals(
            "@JoinColumn(nullable = false) is incompatible with @OnDelete(DeletePolicy.UNLINK): unlinking sets the " +
                "attribute to null and violates the not-null constraint of its column",
            messages["io.jmix.lint.fixtures.unlink.UnlinkLineKt#order"],
        )
    }

    @Test
    fun `entity field without JPA annotation`() {
        val messages = assertMatchesExpectations(EntityFieldWithoutAnnotationRule(), "fieldannotation")
            .map { it.message }

        assertEquals(true, "Field 'plain' has no JPA annotation" in messages)
    }

    @Test
    fun `manual equals and hashCode`() {
        assertMatchesExpectations(ManualEqualsHashCodeRule(), "equals")
    }

    @Test
    fun `equals and hashCode generated for a Kotlin data class`(@TempDir enhancedDir: Path) {
        RuleFixtures.enhance("io.jmix.lint.fixtures.dataclass.DataEntityKt", enhancedDir)

        assertEquals(emptyList<Any>(), RuleFixtures.run(ManualEqualsHashCodeRule(), "dataclass"))
        assertEquals(emptyList<Any>(), RuleFixtures.run(ManualEqualsHashCodeRule(), "dataclass", listOf(enhancedDir)))
    }

    @Test
    fun `enum attribute declared with the enum type`() {
        val messages = assertMatchesExpectations(DeclaringEnumClassRule(), "enumclass")
            .associate { it.target to it.message }

        assertEquals(
            "Persistent enum attributes inherited from EnumClass must be declared using identifier type (java.lang.String)",
            messages["io.jmix.lint.fixtures.enumclass.EnumOrder#status"],
        )
        assertEquals(
            "Persistent enum attributes inherited from EnumClass must be declared using identifier type (java.lang.Integer)",
            messages["io.jmix.lint.fixtures.enumclass.EnumTaskKt#priority"],
        )
    }

    @Test
    fun `ignores members added by entity enhancement`(@TempDir enhancedDir: Path) {
        RuleFixtures.enhance("io.jmix.lint.fixtures.enhanced.EnhancedEntity", enhancedDir)

        assertMatchesExpectations(ManualEqualsHashCodeRule(), "enhanced", classesDirs = listOf(enhancedDir))
        assertEquals(emptyList<Any>(), RuleFixtures.run(EntityFieldWithoutAnnotationRule(), "enhanced", listOf(enhancedDir)))
    }

    @Test
    fun `mapped superclass without inheritors`() {
        assertMatchesExpectations(MappedSuperclassWithoutInheritorsRule(), "mappedsuper")
    }
}
