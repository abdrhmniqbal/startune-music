package com.startune.music.presentation.components

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class ReorderVisibilitySheetLogicTest {

    @Test
    fun `keys missing from the visible list are hidden, in entry order`() {
        assertThat(hiddenKeys(listOf("a", "b", "c", "d"), listOf("c", "a")))
            .containsExactly("b", "d").inOrder()
        assertThat(hiddenKeys(listOf("a", "b"), listOf("b", "a"))).isEmpty()
    }

    @Test
    fun `moving resolves both ends by key`() {
        assertThat(moveByKey(listOf("a", "b", "c"), "a", "c"))
            .containsExactly("b", "c", "a").inOrder()
        assertThat(moveByKey(listOf("a", "b", "c"), "c", "a"))
            .containsExactly("c", "a", "b").inOrder()
    }

    @Test
    fun `a move touching a hidden or unknown key is ignored`() {
        assertThat(moveByKey(listOf("a", "b"), "a", "hidden_header")).isNull()
        assertThat(moveByKey(listOf("a", "b"), "hidden_b", "a")).isNull()
        assertThat(moveByKey(listOf("a", "b"), "a", "a")).isNull()
        assertThat(moveByKey(listOf("a", "b"), null, "a")).isNull()
    }
}
