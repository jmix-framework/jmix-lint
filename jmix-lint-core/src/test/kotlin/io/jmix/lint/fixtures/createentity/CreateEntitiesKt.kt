package io.jmix.lint.fixtures.createentity

class EntityFactoryKt {
    fun entity(): Any = CreatedCustomer() // expect: JmixIncorrectCreateEntity

    fun plain(): Any = PlainObject()
}
