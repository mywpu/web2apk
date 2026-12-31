package com.example.generator

import com.example.data.AppOrientation
import java.io.ByteArrayOutputStream

/**
 * Pure-Kotlin Protobuf wire editor for Android App Bundle (.aab) proto-format entries:
 * - base/manifest/AndroidManifest.xml (aapt.pb.XmlNode)
 * - base/resources.pb (aapt.pb.ResourceTable)
 * - BundleConfig.pb (android.bundle.BundleConfig)
 */
object ProtoBundleEditor {

    private const val WIRE_VARINT = 0
    private const val WIRE_FIXED64 = 1
    private const val WIRE_LEN = 2
    private const val WIRE_FIXED32 = 5

    private const val RES_ID_LABEL = 0x01010001
    private const val RES_ID_SCREEN_ORIENTATION = 0x0101001e
    private const val RES_ID_VERSION_CODE = 0x0101021b
    private const val RES_ID_VERSION_NAME = 0x0101021c

    private data class Field(
        val fieldNumber: Int,
        val wireType: Int,
        val varint: Long = 0L,
        val bytes: ByteArray = ByteArray(0)
    )

    fun patchProtoManifest(
        protoManifestBytes: ByteArray,
        newPackageName: String,
        newAppName: String,
        newVersionName: String,
        newVersionCode: Int,
        orientation: AppOrientation
    ): ByteArray {
        val orientationInt = when (orientation) {
            AppOrientation.PORTRAIT -> 1
            AppOrientation.LANDSCAPE -> 0
            AppOrientation.SENSOR -> 10
        }
        return rewriteXmlNode(
            data = protoManifestBytes,
            newPackageName = newPackageName,
            newAppName = newAppName,
            newVersionName = newVersionName,
            newVersionCode = newVersionCode,
            orientationInt = orientationInt,
            orientationStr = orientation.manifestValue
        )
    }

    fun patchProtoResources(
        protoResourcesBytes: ByteArray,
        newPackageName: String
    ): ByteArray {
        val fields = parseFields(protoResourcesBytes)
        val out = ByteArrayOutputStream()
        for (f in fields) {
            if (f.fieldNumber == 2 && f.wireType == WIRE_LEN) {
                // aapt.pb.Package
                val pkgFields = parseFields(f.bytes)
                val pkgOut = ByteArrayOutputStream()
                for (pf in pkgFields) {
                    if (pf.fieldNumber == 2 && pf.wireType == WIRE_LEN) {
                        writeBytesField(pkgOut, 2, newPackageName.toByteArray(Charsets.UTF_8))
                    } else {
                        writeField(pkgOut, pf)
                    }
                }
                writeBytesField(out, 2, pkgOut.toByteArray())
            } else {
                writeField(out, f)
            }
        }
        return out.toByteArray()
    }

    /**
     * Builds a valid protobuf android.bundle.BundleConfig (BundleConfig.pb).
     */
    fun buildBundleConfigPb(): ByteArray {
        // Bundletool { version (f2) = "1.17.2" }
        val bundletool = ByteArrayOutputStream().apply {
            writeBytesField(this, 2, "1.17.2".toByteArray(Charsets.UTF_8))
        }.toByteArray()

        // SplitsConfig { split_dimension (f1): ABI(1), SCREEN_DENSITY(2), LANGUAGE(3) }
        val splitsConfig = ByteArrayOutputStream().apply {
            for (dim in intArrayOf(1, 2, 3)) {
                val sd = ByteArrayOutputStream().apply {
                    writeVarintField(this, 1, dim.toLong())
                }.toByteArray()
                writeBytesField(this, 1, sd)
            }
        }.toByteArray()

        // Optimizations { splits_config (f1) }
        val optimizations = ByteArrayOutputStream().apply {
            writeBytesField(this, 1, splitsConfig)
        }.toByteArray()

        // BundleConfig { bundletool (f1), optimizations (f2) }
        return ByteArrayOutputStream().apply {
            writeBytesField(this, 1, bundletool)
            writeBytesField(this, 2, optimizations)
        }.toByteArray()
    }

