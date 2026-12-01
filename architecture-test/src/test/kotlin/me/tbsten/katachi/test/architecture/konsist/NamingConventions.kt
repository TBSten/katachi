package me.tbsten.katachi.test.architecture.konsist

import com.lemonappdev.konsist.api.declaration.KoBaseDeclaration
import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import com.lemonappdev.konsist.api.provider.KoAnnotationProvider
import com.lemonappdev.konsist.api.provider.KoNameProvider
import com.lemonappdev.konsist.api.provider.modifier.KoVisibilityModifierProvider

const val IMPL_VISIBILITY_RULE: String =
    "名前が Impl で終わる型は、利用者に見せない実装。public にしない（internal / private / protected）か、public なら @InternalKatachiApi を付けること"

const val SCOPE_INTERFACE_RULE: String =
    "名前が Scope で終わる型は DSL の受け口。class / object にせず interface にすること（実装は ...ScopeImpl に隠す）"

private const val IMPL_SUFFIX: String = "Impl"
private const val SCOPE_SUFFIX: String = "Scope"
private const val INTERNAL_API: String = "InternalKatachiApi"

/** Classes, interfaces and objects of [file], nested ones included. */
private fun typesOf(file: KoFileDeclaration): List<KoBaseDeclaration> =
    file.classes(includeNested = true) + file.interfaces(includeNested = true) + file.objects(includeNested = true)

private fun KoBaseDeclaration.endsWithName(suffix: String): Boolean =
    (this as? KoNameProvider)?.name?.endsWith(suffix) == true

/** `Impl` types that are public and carry no `@InternalKatachiApi`. */
fun exposedImplsOf(file: KoFileDeclaration): List<KoBaseDeclaration> =
    typesOf(file)
        .filter { it.endsWithName(IMPL_SUFFIX) }
        .filterNot {
            val visibility = it as? KoVisibilityModifierProvider
            visibility?.hasInternalModifier == true || visibility?.hasPrivateModifier == true ||
                visibility?.hasProtectedModifier == true ||
                (it as? KoAnnotationProvider)?.hasAnnotationWithName(INTERNAL_API) == true
        }

/** `Scope` types that are a class or an object, not an interface. */
fun nonInterfaceScopesOf(file: KoFileDeclaration): List<KoBaseDeclaration> =
    (file.classes(includeNested = true) + file.objects(includeNested = true)).filter { it.endsWithName(SCOPE_SUFFIX) }
