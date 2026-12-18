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
import io.jmix.lint.core.rules.code.ExperimentalElementUsageRule
import io.jmix.lint.core.rules.code.IncorrectCreateEntityRule
import io.jmix.lint.core.rules.code.InternalElementUsageRule
import io.jmix.lint.core.rules.code.InvalidEventListenerRule
import io.jmix.lint.core.rules.code.ReassignmentInjectVariableRule
import io.jmix.lint.core.rules.code.RepositoryIdTypeRule
import io.jmix.lint.core.rules.code.RepositoryPageableParameterMissingRule
import io.jmix.lint.core.rules.code.UnusedSaveResultRule
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

class CodeRulesTest {

    @Test
    fun `discarded DataManager save result`() {
        val findings = assertMatchesExpectations(UnusedSaveResultRule(), "savecall")

        assertEquals(
            "Result of DataManager.save() is not used; use saveWithoutReload() to avoid a redundant reload",
            findings.first().message,
        )
    }

    @Test
    fun `discarded save result is not reported when Jmix has no saveWithoutReload`(
        @TempDir currentJmixDir: Path,
        @TempDir oldJmixDir: Path,
    ) {
        val packages = listOf("io.jmix.core", "io.jmix.lint.fixtures.savecall")
        RuleFixtures.copyClasses(packages, currentJmixDir)
        // Jmix before 2.6
        RuleFixtures.copyClasses(packages, oldJmixDir, removedMethod = "saveWithoutReload")

        val reported = RuleFixtures.run(UnusedSaveResultRule(), "savecall", listOf(currentJmixDir))
        val reportedForOldJmix = RuleFixtures.run(UnusedSaveResultRule(), "savecall", listOf(oldJmixDir))

        assertEquals(RuleFixtures.run(UnusedSaveResultRule(), "savecall").size, reported.size)
        assertEquals(emptyList<Any>(), reportedForOldJmix)
    }

    @Test
    fun `usage of classes marked @Internal or @Experimental`() {
        // The fixtures are in an io.jmix package, which Studio leaves out as Jmix's own code
        val internal = assertMatchesExpectations(InternalElementUsageRule(frameworkPackage = "io.jmix.core"), "apiusage")
        val experimental = assertMatchesExpectations(ExperimentalElementUsageRule(frameworkPackage = "io.jmix.core"), "apiusage")

        assertEquals(
            "Usage of this element in the application code is not recommended. It's a part of internal API and " +
                "may be changed or removed in the future.",
            internal.first().message,
        )
        assertEquals(
            "This is a part of experimental API which may be changed or removed in the future. Use at your own risk.",
            experimental.first().message,
        )
        assertEquals(emptyList<Any>(), RuleFixtures.run(InternalElementUsageRule(), "apiusage"))
    }

    @Test
    fun `assignment to an injected field`() {
        val findings = assertMatchesExpectations(ReassignmentInjectVariableRule(), "inject")

        assertEquals(
            setOf("Assigning value to a field which is assumed to be injected by container"),
            findings.map { it.message }.toSet(),
        )
    }

    @Test
    fun `entity created with its constructor`() {
        val messages = assertMatchesExpectations(IncorrectCreateEntityRule(), "createentity").map { it.message }.toSet()

        assertEquals(
            setOf(
                "Entity is created by calling constructor. It is recommended to use DataManager#create(CreatedCustomer.class)",
                "Entity is created by calling constructor. It is recommended to use DataManager#create(CreatedDto.class)",
            ),
            messages,
        )
    }

    @Test
    fun `entity created in the copy() of a Kotlin data class`(@TempDir enhancedDir: Path) {
        RuleFixtures.enhance("io.jmix.lint.fixtures.dataclass.DataEntityKt", enhancedDir)

        assertEquals(emptyList<Any>(), RuleFixtures.run(IncorrectCreateEntityRule(), "dataclass"))
        assertEquals(emptyList<Any>(), RuleFixtures.run(IncorrectCreateEntityRule(), "dataclass", listOf(enhancedDir)))
    }

    @Test
    fun `repository ID type differs from the entity ID type`() {
        val messages = assertMatchesExpectations(RepositoryIdTypeRule(), "repository")
            .associate { it.target to it.message }

        assertEquals(
            "Repository ID type \"Long\" does not match ID attribute type of the \"RepoOrder\" entity (\"UUID\")",
            messages["io.jmix.lint.fixtures.repository.WrongIdRepository"],
        )
        assertEquals(
            "Repository ID type \"String\" does not match ID attribute type of the \"RepoOrder\" entity (\"UUID\")",
            messages["io.jmix.lint.fixtures.repository.ViaBaseRepository"],
        )
    }

    @Test
    fun `repository method returning Page without Pageable`() {
        assertMatchesExpectations(RepositoryPageableParameterMissingRule(), "repository")
    }

    @Test
    fun `final event listener`() {
        val messages = assertMatchesExpectations(InvalidEventListenerRule(), "eventlistener")
            .associate { it.target to it.message }

        assertEquals(
            "@TransactionalEventListener method should not be final to avoid runtime problems with injection",
            messages["io.jmix.lint.fixtures.eventlistener.Listeners#onCommit"],
        )
    }
}
