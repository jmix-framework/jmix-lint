package io.jmix.lint.fixtures.redundant

import io.jmix.core.entity.annotation.JmixId
import io.jmix.core.metamodel.annotation.JmixEntity
import io.jmix.core.metamodel.annotation.JmixProperty

@JmixEntity
open class RedundantDtoKt {
    @JmixId
    var id: String? = null

    @JmixProperty
    var name: String? = null // expect: JmixRedundantAnnotation

    @JmixProperty(mandatory = true)
    var code: String? = null
}
