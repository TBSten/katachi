package me.tbsten.katachi.intellij.preview

import me.tbsten.katachi.intellij.presentation.CauseState
import me.tbsten.katachi.intellij.presentation.FieldId
import me.tbsten.katachi.intellij.presentation.KatachiIntent
import me.tbsten.katachi.intellij.presentation.OnExistingChoice

internal val listScenarios: List<Scenario> = listOf(
    Scenario("list-basic", sampleList),
    Scenario(
        "list-multi-module",
        ready(snapshot(archA, dataSource, repository, useCase), snapshot(archB, service, pagedList))
            .then(check(service, archB), input(service, "name", "User", archB), KatachiIntent.ToggleModule(archA.id)),
    ),
    Scenario(
        "form-all-types",
        ready(snapshot(arch, component, service)).then(check(component), input(component, "name", "Profile")),
        narrowHeight = 720,
    ),
    // ▸ pressed: String fields turned into TextAreas inside the scrolling list, which measures its
    // content with an unbounded height. One short value, one taller than the area's cap.
    Scenario(
        "form-multiline",
        ready(snapshot(arch, component, service)).then(
            check(component),
            input(component, "name", "Profile"),
            KatachiIntent.ToggleMultiline(FieldId(idOf(arch, component), "name")),
            KatachiIntent.ToggleMultiline(FieldId(idOf(arch, component), "label")),
            input(component, "label", (1..12).joinToString("\n") { "line $it" }),
        ),
        narrowHeight = 760,
    ),
    Scenario(
        "form-errors",
        ready(snapshot(arch, component, service)).then(
            check(component),
            input(component, "name", "Profile"),
            input(component, "name", ""),
            input(component, "columns", "abc"),
        ),
        narrowHeight = 720,
    ),
    // Captures come first, a String field each with where its value goes; same-named ones link.
    Scenario(
        "form-captures",
        ready(snapshot(arch, featureComponent, featureViewModel, service)).then(
            check(featureComponent),
            input(featureComponent, "feature", "home"),
            input(featureComponent, "name", "UserCard"),
            check(featureViewModel),
        ),
        narrowHeight = 720,
    ),
    Scenario(
        "form-capture-error",
        ready(snapshot(arch, featureViewModel, service)).then(
            check(featureViewModel),
            input(featureViewModel, "feature", "home/list"),
            input(featureViewModel, "name", "Home"),
        ),
    ),
    Scenario(
        "form-conditional",
        ready(snapshot(arch, repository, component)).then(
            check(repository),
            input(repository, "name", "User"),
            input(repository, "withImpl", "false"),
            check(component),
            input(component, "kind", "Internal"),
        ),
        narrowHeight = 760,
    ),
    Scenario(
        "form-folded-branches",
        ready(snapshot(arch, repository, screen, navigation)).then(
            check(repository),
            input(repository, "name", "User"),
            input(repository, "withImpl", "false"),
            check(screen),
            input(screen, "withViewModel", "false"),
            input(screen, "withPreview", "false"),
            check(navigation),
            KatachiIntent.SetExpanded(idOf(arch, repository), false),
            KatachiIntent.SetExpanded(idOf(arch, navigation), false),
        ),
        narrowHeight = 560,
    ),
    Scenario(
        "linked-fields",
        ready(snapshot(archA, repository, useCase, service), snapshot(archB, pagedList)).then(
            check(repository, archA),
            input(repository, "name", "User", archA),
            check(service, archA),
            check(useCase, archA),
            input(useCase, "name", "Account", archA),
            check(pagedList, archB),
        ),
        narrowHeight = 760,
    ),
    // Nested groups declared interleaved, and roles at the root: each group once, parents first.
    Scenario(
        "nested-groups",
        ready(
            snapshot(
                arch,
                template("Readme", null, emptyList(), listOf(kt("", "README.md"))),
                template("domain.UseCase", "ユースケース", listOf(str("name")), listOf(kt("domain", "\${name}UseCase.kt"))),
                template("domain.model.Entity", "エンティティ", listOf(str("name")), listOf(kt("domain/model", "\${name}.kt"))),
                template("domain.model.value.Id", null, listOf(str("name")), listOf(kt("domain/model/value", "\${name}Id.kt"))),
                template("domain.Service", "サービス", listOf(str("name")), listOf(kt("domain", "\${name}Service.kt"))),
                template("feature.home.Screen", "画面", listOf(str("name")), listOf(kt("feature/home", "\${name}Screen.kt"))),
            ),
        ),
        narrowHeight = 480,
    ),
    Scenario(
        "search-outside-selected",
        sampleList.then(KatachiIntent.Search("Service")),
        narrowHeight = 480,
    ),
    Scenario(
        "preview-failed-cause",
        ready(snapshot(arch, dataSource, brokenTemplate, futureTemplate, service)).let {
            it.copy(
                view = it.view.copy(
                    causes = mapOf(
                        idOf(arch, brokenTemplate) to CauseState.Loaded(
                            listOf("[FAILED] data.Cache", "  Unresolved placeholder \${entity} in path", "  at CacheRole.kt:22"),
                        ),
                    ),
                ),
            )
        },
        narrowHeight = 400,
    ),
    Scenario(
        "overwrite-footer",
        sampleList.then(input(service, "name", "User"), KatachiIntent.SetOnExisting(OnExistingChoice.Overwrite)),
    ),
)
