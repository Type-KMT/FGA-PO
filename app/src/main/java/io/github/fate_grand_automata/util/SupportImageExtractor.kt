package io.github.fate_grand_automata.util

import android.content.Context
import io.github.fate_grand_automata.SupportImageKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class SupportImageExtractor(val context: Context, val storageProvider: StorageProvider) {
    private val SupportImageKind.assetFolder
        get() = "Support/" + when (this) {
            SupportImageKind.Servant -> "servant"
            SupportImageKind.CE -> "ce"
            SupportImageKind.Friend -> "friend"
        }

    private fun extract(kind: SupportImageKind, writer: SupportImageWriter) {
        val assetFolder = kind.assetFolder
        val assets = context.assets

        for (assetFileName in assets.list(assetFolder)!!) {
            val assetPath = "$assetFolder/$assetFileName"
            val subFiles = assets.list(assetPath) ?: emptyArray()

            // This is a folder
            if (subFiles.isNotEmpty()) {
                for (subFileName in subFiles) {
                    val subAssetPath = "$assetPath/$subFileName"
                    val subOutName = "$assetFileName/$subFileName"

                    writer.extractMissing(subOutName) { assets.open(subAssetPath) }
                }
            } else {
                writer.extractMissing(assetFileName) { assets.open(assetPath) }
            }
        }
    }

    suspend fun extract() =
        // Concurrent extractions would both create missing files, leading to "name (1).png" duplicates
        extractionLock.withLock {
            withContext(Dispatchers.IO) {
                // Extracts again if another folder was picked meanwhile, so the folder in use gets the images
                do {
                    // Both folders are resolved up front, so picking another folder meanwhile can't split the images
                    val root = storageProvider.rootUri
                    val servantWriter = storageProvider.supportImageWriter(SupportImageKind.Servant)
                    val ceWriter = storageProvider.supportImageWriter(SupportImageKind.CE)

                    storageProvider.createNoMediaFile()
                    extract(SupportImageKind.Servant, servantWriter)
                    extract(SupportImageKind.CE, ceWriter)
                } while (storageProvider.rootUri != root)

                storageProvider.markSupportImagesExtracted()
            }
        }

    companion object {
        private val extractionLock = Mutex()
    }
}
