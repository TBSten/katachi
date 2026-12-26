package me.tbsten.katachi.intellij.uitest

import org.junit.Assert.fail
import org.junit.Test

/**
 * KATACHI-590 の確認用。ide-plugin job が落ちたときに「Upload reports」が動くことを見るために、
 * わざと落とす。このブランチ（確認用）にだけ置き、PR には入れない。
 */
class Katachi590DeliberateFailureTest {
    @Test
    fun `KATACHI-590 の確認のために、わざと落ちる`() {
        fail("KATACHI-590: ide-plugin job の Upload reports を確かめるために、わざと落としている")
    }
}
