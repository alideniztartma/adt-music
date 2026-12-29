package com.alideniz.adtmusic.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build

/**
 * Seçilen fotoğrafı, uzun kenarı en az [target] piksel kalacak biçimde küçülterek okur.
 * Telefonla dik çekilen fotoğraf yan durmasın diye dosyadaki yön bilgisi uygulanır.
 */
fun readPhoto(context: Context, uri: Uri, target: Int): Bitmap? {
    if (Build.VERSION.SDK_INT >= 28) return ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        decoder.setTargetSampleSize(photoSample(maxOf(info.size.width, info.size.height), target))
    }
    fun open() = context.contentResolver.openInputStream(uri)
    val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    open()?.use { BitmapFactory.decodeStream(it, null, size) }
    val bmp = open()?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = photoSample(maxOf(size.outWidth, size.outHeight), target) }) } ?: return null
    val turn = when (open()?.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 0) }) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> return bmp
    }
    return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(turn) }, true)
}

/** İkinin katı küçültme oranı: küçük fotoğraf hiç küçültülmez (eskiden 4'te 1'e inip bulanıklaşıyordu). */
internal fun photoSample(longSide: Int, target: Int): Int {
    var n = 1
    while (longSide / (n * 2) >= target) n *= 2
    return n
}
