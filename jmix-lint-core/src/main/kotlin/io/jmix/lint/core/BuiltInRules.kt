package io.jmix.lint.core

import io.jmix.lint.core.rules.entity.DeclaringEnumClassRule
import io.jmix.lint.core.rules.entity.DuplicatedVersionAnnotationRule
import io.jmix.lint.core.rules.entity.EntityFieldWithoutAnnotationRule
import io.jmix.lint.core.rules.entity.EntityIdMissingRule
import io.jmix.lint.core.rules.entity.FetchEntityAttributeRule
import io.jmix.lint.core.rules.entity.InstanceNameRule
import io.jmix.lint.core.rules.entity.MandatoryAttributeUnlinkPolicyRule
import io.jmix.lint.core.rules.entity.ManualEqualsHashCodeRule
import io.jmix.lint.core.rules.entity.MappedSuperclassWithoutInheritorsRule

object BuiltInRules {
    val all: List<Rule> = listOf(
        DeclaringEnumClassRule(),
        DuplicatedVersionAnnotationRule(),
        EntityFieldWithoutAnnotationRule(),
        EntityIdMissingRule(),
        FetchEntityAttributeRule(),
        InstanceNameRule(),
        MandatoryAttributeUnlinkPolicyRule(),
        ManualEqualsHashCodeRule(),
        MappedSuperclassWithoutInheritorsRule(),
    )
}
