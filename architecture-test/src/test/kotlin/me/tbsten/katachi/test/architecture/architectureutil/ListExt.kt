package me.tbsten.katachi.test.architecture.architectureutil

// `orEmpty() + other` は、この関数自身が選ばれて無限再帰になるので buildList で足す
internal operator fun <T> List<T>?.plus(other: List<T>): List<T> = buildList {
    addAll(this@plus.orEmpty())
    addAll(other)
}