    private fun rewriteXmlNode(
        data: ByteArray,
        newPackageName: String,
        newAppName: String,
        newVersionName: String,
        newVersionCode: Int,
        orientationInt: Int,
        orientationStr: String
    ): ByteArray {
        val fields = parseFields(data)
        val out = ByteArrayOutputStream()
        for (f in fields) {
            if (f.fieldNumber == 1 && f.wireType == WIRE_LEN) {
                val rewrittenElem = rewriteXmlElement(
                    data = f.bytes,
                    newPackageName = newPackageName,
                    newAppName = newAppName,
                    newVersionName = newVersionName,
                    newVersionCode = newVersionCode,
                    orientationInt = orientationInt,
                    orientationStr = orientationStr
                )
                writeBytesField(out, 1, rewrittenElem)
            } else {
                writeField(out, f)
            }
        }
        return out.toByteArray()
    }

    private fun rewriteXmlElement(
        data: ByteArray,
        newPackageName: String,
        newAppName: String,
        newVersionName: String,
        newVersionCode: Int,
        orientationInt: Int,
        orientationStr: String
    ): ByteArray {
        val fields = parseFields(data)
        val out = ByteArrayOutputStream()
        for (f in fields) {
            when {
                f.fieldNumber == 4 && f.wireType == WIRE_LEN -> {
                    // XmlAttribute
                    val rewrittenAttr = rewriteXmlAttribute(
                        data = f.bytes,
                        newPackageName = newPackageName,
                        newAppName = newAppName,
                        newVersionName = newVersionName,
                        newVersionCode = newVersionCode,
                        orientationInt = orientationInt,
                        orientationStr = orientationStr
                    )
                    writeBytesField(out, 4, rewrittenAttr)
                }
                f.fieldNumber == 5 && f.wireType == WIRE_LEN -> {
                    // Child XmlNode
                    val rewrittenChild = rewriteXmlNode(
                        data = f.bytes,
                        newPackageName = newPackageName,
                        newAppName = newAppName,
                        newVersionName = newVersionName,
                        newVersionCode = newVersionCode,
                        orientationInt = orientationInt,
                        orientationStr = orientationStr
                    )
                    writeBytesField(out, 5, rewrittenChild)
                }
                else -> writeField(out, f)
            }
        }
        return out.toByteArray()
    }

    private fun rewriteXmlAttribute(
        data: ByteArray,
        newPackageName: String,
        newAppName: String,
        newVersionName: String,
        newVersionCode: Int,
        orientationInt: Int,
        orientationStr: String
    ): ByteArray {
        val fields = parseFields(data)
        val attrName = fields.firstOrNull { it.fieldNumber == 2 && it.wireType == WIRE_LEN }
            ?.bytes?.toString(Charsets.UTF_8).orEmpty()
        val attrValue = fields.firstOrNull { it.fieldNumber == 3 && it.wireType == WIRE_LEN }
            ?.bytes?.toString(Charsets.UTF_8).orEmpty()
        val resId = fields.firstOrNull { it.fieldNumber == 5 && it.wireType == WIRE_VARINT }
            ?.varint?.toInt() ?: 0

        val isPackageAttr = attrName == "package" && attrValue == "com.web2apk.runtime.placeholder"
        val isVersionCodeAttr = resId == RES_ID_VERSION_CODE || attrName == "versionCode"
        val isVersionNameAttr = resId == RES_ID_VERSION_NAME || attrName == "versionName"
        val isLabelAttr = (resId == RES_ID_LABEL || attrName == "label") && attrValue == "Web2APK App"
        val isOrientationAttr = resId == RES_ID_SCREEN_ORIENTATION || attrName == "screenOrientation"

        if (!isPackageAttr && !isVersionCodeAttr && !isVersionNameAttr && !isLabelAttr && !isOrientationAttr) {
            return data
        }

        val out = ByteArrayOutputStream()
        for (f in fields) {
            when {
                isPackageAttr && f.fieldNumber == 3 && f.wireType == WIRE_LEN -> {
                    writeBytesField(out, 3, newPackageName.toByteArray(Charsets.UTF_8))
                }
                isLabelAttr && f.fieldNumber == 3 && f.wireType == WIRE_LEN -> {
                    writeBytesField(out, 3, newAppName.toByteArray(Charsets.UTF_8))
                }
                isVersionNameAttr && f.fieldNumber == 3 && f.wireType == WIRE_LEN -> {
                    writeBytesField(out, 3, newVersionName.toByteArray(Charsets.UTF_8))
                }
                isVersionCodeAttr && f.fieldNumber == 3 && f.wireType == WIRE_LEN -> {
                    writeBytesField(out, 3, newVersionCode.toString().toByteArray(Charsets.UTF_8))
                }
                isVersionCodeAttr && f.fieldNumber == 6 && f.wireType == WIRE_LEN -> {
                    writeBytesField(out, 6, buildCompiledIntItem(newVersionCode))
                }
                isOrientationAttr && f.fieldNumber == 3 && f.wireType == WIRE_LEN -> {
                    writeBytesField(out, 3, orientationStr.toByteArray(Charsets.UTF_8))
                }
                isOrientationAttr && f.fieldNumber == 6 && f.wireType == WIRE_LEN -> {
                    writeBytesField(out, 6, buildCompiledIntItem(orientationInt))
                }
                else -> writeField(out, f)
            }
        }
        return out.toByteArray()
    }

