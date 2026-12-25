package com.example.mediscanai.data.document

enum class DocumentFormat {
    PDF, IMAGE;

    companion object {
        const val HEADER_BYTES = 12

        /** Decided from the file's content; names and MIME types supplied by other apps can be wrong. */
        fun detect(header: ByteArray): DocumentFormat? {
            fun at(offset: Int, text: String) =
                header.size >= offset + text.length && text.indices.all { header[offset + it] == text[it].code.toByte() }
            fun byte(i: Int) = header.getOrNull(i)?.toInt()?.and(0xFF)
            return when {
                at(0, "%PDF-") -> PDF
                byte(0) == 0xFF && byte(1) == 0xD8 && byte(2) == 0xFF -> IMAGE // JPEG
                byte(0) == 0x89 && at(1, "PNG") -> IMAGE
                at(0, "RIFF") && at(8, "WEBP") -> IMAGE
                at(4, "ftyp") && listOf("heic", "heix", "mif1", "msf1", "heif").any { at(8, it) } -> IMAGE
                else -> null
            }
        }
    }
}
