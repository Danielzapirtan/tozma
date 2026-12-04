package ro.tozma.warehouses

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class DirectoryLoaderTest {
    private val currentDirectory = Directory("2026-12-05", emptyList())
    private val cachedDirectory = Directory("2026-12-04", emptyList())

    @Test
    fun usesDownloadedDirectoryWithoutReadingCache() {
        var cacheRead = false

        val result = loadDirectory(
            download = { currentDirectory },
            readCache = {
                cacheRead = true
                cachedDirectory
            },
        )

        assertEquals(DirectoryLoadResult.Loaded(currentDirectory, fromCache = false), result)
        assertFalse(cacheRead)
    }

    @Test
    fun usesCachedDirectoryWhenDownloadFails() {
        val refreshError = IOException("offline")

        val result = loadDirectory(
            download = { throw refreshError },
            readCache = { cachedDirectory },
        )

        assertEquals(
            DirectoryLoadResult.Loaded(cachedDirectory, fromCache = true, refreshError),
            result,
        )
    }

    @Test
    fun preservesDownloadErrorWhenCacheIsUnavailableOrInvalid() {
        val refreshError = IOException("HTTP 404")

        val result = loadDirectory(
            download = { throw refreshError },
            readCache = { throw IllegalArgumentException("Invalid cached JSON") },
        )

        assertTrue(result is DirectoryLoadResult.Failed)
        assertSame(refreshError, (result as DirectoryLoadResult.Failed).error)
    }
}
