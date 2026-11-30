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
    ICO("ICO", "ico", 24),
    WBMP("WBMP", "wbmp", 24),
    TIFF("TIFF/DNG", "tif", 24),
    HEIF("HEIF/HEIC", "heic", 28),
    AVIF("AVIF", "avif", 31),
    UNKNOWN("Platform Image", "img", 24);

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
        // Windows ICO / CUR magic bytes: 00 00 01 00 (or 02 00)
        if (headerBytes.size >= 4 &&
            headerBytes[0] == 0x00.toByte() &&
            headerBytes[1] == 0x00.toByte() &&
            (headerBytes[2] == 0x01.toByte() || headerBytes[2] == 0x02.toByte()) &&
            headerBytes[3] == 0x00.toByte()
        ) {
            return DetectedImageFormat.ICO
        }
        // TIFF / DNG little-endian (II 42 00) or big-endian (MM 00 42)
        if (headerBytes.size >= 4 &&
            ((headerBytes[0] == 'I'.code.toByte() && headerBytes[1] == 'I'.code.toByte() &&
                headerBytes[2] == 0x2A.toByte() && headerBytes[3] == 0x00.toByte()) ||
                (headerBytes[0] == 'M'.code.toByte() && headerBytes[1] == 'M'.code.toByte() &&
                    headerBytes[2] == 0x00.toByte() && headerBytes[3] == 0x2A.toByte()))
        ) {
            return DetectedImageFormat.TIFF
        }
        // ISO BMFF / HEIF / AVIF box ('ftyp' at byte 4)
        if (headerBytes.size >= 12 &&
            headerBytes[4] == 'f'.code.toByte() &&
            headerBytes[5] == 't'.code.toByte() &&
            headerBytes[6] == 'y'.code.toByte() &&
            headerBytes[7] == 'p'.code.toByte()
        ) {
            val brand = String(headerBytes, 8, 4, Charsets.US_ASCII)
            return when (brand) {
                "avif", "avis", "av01" -> DetectedImageFormat.AVIF
                "heic", "heix", "hevc", "hevx", "heif", "heim", "heis", "mif1", "msf1" -> DetectedImageFormat.HEIF
                else -> classifyByMimeFallback(mimeType)
            }
        }
        return classifyByMimeFallback(mimeType)
    }

    fun resolveFormatWithDecoderMime(
        initial: DetectedImageFormat,
        decoderMime: String?
    ): DetectedImageFormat {
        if (initial != DetectedImageFormat.UNKNOWN) return initial
        return classifyByMimeFallback(decoderMime)
    }

    /**
     * Never block platform decoder probing solely from header/MIME/filename inspection:
     * Android's ImageDecoder / BitmapFactory (and OEM codecs) support additional formats and
     * extensionless or misnamed files. Actual unsupported/corrupt files fail cleanly during decode.
     */
    fun shouldAttemptPlatformDecode(@Suppress("UNUSED_PARAMETER") format: DetectedImageFormat, @Suppress("UNUSED_PARAMETER") sdkInt: Int): Boolean = true

    private fun classifyByMimeFallback(mimeType: String?): DetectedImageFormat {
        val m = mimeType?.lowercase()?.trim() ?: return DetectedImageFormat.UNKNOWN
        if (m.isEmpty() || m == "application/octet-stream" || m == "*/*") {
            return DetectedImageFormat.UNKNOWN
        }
        return when {
            m.contains("jpeg") || m.contains("jpg") -> DetectedImageFormat.JPEG
            m.contains("png") -> DetectedImageFormat.PNG
            m.contains("webp") -> DetectedImageFormat.WEBP
            m.contains("heic") || m.contains("heif") -> DetectedImageFormat.HEIF
            m.contains("avif") -> DetectedImageFormat.AVIF
            m.contains("gif") -> DetectedImageFormat.GIF
            m.contains("wbmp") -> DetectedImageFormat.WBMP
            m.contains("bmp") -> DetectedImageFormat.BMP
            m.contains("icon") || m.contains("ico") -> DetectedImageFormat.ICO
            m.contains("tiff") || m.contains("dng") -> DetectedImageFormat.TIFF
            else -> DetectedImageFormat.UNKNOWN
        }
    }

    fun unsupportedReasonOrNull(format: DetectedImageFormat, sdkInt: Int): String? {
        return when {
            format == DetectedImageFormat.UNKNOWN ->
                "Unrecognized or corrupted image stream."
            format == DetectedImageFormat.HEIF && sdkInt < 28 ->
                "HEIF/HEIC decoding failed; full platform support requires Android 9 (API 28) or higher."
            format == DetectedImageFormat.AVIF && sdkInt < 31 ->
                "AVIF decoding failed; full platform support requires Android 12 (API 31) or higher."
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
