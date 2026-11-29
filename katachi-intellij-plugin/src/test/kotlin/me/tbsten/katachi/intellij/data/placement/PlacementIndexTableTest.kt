package me.tbsten.katachi.intellij.data.placement

import me.tbsten.katachi.intellij.presentation.entry.PlacementMatch
import me.tbsten.katachi.intellij.testing.ROOT
import me.tbsten.katachi.intellij.testing.module
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The table of spike S1 section 8 (`.local/idea-plugin/impl/spike-placement.md`): a path in, the
 * templates it fits with their captures and remaining path out. Row numbers are that table's.
 */
class PlacementIndexTableTest : PlacementIndexTableTestBase() {
    // covers: 論点1
    @Test
    fun `利用者の例のパターンは深さごとに決まる値と残りのパスが変わる`() {
        val index = userExampleIndex()
        val one = index.matchesForDirectory(ROOT.resolve("feature/src/main/com/example")).single()
        assertEquals(mapOf<String, String>(), one.decided)
        assertEquals(listOf("feature", "screen"), one.undecided)
        assertEquals("feature/<feature>/ui/<screen>Screen.kt", one.remainingPath)

        val two = index.matchesForDirectory(ROOT.resolve("feature/src/main/com/example/feature/profile")).single()
        assertEquals(mapOf("feature" to "profile"), two.decided)
        assertEquals(listOf("screen"), two.undecided)
        assertEquals("ui/<screen>Screen.kt", two.remainingPath)

        val three = index.matchesForFile(ROOT.resolve("feature/src/main/com/example/feature/profile/ui/ProfileScreen.kt")).single()
        assertEquals(mapOf("feature" to "profile", "screen" to "Profile"), three.decided)
        assertEquals(emptyList<String>(), three.undecided)

        assertEquals(emptyList<PlacementMatch>(), index.matchesForDirectory(ROOT.resolve("feature/src/main/com/example/other")))
    }

    // covers: 論点1
    @Test
    fun `androidの例のパターンは合わないディレクトリに出ない`() {
        // Row 5: the user's pattern is not android's layout.
        dir(android, "feature/src/main/com/example")
        // Row 22.
        dir(android, "app")
    }

    // covers: 論点1
    @Test
    fun `androidのfeatureディレクトリではモジュールのcaptureが決まらず固定のテストは残りのパスに出る`() {
        // Row 6.
        dir(
            android,
            "feature",
            Hit(
                "feature.FeatureComponent",
                undecided = listOf("feature", "name"),
                remaining = "<feature>/src/main/kotlin/com/example/sample/feature/<feature>/component/<feature><name>.kt",
                targetUndecided = true,
            ),
            Hit(
                "feature.FeatureTest.home",
                undecided = listOf("name"),
                remaining = "home/src/test/kotlin/com/example/sample/feature/home/Home<name>Test.kt",
            ),
            Hit(
                "feature.FeatureTest.settings",
                undecided = listOf("name"),
                remaining = "settings/src/test/kotlin/com/example/sample/feature/settings/Settings<name>Test.kt",
            ),
        )
    }

    // covers: 論点1
    @Test
    fun `androidのモジュールの下ではmoduleのcaptureが決まり派生の部分もkatachiの綴りで決まる`() {
        // Row 7: <feature> in the package directory is matched with 'home'. katachi's
        // modulePlacements spells the rest of the path for :feature:home too, so nothing is left to katachi.
        dir(
            android,
            "feature/home/src/main/kotlin/com/example/sample/feature/home",
            Hit("feature.FeatureComponent", mapOf("feature" to "home"), listOf("name"), "component/Home<name>.kt"),
        )
        // Row 8: <feature> in the file name is 'Home' (pascal case).
        file(
            android,
            "feature/home/src/main/kotlin/com/example/sample/feature/home/component/HomeUserCard.kt",
            Hit("feature.FeatureComponent", mapOf("feature" to "home", "name" to "UserCard")),
        )
        // Row 9: <feature> is 'settings' where 'home' is the module.
        dir(android, "feature/home/src/main/kotlin/com/example/sample/feature/settings")
        // Row 12: not under component/.
        file(android, "feature/settings/src/main/kotlin/com/example/sample/feature/settings/SettingsScreen.kt")
    }

    // covers: 論点1
    @Test
    fun `androidの固定のテストテンプレートはそのモジュールでだけ当たる`() {
        // Row 10, 11.
        file(
            android,
            "feature/home/src/test/kotlin/com/example/sample/feature/home/HomeViewModelTest.kt",
            Hit("feature.FeatureTest.home", mapOf("name" to "ViewModel")),
        )
        dir(
            android,
            "feature/home/src/test/kotlin/com/example/sample/feature/home",
            Hit("feature.FeatureTest.home", undecided = listOf("name"), remaining = "Home<name>Test.kt"),
        )
    }

    // covers: 論点1
    @Test
    fun `androidのdataは並びがJSONの並びで名前が空のファイルには当たらない`() {
        // Row 13.
        dir(
            android,
            "data/src/main/kotlin/com/example/sample/data",
            Hit("data.Repository.user", undecided = listOf("name"), remaining = "user/User<name>Repository.kt"),
            Hit("data.Repository.settings", undecided = listOf("name"), remaining = "settings/Settings<name>Repository.kt"),
            Hit("data.Repository.userImpl", undecided = listOf("name"), remaining = "user/User<name>RepositoryImpl.kt"),
            Hit("data.Repository.settingsImpl", undecided = listOf("name"), remaining = "settings/Settings<name>RepositoryImpl.kt"),
        )
        // Row 14.
        dir(
            android,
            "data/src/main/kotlin/com/example/sample/data/user",
            Hit("data.Repository.user", undecided = listOf("name"), remaining = "User<name>Repository.kt"),
            Hit("data.Repository.userImpl", undecided = listOf("name"), remaining = "User<name>RepositoryImpl.kt"),
        )
        // Row 15: ${name} is one or more characters.
        file(android, "data/src/main/kotlin/com/example/sample/data/user/UserRepository.kt")
        // Row 16: ends in Impl.kt, so only the Impl template.
        file(
            android,
            "data/src/main/kotlin/com/example/sample/data/user/UserCacheRepositoryImpl.kt",
            Hit("data.Repository.userImpl", mapOf("name" to "Cache")),
        )
    }

    // covers: 論点1
    @Test
    fun `androidのその他のモジュールのファイルとディレクトリ`() {
        // Row 17, 18, 19.
        file(android, "ui/src/main/kotlin/com/example/sample/ui/component/AppButton.kt", Hit("ui.Component", mapOf("name" to "AppButton")))
        file(
            android,
            "testing/src/main/kotlin/com/example/sample/testing/FakeUserRepository.kt",
            Hit("testing.Fake", mapOf("repository" to "UserRepository")),
        )
        file(
            android,
            "architecture-test/src/test/kotlin/com/example/sample/groups/AppGroup.kt",
            Hit("testing.ArchitectureDefinition.group", mapOf("name" to "App")),
        )
        // Row 20.
        dir(
            android,
            "architecture-test/src/test/kotlin/com/example/sample",
            Hit("testing.ArchitectureDefinition.group", undecided = listOf("name"), remaining = "groups/<name>Group.kt"),
            Hit("testing.ArchitectureDefinition.role", undecided = listOf("name"), remaining = "roles/<name>Role.kt"),
        )
    }
}
