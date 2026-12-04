package ro.tozma.warehouses

internal data class Warehouse(
    val name: String,
    val address: String,
    val area: String,
    val description: String,
    val mapUrl: String,
    val verified: Boolean,
)

internal data class Directory(
    val updatedAt: String,
    val warehouses: List<Warehouse>,
)

internal sealed interface DirectoryLoadResult {
    data class Loaded(
        val directory: Directory,
        val fromCache: Boolean,
        val refreshError: Exception? = null,
    ) : DirectoryLoadResult

    data class Failed(val error: Exception) : DirectoryLoadResult
}

internal fun loadDirectory(
    download: () -> Directory,
    readCache: () -> Directory?,
): DirectoryLoadResult =
    try {
        DirectoryLoadResult.Loaded(download(), fromCache = false)
    } catch (error: Exception) {
        val cachedDirectory = try {
            readCache()
        } catch (_: Exception) {
            null
        }
        if (cachedDirectory != null) {
            DirectoryLoadResult.Loaded(cachedDirectory, fromCache = true, refreshError = error)
        } else {
            DirectoryLoadResult.Failed(error)
        }
    }
