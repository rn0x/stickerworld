package com.stickerworld.domain

/**
 * Reconciles pack files with their database rows. A save interrupted between
 * the file write and the row commit (or a crash between two statements) can
 * leave a sticker row whose artwork is gone; WhatsApp then rejects the whole
 * pack. Running this at startup keeps every pack playable.
 */
interface PackIntegrityRepair {
    /** Returns the number of packs that needed a fix. */
    suspend fun repairPacks(): Int
}
