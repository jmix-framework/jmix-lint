package io.jmix.lint.fixtures.apiusage

import io.jmix.lint.fixtures.apiusage.api.ExperimentalService
import io.jmix.lint.fixtures.apiusage.api.InternalService

class UsagesKt(
    private val service: InternalService, // expect: JmixInternalElementUsage
) {
    var experimental: ExperimentalService? = null // expect: JmixExperimentalElementUsage

    fun use() {
        val local = service // expect: JmixInternalElementUsage
        println(local)
    }

    // Parameters of lambdas passed to inline functions are local variables of the caller: an explicit one
    // is reported at the call, the implicit "it" isn't, as in Studio
    fun scope(single: InternalService?, list: List<InternalService>) { // expect: JmixInternalElementUsage
        single?.let {
            println(it)
        }
        list.forEach { item -> println(item) } // expect: JmixInternalElementUsage
        list.forEach {
            println(it)
        }
    }

    // The constructor of an object takes the captured variable, which nothing on its line names
    fun captured(): Runnable {
        val captured: InternalService = service // expect: JmixInternalElementUsage
        return object : Runnable {
            override fun run() {
                println(captured)
            }
        }
    }
}

data class HolderKt(val service: InternalService) // expect: JmixInternalElementUsage
