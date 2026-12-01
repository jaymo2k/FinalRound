package com.finalround.domain

import io.kotest.matchers.shouldBe
import org.junit.Test

class CategoryOrderingTest {

    private val list = listOf("a", "b", "c")

    @Test
    fun moveUp_swaps_with_previous() {
        CategoryOrdering.moveUp(list, 1) shouldBe listOf("b", "a", "c")
        CategoryOrdering.moveUp(list, 2) shouldBe listOf("a", "c", "b")
    }

    @Test
    fun moveDown_swaps_with_next() {
        CategoryOrdering.moveDown(list, 0) shouldBe listOf("b", "a", "c")
        CategoryOrdering.moveDown(list, 1) shouldBe listOf("a", "c", "b")
    }

    @Test
    fun edges_and_out_of_range_are_no_ops() {
        CategoryOrdering.moveUp(list, 0) shouldBe list
        CategoryOrdering.moveDown(list, 2) shouldBe list
        CategoryOrdering.moveUp(list, -1) shouldBe list
        CategoryOrdering.moveUp(list, 3) shouldBe list
        CategoryOrdering.moveDown(list, -1) shouldBe list
        CategoryOrdering.moveDown(list, 3) shouldBe list
        CategoryOrdering.moveUp(emptyList<String>(), 0) shouldBe emptyList()
        CategoryOrdering.moveDown(listOf("x"), 0) shouldBe listOf("x")
    }

    @Test
    fun moveDown_undoes_moveUp() {
        CategoryOrdering.moveDown(CategoryOrdering.moveUp(list, 2), 1) shouldBe list
    }
}
