package com.finalround

import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.PropTestConfig
import io.kotest.property.arbitrary.int
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import org.junit.Test

/** Proves that Kotest property tests run under the JUnit 4 runner. */
class SmokePropertyTest {

    @Test
    fun addition_is_commutative() = runTest {
        var iterations = 0
        checkAll(PropTestConfig(iterations = 100), Arb.int(-10_000..10_000), Arb.int(-10_000..10_000)) { a, b ->
            iterations++
            (a + b) shouldBe (b + a)
        }
        iterations shouldBe 100
    }
}
