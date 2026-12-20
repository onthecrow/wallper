package com.onthecrow.wallper.settings.domain

/**
 * How the main list is parted into sections under titles. Stored by name: never rename one.
 */
enum class MainListGrouping {
    /** Whose it is: the user's own wallpapers, then the collection. */
    SOURCE,

    /** What it is: series, videos, pictures, 3D animations, then what can be downloaded. */
    TYPE,

    /** One list without titles. */
    NONE,
}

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
