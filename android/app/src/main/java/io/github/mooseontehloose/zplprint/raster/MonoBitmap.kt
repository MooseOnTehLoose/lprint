package io.github.mooseontehloose.zplprint.raster

/**
 * A 1-bit label image. Each row is [bytesPerRow] bytes, most significant bit
 * first, and a set bit prints black. (ZPL's ^GF uses the same convention;
 * TSPL's BITMAP is the inverse, so its encoder flips the bits.)
 */
class MonoBitmap(val width: Int, val height: Int) {
    val bytesPerRow = (width + 7) / 8
    val data = ByteArray(bytesPerRow * height)

    fun setBlack(x: Int, y: Int) {
        val i = y * bytesPerRow + (x ushr 3)
        data[i] = (data[i].toInt() or (0x80 ushr (x and 7))).toByte()
    }

    fun isBlack(x: Int, y: Int): Boolean =
        data[y * bytesPerRow + (x ushr 3)].toInt() and (0x80 ushr (x and 7)) != 0
}
