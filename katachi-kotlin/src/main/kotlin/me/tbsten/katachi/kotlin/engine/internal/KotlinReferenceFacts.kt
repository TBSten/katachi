package me.tbsten.katachi.kotlin.engine.internal

import me.tbsten.katachi.InternalKatachiApi

/**
 * One name a file writes that resolves to a declaration outside that file.
 *
 * ## Example 1: a call into another file of the project
 * ```kt
 * // val users = UserRepositoryImpl().load()
 * KotlinReferenceFacts(line = 12, text = "UserRepositoryImpl", targetName = "com.example.data.UserRepositoryImpl",
 *     targetFile = "/repo/data/src/main/kotlin/com/example/data/UserRepositoryImpl.kt", inSignature = false)
 * ```
 *
 * @property line 1-based, where the name is written.
 * @property text the name as written.
 * @property targetName the qualified name of the class or top-level callable referred to; a member counts for its class.
 * @property targetFile the source file declaring it, absolute and `/` separated; `null` when it comes from the classpath or the JDK.
 * @property inSignature whether the name is part of what a declaration promises, as opposed to a body.
 */
@InternalKatachiApi
public class KotlinReferenceFacts(
    public val line: Int,
    public val text: String,
    public val targetName: String,
    public val targetFile: String?,
    public val inSignature: Boolean,
)
