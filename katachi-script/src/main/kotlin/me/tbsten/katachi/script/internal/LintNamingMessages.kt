package me.tbsten.katachi.script.internal

internal object LintNamingMessages {
    fun flatGroupsMoreRoles(flatGroupsSize: Any?): Msg = Msg(
        ja = "平たい group（直下に Role が 6 個以上あり、group を含まない）が $flatGroupsSize 件あります（katachi skill の設定 nestedGroups = yes）。",
        en = "Flat groups (6 or more Roles directly inside, no nested group): $flatGroupsSize (nestedGroups = yes in the katachi skill setup).",
    )

    fun groupRoles(uriG: Any?, gLine: Any?, gName: Any?, gDirectRoles: Any?): Msg = Msg(
        ja = "  $uriG:$gLine group \"$gName\"（Role $gDirectRoles 個）",
        en = "  $uriG:$gLine group \"$gName\" ($gDirectRoles Roles)",
    )

    fun nestGroupsOrderModule(limit: Any?): Msg = Msg(
        ja = "group は「モジュール → 層 → 種類」の順で入れ子にし、1 つの group に Role を $limit 個以上並べないでください（並ぶなら group を切る）。",
        en = "Nest groups in the order module -> layer -> kind, and do not put $limit or more Roles in one group (split it when they pile up).",
    )

    fun sameWordGroups(size: Any?, limit: Any?): Msg = Msg(
        ja = "同じ語で始まる・終わる Role が $limit 個以上並ぶ group が $size 件あります（katachi skill の設定 nestedGroups = yes）。",
        en = "Groups with $limit or more Roles that start or end with the same word: $size (nestedGroups = yes in the katachi skill setup).",
    )

    fun sharedWord(position: Any?, word: Any?, names: Any?): Msg = Msg(
        ja = "    ${if (position == "prefix") "接頭辞" else "接尾辞"} \"$word\": $names",
        en = "    $position \"$word\": $names",
    )

    val gatherSameWord: Msg = Msg(
        ja = "同じ語の Role は、その語を名前にした group にまとめ、Role の名前からその語を外してください（例: FooTest・BarTest → Test group の Foo・Bar）。偶然同じ語になっただけなら、そのままで構いません。",
        en = "Gather Roles that share a word into a group named after that word and drop the word from the Role names (for example FooTest and BarTest become Foo and Bar in a Test group). If the word is only a coincidence, leave them as they are.",
    )

    fun lowercaseNames(size: Any?): Msg = Msg(
        ja = "小文字で始まる Role・group の名前が $size 件あります。",
        en = "Role and group names starting with a lowercase letter: $size.",
    )

    fun lowercaseName(path: Any?, line: Any?, kind: Any?, name: Any?, suggestion: Any?): Msg = Msg(
        ja = "  $path:$line $kind \"$name\"（→ \"$suggestion\"）",
        en = "  $path:$line $kind \"$name\" (-> \"$suggestion\")",
    )

    val nameInUpperCamelCase: Msg = Msg(
        ja = "Role と group の名前は katachi の Gradle group と同じく UpperCamelCase にしてください（\"Feature\".group { }）。\n" +
            "名前は生成ドキュメントや katachiTemplate の template=Group.Role にそのまま出ます。定義を分けているなら、\n" +
            "ファイル名（<Group>Group.kt）と関数名もそろえます。ディレクトリ名は先頭だけ小文字のままです（katachi skill の setup 3-3）。",
        en = "Name Roles and groups in UpperCamelCase, like katachi's own Gradle group (\"Feature\".group { }).\n" +
            "The name shows up as it is in the generated docs and in katachiTemplate's template=Group.Role. If the definition\n" +
            "is split, keep the file names (<Group>Group.kt) and functions in line; directory names keep a lowercase first letter (step 3-3 of the katachi skill's setup).",
    )

    fun filesNotSplitMore(unsplitFilesSize: Any?): Msg = Msg(
        ja = "分けていないファイル（1 ファイルに Role か group が 2 つ以上）が $unsplitFilesSize 件あります（katachi skill の設定 oneRolePerFile = yes）。",
        en = "Files not split (2 or more Roles or groups in one file): $unsplitFilesSize (oneRolePerFile = yes in the katachi skill setup).",
    )

