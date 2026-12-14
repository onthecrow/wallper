package com.onthecrow.wallper.settings.domain

/**
 * How the main list orders the user's own wallpapers, or all on the phone while it isn't grouped: by when each was
 * added. Stored by name: never rename one.
 */
enum class MainListSort {
    NEWEST,
    OLDEST,
}

/** Which of the collection's wallpapers the main list shows: all, or not those still to download. Stored by name: never rename one. */
enum class CollectionFilter {
    ALL,

    /** What is on the phone: the built-ins and the downloads, those under way too. */
    ON_PHONE,
}
