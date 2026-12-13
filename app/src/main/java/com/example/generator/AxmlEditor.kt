package com.example.generator

import com.example.data.AppOrientation
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Patches compiled Android Binary XML (AndroidManifest.xml) and resources.arsc
 * so each generated APK gets its own unique packageName, appName, versionCode,
 * versionName, and screenOrientation.
 */
object AxmlEditor {

    private const val CHUNK_AXML_FILE = 0x0003
    private const val CHUNK_STRING_POOL = 0x0001
    private const val CHUNK_RESOURCE_IDS = 0x0180
    private const val CHUNK_START_ELEMENT = 0x0102

    private const val ATTR_VERSION_CODE = 0x0101021b
    private const val ATTR_SCREEN_ORIENTATION = 0x0101001e

    private const val RES_TABLE_TYPE = 0x0002
    private const val RES_TABLE_PACKAGE_TYPE = 0x0200

    fun patchManifest(
        axmlBytes: ByteArray,
        newPackageName: String,
        newAppName: String,
        newVersionName: String,
        newVersionCode: Int,
        orientation: AppOrientation
    ): ByteArray {
        val buf = ByteBuffer.wrap(axmlBytes).order(ByteOrder.LITTLE_ENDIAN)
        val rootType = buf.getShort(0).toInt() and 0xFFFF
        val rootHeaderSize = buf.getShort(2).toInt() and 0xFFFF
        require(rootType == CHUNK_AXML_FILE) { "Invalid AXML root chunk: $rootType" }

        // 1. Parse StringPool chunk immediately after root header
        val spOffset = rootHeaderSize
        val spType = buf.getShort(spOffset).toInt() and 0xFFFF
        val spHeaderSize = buf.getShort(spOffset + 2).toInt() and 0xFFFF
        val spChunkSize = buf.getInt(spOffset + 4)
        require(spType == CHUNK_STRING_POOL) { "Expected StringPool chunk at $spOffset" }

        val stringCount = buf.getInt(spOffset + 8)
        val styleCount = buf.getInt(spOffset + 12)
        val flags = buf.getInt(spOffset + 16)
        val stringsStart = buf.getInt(spOffset + 20)
        val isUtf8 = (flags and 0x100) != 0

        val strings = MutableList(stringCount) { idx ->
            val strRelOffset = buf.getInt(spOffset + spHeaderSize + idx * 4)
            readPoolString(axmlBytes, spOffset + stringsStart + strRelOffset, isUtf8)
        }

        // Replace template placeholder strings in-place
        val replacements = mapOf(
            "com.web2apk.runtime.placeholder" to newPackageName,
            "Web2APK App" to newAppName,
            "1.0.0" to newVersionName
        )
        for (i in strings.indices) {
            replacements[strings[i]]?.let { strings[i] = it }
        }

        // Rebuild StringPool chunk (UTF-16LE, styleCount = 0)
        val newStringPool = buildUtf16StringPool(strings, styleCount)

        // 2. Copy remaining chunks after StringPool and patch integer attributes (versionCode, screenOrientation)
        val tailOffset = spOffset + spChunkSize
        val tailBytes = axmlBytes.copyOfRange(tailOffset, axmlBytes.size)
        val orientationInt = when (orientation) {
            AppOrientation.PORTRAIT -> 1
            AppOrientation.LANDSCAPE -> 0
            AppOrientation.SENSOR -> 10
        }
        patchStartElementAttributes(tailBytes, newVersionCode, orientationInt)

        // 3. Reassemble AXML with updated root fileSize
        val totalSize = rootHeaderSize + newStringPool.size + tailBytes.size
        val out = ByteArray(totalSize)
        val outBuf = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
        outBuf.putShort(CHUNK_AXML_FILE.toShort())
        outBuf.putShort(rootHeaderSize.toShort())
        outBuf.putInt(totalSize)
        System.arraycopy(newStringPool, 0, out, rootHeaderSize, newStringPool.size)
        System.arraycopy(tailBytes, 0, out, rootHeaderSize + newStringPool.size, tailBytes.size)
        return out
    }

    /**
     * Patches the 256-byte fixed UTF-16LE package name inside resources.arsc's
     * RES_TABLE_PACKAGE_TYPE chunk so it matches the new AndroidManifest package.
     */
    fun patchResourcesArsc(arscBytes: ByteArray, newPackageName: String): ByteArray {
        val copy = arscBytes.copyOf()
        val buf = ByteBuffer.wrap(copy).order(ByteOrder.LITTLE_ENDIAN)
        val rootType = buf.getShort(0).toInt() and 0xFFFF
        val rootHeaderSize = buf.getShort(2).toInt() and 0xFFFF
        if (rootType != RES_TABLE_TYPE) return copy

        var pos = rootHeaderSize
        while (pos + 8 <= copy.size) {
            val type = buf.getShort(pos).toInt() and 0xFFFF
            val chunkSize = buf.getInt(pos + 4)
            if (chunkSize <= 0 || pos + chunkSize > copy.size) break
            if (type == RES_TABLE_PACKAGE_TYPE && pos + 12 + 256 <= copy.size) {
                // Package name field starts at pos + 12 (uint16_t name[128] = 256 bytes)
                val nameOffset = pos + 12
                for (i in 0 until 256) copy[nameOffset + i] = 0
                val trimmed = newPackageName.take(127)
                for (i in trimmed.indices) {
                    val ch = trimmed[i].code
                    copy[nameOffset + i * 2] = (ch and 0xFF).toByte()
                    copy[nameOffset + i * 2 + 1] = ((ch ushr 8) and 0xFF).toByte()
                }
                break
            }
            pos += chunkSize
        }
        return copy
    }