    // Item { prim (f7) = Primitive { int_decimal_value (f6) = value } }
    private fun buildCompiledIntItem(value: Int): ByteArray {
        val prim = ByteArrayOutputStream().apply {
            writeVarintField(this, 6, value.toLong() and 0xFFFFFFFFL)
        }.toByteArray()
        return ByteArrayOutputStream().apply {
            writeBytesField(this, 7, prim)
        }.toByteArray()
    }

    private fun parseFields(data: ByteArray): List<Field> {
        val list = ArrayList<Field>()
        var idx = 0
        while (idx < data.size) {
            val (tag, next1) = readVarint(data, idx)
            idx = next1
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x07L).toInt()
            when (wireType) {
                WIRE_VARINT -> {
                    val (v, next2) = readVarint(data, idx)
                    idx = next2
                    list.add(Field(fieldNumber, wireType, varint = v))
                }
                WIRE_FIXED64 -> {
                    val chunk = data.copyOfRange(idx, idx + 8)
                    idx += 8
                    list.add(Field(fieldNumber, wireType, bytes = chunk))
                }
                WIRE_LEN -> {
                    val (len, next2) = readVarint(data, idx)
                    idx = next2
                    val intLen = len.toInt()
                    val chunk = data.copyOfRange(idx, idx + intLen)
                    idx += intLen
                    list.add(Field(fieldNumber, wireType, bytes = chunk))
                }
                WIRE_FIXED32 -> {
                    val chunk = data.copyOfRange(idx, idx + 4)
                    idx += 4
                    list.add(Field(fieldNumber, wireType, bytes = chunk))
                }
                else -> error("Unsupported protobuf wireType=$wireType at offset=$idx")
            }
        }
        return list
    }

    private fun readVarint(data: ByteArray, start: Int): Pair<Long, Int> {
        var result = 0L
        var shift = 0
        var i = start
        while (i < data.size) {
            val b = data[i++].toInt() and 0xFF
            result = result or ((b and 0x7F).toLong() shl shift)
            if ((b and 0x80) == 0) return result to i
            shift += 7
            require(shift < 70) { "Malformed protobuf varint" }
        }
        error("Truncated protobuf varint")
    }

    private fun writeField(out: ByteArrayOutputStream, f: Field) {
        when (f.wireType) {
            WIRE_VARINT -> writeVarintField(out, f.fieldNumber, f.varint)
            WIRE_LEN -> writeBytesField(out, f.fieldNumber, f.bytes)
            WIRE_FIXED32, WIRE_FIXED64 -> {
                writeVarint(out, ((f.fieldNumber.toLong() shl 3) or f.wireType.toLong()))
                out.write(f.bytes)
            }
        }
    }

    private fun writeVarintField(out: ByteArrayOutputStream, fieldNumber: Int, value: Long) {
        writeVarint(out, (fieldNumber.toLong() shl 3) or WIRE_VARINT.toLong())
        writeVarint(out, value)
    }

    private fun writeBytesField(out: ByteArrayOutputStream, fieldNumber: Int, bytes: ByteArray) {
        writeVarint(out, (fieldNumber.toLong() shl 3) or WIRE_LEN.toLong())
        writeVarint(out, bytes.size.toLong())
        out.write(bytes)
    }

    private fun writeVarint(out: ByteArrayOutputStream, value: Long) {
        var v = value
        while (true) {
            if ((v and 0x7FL.inv()) == 0L) {
                out.write(v.toInt())
                return
            }
            out.write(((v.toInt() and 0x7F) or 0x80))
            v = v ushr 7
        }
    }
}
