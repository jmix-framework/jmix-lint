package io.jmix.lint.fixtures.locations

/** class LocatedKotlin in a comment */
class LocatedKotlin(val id: Long, private var label: String) {
    var name: String = ""
        private set(value) {
            field = value.trim()
        }

    val size: Int
        get() = name.length

    fun rename(value: String) {
        name = value
        label = value.uppercase()
    }

    companion object {
        const val TABLE = "LOCATED"

        @JvmStatic
        fun create(): LocatedKotlin = LocatedKotlin(1, "a")
    }
}

fun topLevel(value: String) = value.trim()
