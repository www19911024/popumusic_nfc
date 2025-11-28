package com.popumusic.nfc

import android.graphics.Color
import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.Tag
import android.nfc.tech.Ndef
import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

object NFCReader {

    private const val TAG = "NFC读卡器"

    data class NFCTagInfo(
        val serialNumber: String,
        val bleAddress: String,
        val timestamp: String,
        val qrColor: Int
    )

    fun readTag(tag: Tag): NFCTagInfo {
        Log.d(TAG, "========== 开始读取NFC标签 ==========")

        // 读取序列号
        val serialBytes = tag.id
        Log.d(TAG, "原始序列号字节长度: ${serialBytes.size}")
        Log.d(TAG, "原始序列号数据: ${serialBytes.joinToString(" ") { "%02X".format(it) }}")

        val serialNumber = bytesToHexWithColon(serialBytes)
        Log.d(TAG, "序列号: $serialNumber")

        // 读取Bluetooth LE OOB数据
        var bleAddress = "未找到"

        try {
            val ndef = Ndef.get(tag)
            if (ndef != null) {
                Log.d(TAG, "发现NDEF标签")
                ndef.connect()
                val ndefMessage = ndef.ndefMessage
                if (ndefMessage != null) {
                    Log.d(TAG, "NDEF消息包含 ${ndefMessage.records.size} 条记录")
                    val bleAddressBytes = parseBluetoothLeOob(ndefMessage)
                    if (bleAddressBytes != null) {
                        bleAddress = bytesToHexWithColon(bleAddressBytes)
                        Log.d(TAG, "蓝牙设备地址: $bleAddress")
                    } else {
                        Log.w(TAG, "未找到Bluetooth LE OOB数据")
                    }
                } else {
                    Log.w(TAG, "NDEF消息为空")
                }
                ndef.close()
            } else {
                Log.w(TAG, "标签不支持NDEF")
            }
        } catch (e: Exception) {
            Log.e(TAG, "读取NDEF数据时出错", e)
        }

        // 生成时间戳
        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
        val timestamp = dateFormat.format(Date())
        Log.d(TAG, "时间戳: $timestamp")

        // 生成随机RGB颜色
        val randomColor = Color.rgb(
            Random.nextInt(50, 200),  // R: 50-200，避免太暗或太亮
            Random.nextInt(50, 200),  // G: 50-200
            Random.nextInt(50, 200)   // B: 50-200
        )
        Log.d(TAG, "二维码颜色: #${String.format("%06X", 0xFFFFFF and randomColor)}")

        Log.d(TAG, "========== 读取完成 ==========")

        return NFCTagInfo(
            serialNumber = serialNumber,
            bleAddress = bleAddress,
            timestamp = timestamp,
            qrColor = randomColor
        )
    }

    private fun parseBluetoothLeOob(ndefMessage: NdefMessage): ByteArray? {
        ndefMessage.records.forEachIndexed { index, record ->
            Log.d(TAG, "记录 $index:")
            Log.d(TAG, "  TNF: ${record.tnf}")
            Log.d(TAG, "  Type: ${String(record.type)}")
            Log.d(TAG, "  Payload长度: ${record.payload.size}")

            // 检查是否为Bluetooth LE OOB记录
            val mimeType = String(record.type)
            if (record.tnf == NdefRecord.TNF_MIME_MEDIA &&
                mimeType == "application/vnd.bluetooth.le.oob") {
                Log.d(TAG, "找到Bluetooth LE OOB记录")
                return parseBluetoothAddress(record.payload)
            }

            // 也检查其他可能的蓝牙类型
            if (mimeType.contains("bluetooth", ignoreCase = true)) {
                Log.d(TAG, "找到蓝牙相关记录: $mimeType")
                return parseBluetoothAddress(record.payload)
            }
        }
        return null
    }

    private fun parseBluetoothAddress(payload: ByteArray): ByteArray? {
        Log.d(TAG, "解析蓝牙地址，Payload: ${payload.joinToString(" ") { "%02X".format(it) }}")

        // Bluetooth LE OOB数据结构:
        // AD (Advertising Data) 结构: [长度][类型][数据...]
        // 蓝牙地址在类型为 0x1B (LE Bluetooth Device Address) 的AD结构中
        // 例如: 08 1B DD FD AE E0 88 98
        //       ^  ^  ^--------------^
        //       |  |  6字节蓝牙地址
        //       |  类型 0x1B
        //       长度 8

        try {
            var offset = 0

            while (offset < payload.size) {
                if (offset + 1 >= payload.size) break

                val length = payload[offset].toInt() and 0xFF
                val type = payload[offset + 1].toInt() and 0xFF

                Log.d(TAG, "AD结构 - 偏移: $offset, 长度: $length, 类型: 0x${"%02X".format(type)}")

                if (length == 0) break

                // 0x1B = LE Bluetooth Device Address
                if (type == 0x1B && length >= 7) {
                    // 地址是6字节，从offset+2开始
                    val address = payload.copyOfRange(offset + 2, offset + 2 + 6)
                    Log.d(TAG, "找到蓝牙地址(原始): ${address.joinToString(":") { "%02X".format(it) }}")
                    return address
                }

                offset += length + 1
            }

            Log.w(TAG, "未找到类型0x1B的AD结构")

        } catch (e: Exception) {
            Log.e(TAG, "解析蓝牙地址时出错", e)
        }

        return null
    }

    private fun bytesToHexWithColon(bytes: ByteArray): String {
        if (bytes.isEmpty()) return "无数据"
        return bytes.joinToString(":") { "%02X".format(it) }
    }
}
