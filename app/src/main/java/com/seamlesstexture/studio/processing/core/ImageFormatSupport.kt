package com.seamlesstexture.studio.processing.core

/**
 * Pure-JVM image container inspection, API-aware decoder selection rules,
 * import queue outcome tracking, and stale-revision validation helpers.
 */
enum class DetectedImageFormat(
    val label: String,
    val extension: String,
    val minRecommendedApiForPlatformDecoder: Int
) {
    JPEG("JPEG", "jpg", 24),
    PNG("PNG", "png", 24),
    WEBP("WebP", "webp", 24),
    GIF("GIF", "gif", 24),
    BMP("BMP", "bmp", 24),
    HEIF("HEIF/HEIC", "heic", 28),
    AVIF("AVIF", "avif", 31),
    UNKNOWN("Unknown", "img", Int.MAX_VALUE);

    fun isPlatformDecodeLikelySupported(sdkInt: Int): Boolean = sdkInt >= minRecommendedApiForPlatformDecoder
}

object ImageFormatInspector {

    fun detectFromHeaderAndMime(headerBytes: ByteArray, mimeType: String? = null): DetectedImageFormat {
        if (headerBytes.size >= 3 &&
            headerBytes[0] == 0xFF.toByte() &&
            headerBytes[1] == 0xD8.toByte() &&
            headerBytes[2] == 0xFF.toByte()
        ) {
            return DetectedImageFormat.JPEG
        }
        if (headerBytes.size >= 8 &&
            headerBytes[0] == 0x89.toByte() &&
            headerBytes[1] == 0x50.toByte() &&
            headerBytes[2] == 0x4E.toByte() &&
            headerBytes[3] == 0x47.toByte()
        ) {
            return DetectedImageFormat.PNG
        }
        if (headerBytes.size >= 12 &&
            headerBytes[0] == 'R'.code.toByte() &&
            headerBytes[1] == 'I'.code.toByte() &&
            headerBytes[2] == 'F'.code.toByte() &&
            headerBytes[3] == 'F'.code.toByte() &&
            headerBytes[8] == 'W'.code.toByte() &&
            headerBytes[9] == 'E'.code.toByte() &&
            headerBytes[10] == 'B'.code.toByte() &&
            headerBytes[11] == 'P'.code.toByte()
        ) {
            return DetectedImageFormat.WEBP
        }
        if (headerBytes.size >= 6 &&
            headerBytes[0] == 'G'.code.toByte() &&
            headerBytes[1] == 'I'.code.toByte() &&
            headerBytes[2] == 'F'.code.toByte()
        ) {
            return DetectedImageFormat.GIF
        }
        if (headerBytes.size >= 2 &&
            headerBytes[0] == 'B'.code.toByte() &&
            headerBytes[1] == 'M'.code.toByte()
        ) {
            return DetectedImageFormat.BMP
        }
        if (headerBytes.size >= 12 &&
            headerBytes[4] == 'f'.code.toByte() &&
            headerBytes[5] == 't'.code.toByte() &&
            headerBytes[6] == 'y'.code.toByte() &&
            headerBytes[7] == 'p'.code.toByte()
        ) {
            val brand = String(headerBytes, 8, 4, Charsets.US_ASCII)
            return when (brand) {
                "avif", "avis" -> DetectedImageFormat.AVIF
                "heic", "heix", "hevc", "hevx", "mif1", "msf1" -> DetectedImageFormat.HEIF
                else -> classifyByMimeFallback(mimeType)
            }
        }
        return classifyByMimeFallback(mimeType)
    }

    private fun classifyByMimeFallback(mimeType: String?): DetectedImageFormat {
        val m = mimeType?.lowercase()?.trim() ?: return DetectedImageFormat.UNKNOWN
        return when {
            m.contains("jpeg") || m.contains("jpg") -> DetectedImageFormat.JPEG
            m.contains("png") -> DetectedImageFormat.PNG
            m.contains("webp") -> DetectedImageFormat.WEBP
            m.contains("heic") || m.contains("heif") -> DetectedImageFormat.HEIF
            m.contains("avif") -> DetectedImageFormat.AVIF
            m.contains("gif") -> DetectedImageFormat.GIF
            m.contains("bmp") -> DetectedImageFormat.BMP
            else -> DetectedImageFormat.UNKNOWN
        }
    }

    fun unsupportedReasonOrNull(format: DetectedImageFormat, sdkInt: Int): String? {
        return when {
            format == DetectedImageFormat.UNKNOWN ->
                "Unrecognized or corrupted image container."
            format == DetectedImageFormat.HEIF && sdkInt < 28 ->
                "HEIF/HEIC images require Android 9 (API 28) or higher on this device."
            format == DetectedImageFormat.AVIF && sdkInt < 31 ->
                "AVIF images require Android 12 (API 31) or higher on this device."
            else -> null
        }
    }
}

data class RevisionGuard(
    val sourceRevision: Long = 0L,
    val cropRevision: Long = 0L,
    val seamlessRevision: Long = 0L,
    val pbrRevision: Long = 0L
) {
    fun nextSource(): RevisionGuard = copy(
        sourceRevision = sourceRevision + 1L,
        cropRevision = cropRevision + 1L,
        seamlessRevision = seamlessRevision + 1L,
        pbrRevision = pbrRevision + 1L
    )

    fun nextCrop(): RevisionGuard = copy(
        cropRevision = cropRevision + 1L,
        seamlessRevision = seamlessRevision + 1L,
        pbrRevision = pbrRevision + 1L
    )

    fun nextSeamless(): RevisionGuard = copy(
        seamlessRevision = seamlessRevision + 1L,
        pbrRevision = pbrRevision + 1L
    )

    fun nextPbr(): RevisionGuard = copy(
        pbrRevision = pbrRevision + 1L
    )

    fun matchesSource(capturedSourceRev: Long): Boolean = sourceRevision == capturedSourceRev
    fun matchesCanonical(capturedSourceRev: Long, capturedSeamlessRev: Long): Boolean =
        sourceRevision == capturedSourceRev && seamlessRevision == capturedSeamlessRev
    fun matchesPbr(capturedSourceRev: Long, capturedPbrRev: Long): Boolean =
        sourceRevision == capturedSourceRev && pbrRevision == capturedPbrRev
}
