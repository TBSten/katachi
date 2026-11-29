
@file:Suppress("DEPRECATION")
package me.tbsten.katachi.test.konsist.declarations

import io.kotest.core.spec.style.FreeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe

class KtFileContentParameterSpec : FreeSpec({
    "一致" - {
        "名前と型の両方が当たれば通る" {
            judged(ktFileContentParameterKt("fun save(name: String, count: Int) {}")) {
                `package`("**")
                required(`fun`, "save")("name: String", "count: Int")
            }.shouldBeEmpty()
        }

        "名前だけ違えば当たらず、実際の引数を Kotlin の書き方で出す" {
            judged(ktFileContentParameterKt("fun save(title: String) {}")) {
                `package`("**")
                required(`fun`, "save")("name: String")
            } shouldBe listOf(
                "save (line 3) | Not allowed: fun save(title: String) | Expected: fun save(name: String) | " +
                    "Differs in: parameters (are (title: String), expected (name: String))",
            )
        }

        "型だけ違っても当たらない" {
            judged(ktFileContentParameterKt("fun save(name: Int) {}")) {
                `package`("**")
                required(`fun`, "save")("name: String")
            } shouldBe listOf(
                "save (line 3) | Not allowed: fun save(name: Int) | Expected: fun save(name: String) | " +
                    "Differs in: parameters (are (name: Int), expected (name: String))",
            )
        }

        "名前のパターン *Id は Id で終わる名前に当たる" {
            judged(ktFileContentParameterKt("fun find(userId: String, groupId: String) {}\nfun findBy(user: String) {}")) {
                `package`("**")
                allow(`fun`, "find*")("*Id: String")
                required(`fun`, "find")("*Id: String", "*Id: String")
            } shouldBe listOf(
                "findBy (line 4) | Not allowed: fun findBy(user: String)",
            )
        }

        "id: * は名前だけを問い、型は何でもよい" {
            judged(ktFileContentParameterKt("fun onA(id: Int) {}\nfun onB(id: List<String>) {}\nfun onC(key: Int) {}")) {
                `package`("**")
                allow(`fun`, "on*")("id: *")
            } shouldBe listOf(
                "onC (line 5) | Not allowed: fun onC(key: Int)",
            )
        }

        "*: String は型だけを問い、名前は何でもよい" {
            judged(ktFileContentParameterKt("fun onA(text: String) {}\nfun onB(value: String) {}\nfun onC(value: Int) {}")) {
                `package`("**")
                allow(`fun`, "on*")("*: String")
            } shouldBe listOf(
                "onC (line 5) | Not allowed: fun onC(value: Int)",
            )
        }

        "並びが違えば当たらない" {
            judged(ktFileContentParameterKt("fun save(count: Int, name: String) {}")) {
                `package`("**")
                required(`fun`, "save")("name: String", "count: Int")
            } shouldBe listOf(
                "save (line 3) | Not allowed: fun save(count: Int, name: String) | Expected: fun save(name: String, count: Int) | " +
                    "Differs in: parameters (are (count: Int, name: String), expected (name: String, count: Int))",
            )
        }

        "数が多くても少なくても当たらない" {
            judged(ktFileContentParameterKt("fun one(a: Int) {}\nfun three(a: Int, b: Int, c: Int) {}")) {
                `package`("**")
                required(`fun`, "one")("a: Int", "b: Int")
                required(`fun`, "three")("a: Int", "b: Int")
            } shouldBe listOf(
                "one (line 3) | Not allowed: fun one(a: Int) | Expected: fun one(a: Int, b: Int) | " +
                    "Differs in: parameters (are (a: Int), expected (a: Int, b: Int))",
                "three (line 4) | Not allowed: fun three(a: Int, b: Int, c: Int) | Expected: fun three(a: Int, b: Int) | " +
                    "Differs in: parameters (are (a: Int, b: Int, c: Int), expected (a: Int, b: Int))",
            )
        }

        "コロンの前後の空白は問わない" {
            judged(ktFileContentParameterKt("fun save(name: String) {}\nfun load(name: String) {}\nfun drop(name: String) {}")) {
                `package`("**")
                required(`fun`, "save")("name:String")
                required(`fun`, "load")(" name : String ")
                required(`fun`, "drop")("name  :  String")
            }.shouldBeEmpty()
        }

        "最初の : で分け、型の中の : は型の一部として読む" {
            judged(ktFileContentParameterKt("fun on(block: (String) -> Unit, map: Map<String, Int>, callback: (result: String) -> Unit) {}")) {
                `package`("**")
                allow(`fun`, "on")("block: (String) -> Unit", "map: Map<String, *>", "callback: (result: String) -> Unit")
            }.shouldBeEmpty()
            rulesOf { allow(`fun`, "on")("callback: (result: String) -> Unit") }.firstDeclaration.parameters?.single()?.let {
                it.name.written shouldBe "callback"
                it.type.written shouldBe "(result: String) -> Unit"
            }
        }

        "バッククォートで書いた引数名は、バッククォート無しの名前で比べる" {
            judged(ktFileContentParameterKt("fun on(`in`: String) {}")) {
                `package`("**")
                required(`fun`, "on")("in: String")
            }.shouldBeEmpty()
        }
    }
})
