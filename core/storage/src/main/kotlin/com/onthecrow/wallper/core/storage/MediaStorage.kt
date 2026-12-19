package com.onthecrow.wallper.core.storage

import java.io.File

/**
 * Where wallpaper media lives. The wallpaper service runs in direct boot, so everything it reads
 * is kept in device-protected storage.
 *
 * The editor works on scratch files: a copy of each picked media, its thumbnail and what the export makes of
 * it, a set per media it has open at once ([EditorScratch], by its slot). They are not in cacheDir, which the
 * system empties whenever it needs space, also while they are in use. Nothing clears them by itself: the editor
 * clears them when an edit starts and when it ends. Their names are fixed, so a process killed mid-edit leaves
 * only what the next edit clears.
 */
interface MediaStorage {

    /** The scratch files of the media in [slot]. */
    fun scratch(slot: Int): EditorScratch

    /** Copies a content [uri] into [slot]'s scratch media. Returns its path, or null if the uri can't be read. */
    fun copyToTemp(uri: String, slot: Int): String?

    /**
     * Moves [slot]'s scratch media to permanent storage and returns the new path. A move within one volume: a
     * large video isn't copied, and takes its room only once.
     */
    fun persistTempMedia(slot: Int): String

    /** Moves [slot]'s scratch export to permanent storage and returns the new path. */
    fun persistTempProcessed(slot: Int): String

    /** Copies [slot]'s scratch thumbnail to permanent storage. Returns the new path, or null if there is none. */
    fun persistTempThumbnail(slot: Int): String?

    /**
     * Moves [file], a download in device-protected storage, to permanent storage and returns the new path. A
     * move within one volume: a large video isn't copied.
     */
    fun persistMedia(file: File): String

    /** Copies the picture at [path] to permanent storage as a thumbnail and returns the new path. */
    fun persistThumbnail(path: String): String

    /** Deletes all the scratch files. */
    fun clearTemp()

    /** Deletes [slot]'s scratch files: its media left the editor. */
    fun clearTemp(slot: Int)

    /** The size of what a content [uri] gives, in bytes; 0 where it can't be known. Off the main thread. */
    fun sizeOfContent(uri: String): Long

    /** How many bytes the app can still write to where the wallpapers are kept. Off the main thread. */
    fun availableBytes(): Long

    fun delete(path: String)

    /** The size of the file at [path] in bytes; 0 if there is none. Disk work: off the main thread. */
    fun sizeOf(path: String): Long
}

/** The scratch files of one media in the editor: its copy, its thumbnail and what the export makes of it. */
data class EditorScratch(val media: File, val thumbnail: File, val processed: File)
