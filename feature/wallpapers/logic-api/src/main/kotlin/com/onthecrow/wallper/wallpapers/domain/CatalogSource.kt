package com.onthecrow.wallper.wallpapers.domain

import kotlinx.coroutines.flow.Flow

/**
 * The catalog as JSON, from wherever this build keeps it (Remote Config in release builds); null while there is
 * none, or while it is switched off ([catalogSwitchedOn]). It may change while it is followed.
 *
 * Null is no catalog to go by, never an empty one: nothing is offered and nothing is removed. The previews stay on
 * the phone, unfinished downloads stay where they are, and the downloads stay in the collection.
 */
interface CatalogSource {
    fun catalog(): Flow<String?>
}

/**
 * Whether the catalog is on, by its switch's [value] as Remote Config gives it (`catalog_enabled`, a boolean that a
 * condition may set for some users only): only a false one turns it off. None published, not fetched yet, or one that
 * isn't a boolean leaves it on: the switch is there to take the catalog away from everyone or some when the server's
 * daily limit is near, never to be needed for it to work.
 */
fun catalogSwitchedOn(value: String): Boolean = value.trim().lowercase() !in OFF

/** What Remote Config itself takes for false. */
private val OFF = setOf("false", "0", "no", "off", "n", "f")
