package com.imageconverter.app.core

enum class OutFormat(
    val label: String,
    val ext: String,
    val mime: String,
    val lossy: Boolean,
    val hasAlpha: Boolean,
) {
    JPEG("JPEG", "jpg", "image/jpeg", true, false),
    PNG("PNG", "png", "image/png", false, true),
    WEBP("WebP", "webp", "image/webp", true, true),
    WEBP_LOSSLESS("WebP Lossless", "webp", "image/webp", false, true),
    AVIF("AVIF", "avif", "image/avif", true, true),
    HEIC("HEIC", "heic", "image/heic", true, true),
    JXL("JPEG XL", "jxl", "image/jxl", true, true),
    BMP("BMP", "bmp", "image/bmp", false, false),
    TIFF("TIFF", "tiff", "image/tiff", false, true),
    ICO("ICO", "ico", "image/x-icon", false, true),
    QOI("QOI", "qoi", "image/qoi", false, true),
    PDF("PDF", "pdf", "application/pdf", false, false);

    val isDocument: Boolean get() = this == PDF
}
