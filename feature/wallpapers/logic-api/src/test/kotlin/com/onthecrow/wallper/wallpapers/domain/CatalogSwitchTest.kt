package com.onthecrow.wallper.wallpapers.domain

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CatalogSwitchTest {

    @Test
    fun falseTurnsTheCatalogOff() {
        listOf("false", "FALSE", " false\n", "0", "no", "off").forEach { assertFalse(catalogSwitchedOn(it), it) }
    }

    @Test
    fun trueKeepsItOn() {
        listOf("true", "1", "yes", "on").forEach { assertTrue(catalogSwitchedOn(it), it) }
    }

    /** No switch published (Remote Config gives an empty string), not fetched yet, or a value that isn't one. */
    @Test
    fun anythingElseKeepsItOn() {
        listOf("", "  ", "maybe", "{}").forEach { assertTrue(catalogSwitchedOn(it), "'$it'") }
    }
}