    private fun patchStartElementAttributes(
        tailBytes: ByteArray,
        newVersionCode: Int,
        orientationInt: Int
    ) {
        val buf = ByteBuffer.wrap(tailBytes).order(ByteOrder.LITTLE_ENDIAN)
        var resourceIds = IntArray(0)
        var pos = 0

        while (pos + 8 <= tailBytes.size) {
            val type = buf.getShort(pos).toInt() and 0xFFFF
            val headerSize = buf.getShort(pos + 2).toInt() and 0xFFFF
            val chunkSize = buf.getInt(pos + 4)
            if (chunkSize <= 0 || pos + chunkSize > tailBytes.size) break

            if (type == CHUNK_RESOURCE_IDS) {
                val count = (chunkSize - headerSize) / 4
                resourceIds = IntArray(count) { i -> buf.getInt(pos + headerSize + i * 4) }
            } else if (type == CHUNK_START_ELEMENT && resourceIds.isNotEmpty()) {
                // StartElement body starts at pos + headerSize:
                // 0: ns (4), 4: name (4), 8: attrStart (2), 10: attrSize (2), 12: attrCount (2)
                val body = pos + headerSize
                val attrStart = buf.getShort(body + 8).toInt() and 0xFFFF
                val attrSize = buf.getShort(body + 10).toInt() and 0xFFFF
                val attrCount = buf.getShort(body + 12).toInt() and 0xFFFF
                val attrsBase = body + attrStart

                for (i in 0 until attrCount) {
                    val attrPos = attrsBase + i * attrSize
                    if (attrPos + 20 > pos + chunkSize) break
                    val nameIdx = buf.getInt(attrPos + 4)
                    val resId = if (nameIdx in resourceIds.indices) resourceIds[nameIdx] else 0
                    // Res_value starts at attrPos + 12: size(2), res0(1), dataType(1), data(4)
                    if (resId == ATTR_VERSION_CODE) {
                        buf.putInt(attrPos + 16, newVersionCode)
                    } else if (resId == ATTR_SCREEN_ORIENTATION) {
                        buf.putInt(attrPos + 16, orientationInt)
                    }
                }
            }
            pos += chunkSize
        }
    }

    private fun readPoolString(bytes: ByteArray, offset: Int, isUtf8: Boolean): String {
        var p = offset
        return if (isUtf8) {
            val firstCharLen = bytes[p++].toInt() and 0xFF
            if ((firstCharLen and 0x80) != 0) p++
            var byteLen = bytes[p++].toInt() and 0xFF
            if ((byteLen and 0x80) != 0) {
                byteLen = ((byteLen and 0x7F) shl 8) or (bytes[p++].toInt() and 0xFF)
            }
            String(bytes, p, byteLen, Charsets.UTF_8)
        } else {
            val lo = bytes[p].toInt() and 0xFF
            val hi = bytes[p + 1].toInt() and 0xFF
            var charLen = lo or (hi shl 8)
            p += 2
            if ((charLen and 0x8000) != 0) {
                val lo2 = bytes[p].toInt() and 0xFF
                val hi2 = bytes[p + 1].toInt() and 0xFF
                charLen = ((charLen and 0x7FFF) shl 16) or (lo2 or (hi2 shl 8))
                p += 2
            }
            String(bytes, p, charLen * 2, Charsets.UTF_16LE)
        }
    }

    private fun buildUtf16StringPool(strings: List<String>, styleCount: Int): ByteArray {
        val headerSize = 28
        val offsetsTableSize = strings.size * 4
        val stringsStart = headerSize + offsetsTableSize

        val offsets = IntArray(strings.size)
        val dataOut = ByteArrayOutputStream()

        for (i in strings.indices) {
            offsets[i] = dataOut.size()
            val s = strings[i]
            val len = s.length
            if (len > 0x7FFF) {
                val hiWord = (len ushr 16) or 0x8000
                val loWord = len and 0xFFFF
                dataOut.write(hiWord and 0xFF)
                dataOut.write((hiWord ushr 8) and 0xFF)
                dataOut.write(loWord and 0xFF)
                dataOut.write((loWord ushr 8) and 0xFF)
            } else {
                dataOut.write(len and 0xFF)
                dataOut.write((len ushr 8) and 0xFF)
            }
            dataOut.write(s.toByteArray(Charsets.UTF_16LE))
            // UTF-16LE null terminator
            dataOut.write(0)
            dataOut.write(0)
        }

        // Pad string data to 4-byte boundary
        while (dataOut.size() % 4 != 0) {
            dataOut.write(0)
        }

        val strData = dataOut.toByteArray()
        val chunkSize = stringsStart + strData.size
        val result = ByteArray(chunkSize)
        val buf = ByteBuffer.wrap(result).order(ByteOrder.LITTLE_ENDIAN)

        buf.putShort(CHUNK_STRING_POOL.toShort())
        buf.putShort(headerSize.toShort())
        buf.putInt(chunkSize)
        buf.putInt(strings.size)
        buf.putInt(styleCount)
        buf.putInt(0) // flags = 0 (UTF-16LE)
        buf.putInt(stringsStart)
        buf.putInt(0) // stylesStart = 0
        for (off in offsets) {
            buf.putInt(off)
        }
        System.arraycopy(strData, 0, result, stringsStart, strData.size)
        return result
    }
}
