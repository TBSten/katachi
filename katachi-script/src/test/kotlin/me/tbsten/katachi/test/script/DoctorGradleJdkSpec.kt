package me.tbsten.katachi.test.script

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.io.path.exists
import kotlin.io.path.writeText

/** Which JDK `doctor` and `scaffold` take for Gradle: the shell's JAVA_HOME, not the one Homebrew's kotlin set, and java_home behind macOS's /usr/bin/java stub (KATACHI-434). */
class DoctorGradleJdkSpec : FreeSpec({
    "Gradle の JDK は、Homebrew の kotlin が入れた JAVA_HOME ではなく、bin/katachi を起動したシェルの JAVA_HOME で調べる（KATACHI-434）" - {
        "シェルに JAVA_HOME が無ければ（空で渡る）、doctor は PATH の java の JDK を見て、17 未満なら止まる" {
            val pathJava = fakeJdk(11)

            val run = runCapturing(gradleProjectWithToolchain(toolchain = null), listOf("doctor"), env = underHomebrewKotlin(shellJavaHome = "", pathJava))

            run.status shouldBe 1
            run.err shouldContain "Gradle を動かす JDK が 11 です（PATH の java（${pathJava.resolve("bin/java")}））。"
        }

        "doctor は PATH の java が 17 以上なら通す" {
            val pathJava = fakeJdk(21)

            val run = runCapturing(gradleProjectWithToolchain(toolchain = null), listOf("doctor", "--lang", "en"), env = underHomebrewKotlin(shellJavaHome = "", pathJava))

            run.status shouldBe 0
            run.out shouldContain "Gradle's JDK: 21 (java on PATH (${pathJava.resolve("bin/java")}))"
        }

        "シェルの JAVA_HOME に値があれば、doctor はそれを見る" {
            val shell = fakeJdk(21)

            val run = runCapturing(gradleProjectWithToolchain(toolchain = null), listOf("doctor"), env = underHomebrewKotlin(shellJavaHome = shell.toString(), fakeJdk(11)))

            run.status shouldBe 0
            run.out shouldContain "Gradle の JDK: 21（JAVA_HOME（$shell））"
        }

        "シェルの JAVA_HOME に bin/java が無ければ、PATH の java に切り替えず、gradlew と同じく無効と出して止まる（KATACHI-439）" {
            val empty = createTempDirectory("katachi-empty-java-home")

            val run = runCapturing(
                gradleProjectWithToolchain(toolchain = null),
                listOf("doctor", "--lang", "en"),
                env = underHomebrewKotlin(shellJavaHome = empty.toString(), fakeJdk(21)),
            )

            run.status shouldBe 1
            run.out shouldContain "Something needs attention"
            run.err shouldContain "JAVA_HOME ($empty) has no bin/java, so ./gradlew stops too"
        }

        "org.gradle.java.home が有効でも、シェルの JAVA_HOME が無効なら gradlew と同じく無効と出して止まる（KATACHI-441）" {
            val empty = createTempDirectory("katachi-empty-java-home")
            val gradleJdk = fakeJdk(21)
            val project = gradleProjectWithToolchain(toolchain = null)
            project.resolve("gradle.properties").writeText("org.gradle.java.home=$gradleJdk\n")

            val run = runCapturing(
                project,
                listOf("doctor", "--lang", "en"),
                env = underHomebrewKotlin(shellJavaHome = empty.toString(), fakeJdk(21)),
            )

            run.status shouldBe 1
            run.err shouldContain "JAVA_HOME ($empty) has no bin/java, so ./gradlew stops too"
        }

        "Gradle の JDK が 17 未満・見つからないときは、見出しで「そろっています」と言わない（KATACHI-439）" {
            val run = runCapturing(
                gradleProjectWithToolchain(toolchain = null),
                listOf("doctor", "--lang", "en"),
                env = underHomebrewKotlin(shellJavaHome = "", fakeJdk(11)),
            )

            run.status shouldBe 1
            run.out shouldContain "Something needs attention"
            run.out shouldNotContain "Everything this needs is available"
        }

        "bin/katachi を通さずに起動したとき（変数が無いとき）は、今までどおり JAVA_HOME を見る" {
            val env = underHomebrewKotlin(shellJavaHome = null, fakeJdk(11))

            val run = runCapturing(gradleProjectWithToolchain(toolchain = null), listOf("doctor"), env = env)

            run.status shouldBe 0
            run.out shouldContain "Gradle の JDK: 27（JAVA_HOME（${env.getValue("JAVA_HOME")}））"
        }

        "scaffold も同じ JDK を見て、何も作らずに止まる" {
            val project = gradleProjectWithToolchain(toolchain = null)
            val pathJava = fakeJdk(11)
            val args = listOf("scaffold", "--package", "com.example", "--katachi", "0.4.0")

            val run = runCapturing(project, args, env = underHomebrewKotlin(shellJavaHome = "", pathJava))

            run.status shouldBe 1
            run.err shouldContain "Gradle を動かす JDK が 11 です（PATH の java（${pathJava.resolve("bin/java")}））。"
            run.err shouldContain "シェルで export JAVA_HOME="
            project.resolve("architecture-test").exists() shouldBe false
        }
    }

    "macOS で PATH の java が /usr/bin/java のスタブなら、実行せずに java_home が選ぶ JDK を答える（KATACHI-434）" - {
        "java_home --failfast が答えた JDK の bin/java のバージョンを読む" {
            val mac = FakeMacOsJava(defaultJdk = fakeJdk(21))

            val run = runCapturing(gradleProjectWithToolchain(toolchain = null), listOf("doctor"), env = mac.env(), macOsJavaStub = mac.stub)

            run.status shouldBe 0
            run.out shouldContain "Gradle の JDK: 21（PATH の java（${mac.java}。${mac.javaHome} が選ぶ JDK は ${mac.defaultJdk}））"
            mac.javaHomeArgs() shouldBe "--failfast"
            mac.stubRan() shouldBe false
        }

        "java_home が JDK を見つけられなければ、PATH の java があることと矛盾しない文面で警告して進む" {
            val mac = FakeMacOsJava(defaultJdk = null)

            val run = runCapturing(gradleProjectWithToolchain(toolchain = null), listOf("doctor"), env = mac.env(), macOsJavaStub = mac.stub)

            run.status shouldBe 0
            run.err shouldContain "[!] Gradle を動かす JDK を見つけられませんでした" +
                "（シェルに JAVA_HOME が無く、PATH の ${mac.java} が動かす JDK も ${mac.javaHome} で見つかりません）。katachi は JDK 17 以上が要ります。"
            run.err shouldNotContain "PATH の java もありません"
            mac.stubRan() shouldBe false
        }

        "PATH の java がスタブでなければ、そのまま実行してバージョンを読む" {
            val mac = FakeMacOsJava(defaultJdk = fakeJdk(11))
            val pathJava = fakeJdk(21)
            val env = mac.env() + ("PATH" to "${pathJava.resolve("bin")}${File.pathSeparator}${mac.env().getValue("PATH")}")

            val run = runCapturing(gradleProjectWithToolchain(toolchain = null), listOf("doctor"), env = env, macOsJavaStub = mac.stub)

            run.status shouldBe 0
            run.out shouldContain "Gradle の JDK: 21（PATH の java（${pathJava.resolve("bin/java")}））"
            mac.javaHomeArgs() shouldBe null
        }
    }
})
