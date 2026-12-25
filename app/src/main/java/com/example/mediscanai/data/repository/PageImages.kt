package com.example.mediscanai.data.repository

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

/** Applies the rotation the user chose, so stored pages are always upright. */
internal fun uprightJpeg(file: File, rotationDegrees: Int): ByteArray {
    if (rotationDegrees % 360 == 0) return file.readBytes()
    val source = BitmapFactory.decodeFile(file.path) ?: throw IOException("Unreadable page")
    val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
    val rotated = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    return ByteArrayOutputStream().also { rotated.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
}