    val writeOneRolePer: Msg = Msg(
        ja = "1 Role 1 ファイルで書き、group はディレクトリで表してください（katachi skill の setup 3-3）。",
        en = "Write one Role per file and express groups as directories (step 3-3 of the katachi skill's setup).",
    )

    fun candidatesDocumentedFalseReview(documentedCandidatesSize: Any?): Msg = Msg(
        ja = "documented = false の候補が $documentedCandidatesSize 件あります（生成ドキュメントに載せる価値があるかを見直してください）。",
        en = "Candidates for documented = false: $documentedCandidatesSize (review whether they belong in the generated docs).",
    )

    val setDocumentedFalseGenerated: Msg = Msg(
        ja = "documented = false にするもの: (1) 生成物、(2) ビルド・ツールの設定（.editorconfig、CI の yaml、lint の設定）、\n" +
            "(3) 1 ファイルしかない補助（README、LICENSE、.gitignore）。利用者が読んで役に立つ Role だけを生成ドキュメントに載せます。",
        en = "Set documented = false on: (1) generated output, (2) build and tool configuration (.editorconfig, CI yaml,\n" +
            "lint config), (3) single-file helpers (README, LICENSE, .gitignore). Only Roles a reader benefits from belong in the generated docs.",
    )

    fun inlineConstraintsInRoles(size: Any?): Msg = Msg(
        ja = "Role の中に制約（ktFileContent・<形式>FileContent・<形式>FileSchema・fileConstraint・konsist・konture）を直書きしているものが $size 件あります。",
        en = "Roles with a constraint written inline (ktFileContent, <format>FileContent, <format>FileSchema, fileConstraint, konsist, konture): $size.",
    )

    val splitConstraintsIntoFunctions: Msg = Msg(
        ja = "制約は private fun RoleScope.<role>KtFileContent() のような関数に切り出し、Role の中では呼ぶだけにしてください（katachi skill の setup 3-3）。",
        en = "Split each constraint into a function such as private fun RoleScope.<role>KtFileContent() and only call it in the Role (step 3-3 of the katachi skill's setup).",
    )

    val definitionBorrowedOneByOne: Msg = Msg(
        ja = "katachiDefinition.entry / group / role / architectureTest を 4 つとも個別に借りています（エラー）:",
        en = "katachiDefinition.entry / group / role / architectureTest are all borrowed one by one (error):",
    )

    fun borrowedAt(uri: Any?, line: Any?, member: Any?): Msg = Msg(
        ja = "  $uri:$line katachiDefinition.$member(...)",
        en = "  $uri:$line katachiDefinition.$member(...)",
    )

    val mergeIntoKatachiDefinition: Msg = Msg(
        ja = "katachiDefinition(...) 1 回にまとめられます。rootPackage・moduleDir・名前が 1 か所に揃います。引数が違う借り方は、まとめたあとで hook の中に移してください。",
        en = "katachiDefinition(...) declares the same in one call, with rootPackage, moduleDir and the names in one place. If the four calls take different arguments, move them into the hook after merging.",
    )

    val definitionBorrowedOneByOneFails: Msg = Msg(
        ja = "lint: katachiDefinition の 4 つの役割を個別に借りています。katachiDefinition(...) にまとめるまで終了コード 1 になります。",
        en = "lint: all four roles of katachiDefinition are borrowed one by one. It exits 1 until they are merged into katachiDefinition(...).",
    )

    fun constraintAtLine(call: Any?, line: Any?): Msg = Msg(
        ja = "$call（$line 行目）",
        en = "$call (line $line)",
    )

    fun kindFiles(kind: Any?, names: Any?): Msg = Msg(
        ja = "$kind（$names）",
        en = "$kind ($names)",
    )

    fun gradleRoleHook(path: Any?, line: Any?, role: Any?, file: Any?, hook: Any?): Msg = Msg(
        ja = "  $path:$line Role \"$role\"（$file → gradle { $hook }）",
        en = "  $path:$line Role \"$role\" ($file -> gradle { $hook })",
    )

    fun roleWhat(path: Any?, line: Any?, role: Any?, what: Any?): Msg = Msg(
        ja = "  $path:$line Role \"$role\"（$what）",
        en = "  $path:$line Role \"$role\" ($what)",
    )
}
