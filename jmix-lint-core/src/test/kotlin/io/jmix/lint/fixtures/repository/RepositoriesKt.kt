package io.jmix.lint.fixtures.repository

import io.jmix.core.repository.JmixDataRepository
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import java.util.UUID

internal interface RepoOrderRepositoryKt : JmixDataRepository<RepoOrder, Long> { // expect: JmixRepositoryIdType
    fun findByNumber(number: String): Page<RepoOrder> // expect: JmixRepositoryPageableParameterMissing

    fun findByStatus(status: String, pageable: Pageable): Page<RepoOrder>
}

internal interface RightRepositoryKt : JmixDataRepository<RepoOrder, UUID>
