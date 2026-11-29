package com.example.domain

import com.example.domain.model
import com.example.domain.service
import com.example.forbiddenContents
import me.tbsten.katachi.dsl.DeclarationContainerScope
import me.tbsten.katachi.dsl.description
import me.tbsten.katachi.dsl.summary
import me.tbsten.katachi.dsl.title

fun DeclarationContainerScope.domainGroup() = "Domain".group {
    title = "Domain"
    summary = "The application-specific behaviour, and the values it acts on"

    description = """
        The layer that says what this application does. It knows nothing about HTTP, nor about
        where values are stored.

        Services and models sit together because the behaviour and the values it acts on change
        for the same reasons. If `Health` gains a field, what `HealthService` returns changes too.
        Conversely, this layer does not change when the data source changes, which is why the data
        layer is separate.

        Models carry `@Serializable` and are used as-is as the API response body. This is a place
        where one decision has been made not to separate domain models from API payloads; if the
        two start to drift apart, it can be undone by adding a DTO role to the API layer.
    """.trimIndent()

    forbiddenContents = """
        What must not be placed here is Ktor types such as `Route` and `call`, and data source
        details such as connection targets and queries.
    """.trimIndent()

    service()
    model()
}
