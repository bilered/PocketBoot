package com.pocketboot.app

enum class MultiBootSpaceStatus { OK, LOW, INSUFFICIENT }

data class MultiBootSpaceAssessment(
    val status: MultiBootSpaceStatus,
    val isoBytes: Long,
    val freeBytes: Long,
    val message: String
) {
    val shouldWarn: Boolean get() = status != MultiBootSpaceStatus.OK
}

/**
 * Pure-JVM helper for pre-checking whether a queued/selected ISO will fit inside
 * the user's target Multi-Boot .img before spending bandwidth downloading it.
 */
object MultiBootSpaceChecker {

    private const val SAFETY_HEADROOM_BYTES = 128L * 1024L * 1024L // 128 MB FAT/exFAT overhead

    fun assessSpace(isoBytes: Long, targetFreeBytes: Long): MultiBootSpaceAssessment {
        if (isoBytes <= 0L || targetFreeBytes < 0L) {
            return MultiBootSpaceAssessment(MultiBootSpaceStatus.OK, isoBytes, targetFreeBytes, "")
        }
        val needed = isoBytes + SAFETY_HEADROOM_BYTES
        return when {
            targetFreeBytes < isoBytes -> MultiBootSpaceAssessment(
                status = MultiBootSpaceStatus.INSUFFICIENT,
                isoBytes = isoBytes,
                freeBytes = targetFreeBytes,
                message = "Target Multi-Boot drive only has ${StorageFormatters.formatBytes(targetFreeBytes)} free — ISO is ${StorageFormatters.formatBytes(isoBytes)}. It will stay in your folder after download."
            )
            targetFreeBytes < needed -> MultiBootSpaceAssessment(
                status = MultiBootSpaceStatus.LOW,
                isoBytes = isoBytes,
                freeBytes = targetFreeBytes,
                message = "Tight space on Multi-Boot drive (${StorageFormatters.formatBytes(targetFreeBytes)} free for ${StorageFormatters.formatBytes(isoBytes)} ISO)."
            )
            else -> MultiBootSpaceAssessment(
                status = MultiBootSpaceStatus.OK,
                isoBytes = isoBytes,
                freeBytes = targetFreeBytes,
                message = ""
            )
        }
    }
}
