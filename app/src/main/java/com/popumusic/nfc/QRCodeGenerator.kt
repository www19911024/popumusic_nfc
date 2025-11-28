package com.popumusic.nfc

import android.graphics.Bitmap
import android.graphics.Color
import android.util.Log
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

object QRCodeGenerator {

    private const val TAG = "QRCodeGenerator"

    fun generateQRCode(
        content: String,
        width: Int = 512,
        height: Int = 512,
        foregroundColor: Int = Color.BLACK
    ): Bitmap? {
        return try {
            Log.d(TAG, "开始生成二维码，内容: $content, 尺寸: ${width}x${height}, 颜色: #${String.format("%06X", 0xFFFFFF and foregroundColor)}")

            val hints = hashMapOf<EncodeHintType, Any>().apply {
                put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.H)
                put(EncodeHintType.CHARACTER_SET, "UTF-8")
                put(EncodeHintType.MARGIN, 1)
            }

            val writer = QRCodeWriter()
            val bitMatrix = writer.encode(content, BarcodeFormat.QR_CODE, width, height, hints)

            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.RGB_565)
            for (x in 0 until width) {
                for (y in 0 until height) {
                    bitmap.setPixel(x, y, if (bitMatrix[x, y]) foregroundColor else Color.WHITE)
                }
            }

            Log.d(TAG, "二维码生成成功")
            bitmap
        } catch (e: Exception) {
            Log.e(TAG, "生成二维码时出错", e)
            null
        }
    }
}
