package com.example.generator

import java.io.ByteArrayOutputStream
import java.io.File
import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.Signature
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Pure-Kotlin cryptographic APK signer implementing:
 * 1. Self-signed RSA-2048 X.509 v3 certificate generation (persisted locally per device)
 * 2. JAR v1 signing (META-INF/MANIFEST.MF, WEB2APK.SF, PKCS#7 DER WEB2APK.RSA)
 * 3. APK Signature Scheme v2 signing (required for Android 11–16+ installation)
 */
object ApkSigner {

    private const val APK_SIG_BLOCK_V2_ID = 0x7109871a
    private const val APK_SIG_BLOCK_PADDING_ID = 0x42726577
    private const val SIGNATURE_RSA_PKCS1_V1_5_WITH_SHA256 = 0x0103
    private const val CHUNK_SIZE_BYTES = 1024 * 1024 // 1 MB
    private val APK_SIG_MAGIC = "APK Sig Block 42".toByteArray(Charsets.US_ASCII)

    data class SigningIdentity(
        val privateKey: PrivateKey,
        val publicKey: PublicKey,
        val certDer: ByteArray
    )

    fun loadOrCreateIdentity(storageDir: File): SigningIdentity {
        val keyFile = File(storageDir, "web2apk_signer_pkcs8.key")
        val pubFile = File(storageDir, "web2apk_signer_x509.pub")
        val certFile = File(storageDir, "web2apk_signer.cer")

        if (keyFile.exists() && pubFile.exists() && certFile.exists()) {
            val loaded = runCatching {
                val kf = KeyFactory.getInstance("RSA")
                val priv = kf.generatePrivate(PKCS8EncodedKeySpec(keyFile.readBytes()))
                val pub = kf.generatePublic(X509EncodedKeySpec(pubFile.readBytes()))
                val cert = certFile.readBytes()
                if (cert.isNotEmpty()) SigningIdentity(priv, pub, cert) else null
            }.getOrNull()
            if (loaded != null) return loaded
        }

        val kpg = KeyPairGenerator.getInstance("RSA")
        kpg.initialize(2048)
        val kp = kpg.generateKeyPair()
        val certDer = generateSelfSignedX509Cert(kp)

        runCatching {
            storageDir.mkdirs()
            keyFile.writeBytes(kp.private.encoded)
            pubFile.writeBytes(kp.public.encoded)
            certFile.writeBytes(certDer)
        }
        return SigningIdentity(kp.private, kp.public, certDer)
    }

    /**
     * Generates JAR v1 signature files (MANIFEST.MF, WEB2APK.SF, WEB2APK.RSA)
     * for the given map of ZIP entry paths -> uncompressed entry bytes.
     */
    fun generateV1SignatureEntries(
        entries: List<Pair<String, ByteArray>>,
        identity: SigningIdentity,
        includeApkSignedHeader: Boolean = true
    ): List<Pair<String, ByteArray>> {
        val sha256 = MessageDigest.getInstance("SHA-256")
        val manifestSb = StringBuilder()
        manifestSb.append("Manifest-Version: 1.0\r\n")
        manifestSb.append("Created-By: Web2APK\r\n\r\n")

        val sfSections = StringBuilder()

        for ((name, data) in entries) {
            val digestB64 = base64Encode(sha256.digest(data))
            val section = "Name: $name\r\nSHA-256-Digest: $digestB64\r\n\r\n"
            manifestSb.append(section)

            val sectionDigestB64 = base64Encode(sha256.digest(section.toByteArray(Charsets.UTF_8)))
            sfSections.append("Name: $name\r\nSHA-256-Digest: $sectionDigestB64\r\n\r\n")
        }

        val manifestBytes = manifestSb.toString().toByteArray(Charsets.UTF_8)
        val manifestFullDigestB64 = base64Encode(sha256.digest(manifestBytes))
        val sfHeader = buildString {
            append("Signature-Version: 1.0\r\n")
            append("Created-By: Web2APK\r\n")
            append("SHA-256-Digest-Manifest: $manifestFullDigestB64\r\n")
            if (includeApkSignedHeader) {
                append("X-Android-APK-Signed: 2\r\n")
            }
            append("\r\n")
        }
        val sfBytes = (sfHeader + sfSections.toString()).toByteArray(Charsets.UTF_8)

        val rsaSigBlock = buildPkcs7SignedData(sfBytes, identity)

        return listOf(
            "META-INF/MANIFEST.MF" to manifestBytes,
            "META-INF/WEB2APK.SF" to sfBytes,
            "META-INF/WEB2APK.RSA" to rsaSigBlock
        )
    }

    /**
     * Inserts a valid APK Signature Scheme v2 Signing Block right before the ZIP Central Directory
     * and updates the End of Central Directory (EOCD) offset.
     */
    fun applyApkSignatureSchemeV2(apkBytes: ByteArray, identity: SigningIdentity): ByteArray {
        val eocdOffset = findEocdOffset(apkBytes)
        require(eocdOffset >= 0) { "ZIP End of Central Directory not found" }

        val cdOffset = ByteBuffer.wrap(apkBytes)
            .order(ByteOrder.LITTLE_ENDIAN)
            .getInt(eocdOffset + 16)
        require(cdOffset in 1 until eocdOffset) { "Invalid Central Directory offset: $cdOffset" }

        // Compute APK Signature Scheme v2 1MB-chunked SHA-256 digest over:
        // [0, cdOffset), [cdOffset, eocdOffset), [eocdOffset, end)
        val chunkDigests = mutableListOf<ByteArray>()
        collectChunkDigests(apkBytes, 0, cdOffset, chunkDigests)
        collectChunkDigests(apkBytes, cdOffset, eocdOffset - cdOffset, chunkDigests)
        collectChunkDigests(apkBytes, eocdOffset, apkBytes.size - eocdOffset, chunkDigests)

        val topMd = MessageDigest.getInstance("SHA-256")
        topMd.update(0x5a.toByte())
        topMd.update(int32Le(chunkDigests.size))
        for (d in chunkDigests) topMd.update(d)
        val contentDigest = topMd.digest()

        // Build SignedData
        val digestEntry = lengthPrefixed32(
            concat(int32Le(SIGNATURE_RSA_PKCS1_V1_5_WITH_SHA256), lengthPrefixed32(contentDigest))
        )
        val digestsSeq = lengthPrefixed32(digestEntry)
        val certsSeq = lengthPrefixed32(lengthPrefixed32(identity.certDer))
        val additionalAttrsSeq = lengthPrefixed32(ByteArray(0))
        val signedData = concat(digestsSeq, certsSeq, additionalAttrsSeq)

        // Sign SignedData with SHA256withRSA
        val signer = Signature.getInstance("SHA256withRSA")
        signer.initSign(identity.privateKey)
        signer.update(signedData)
        val sigBytes = signer.sign()

        val sigEntry = lengthPrefixed32(
            concat(int32Le(SIGNATURE_RSA_PKCS1_V1_5_WITH_SHA256), lengthPrefixed32(sigBytes))
        )
        val signerBlock = concat(
            lengthPrefixed32(signedData),
            lengthPrefixed32(sigEntry),
            lengthPrefixed32(identity.publicKey.encoded)
        )
        val v2SchemeValue = lengthPrefixed32(lengthPrefixed32(signerBlock))

        val v2Pair = concat(
            int64Le((4 + v2SchemeValue.size).toLong()),
            int32Le(APK_SIG_BLOCK_V2_ID),
            v2SchemeValue
        )

        // Compute optional Verity padding pair so signing block aligns nicely to 4096 bytes
        val minBlockTotal = 8 + v2Pair.size + 8 + 16
        val alignedTotal = ((minBlockTotal + 4095) / 4096) * 4096
        val padDiff = alignedTotal - minBlockTotal
        val pairsBytes = if (padDiff >= 12) {
            val zeroLen = padDiff - 12
            val padPair = concat(
                int64Le((4 + zeroLen).toLong()),
                int32Le(APK_SIG_BLOCK_PADDING_ID),
                ByteArray(zeroLen)
            )
            concat(v2Pair, padPair)
        } else {
            v2Pair
        }

        val sizeOfBlockField = (pairsBytes.size + 8 + 16).toLong()
        val signingBlock = concat(
            int64Le(sizeOfBlockField),
            pairsBytes,
            int64Le(sizeOfBlockField),
            APK_SIG_MAGIC
        )

        // Reassemble: Section 1 + signingBlock + Section 2 + updated EOCD
        val newApk = ByteArray(apkBytes.size + signingBlock.size)
        System.arraycopy(apkBytes, 0, newApk, 0, cdOffset)
        System.arraycopy(signingBlock, 0, newApk, cdOffset, signingBlock.size)
        val tailLen = apkBytes.size - cdOffset
        System.arraycopy(apkBytes, cdOffset, newApk, cdOffset + signingBlock.size, tailLen)

        // Update Central Directory offset in EOCD
        val newEocdOffset = eocdOffset + signingBlock.size
        val newCdOffset = cdOffset + signingBlock.size
        ByteBuffer.wrap(newApk, newEocdOffset + 16, 4)
            .order(ByteOrder.LITTLE_ENDIAN)
            .putInt(newCdOffset)

        return newApk
    }

    private fun collectChunkDigests(
        data: ByteArray,
        start: Int,
        length: Int,
        out: MutableList<ByteArray>
    ) {
        val md = MessageDigest.getInstance("SHA-256")
        var offset = start
        var remaining = length
        while (remaining > 0) {
            val chunkLen = minOf(remaining, CHUNK_SIZE_BYTES)
            md.reset()
            md.update(0xa5.toByte())
            md.update(int32Le(chunkLen))
            md.update(data, offset, chunkLen)
            out.add(md.digest())
            offset += chunkLen
            remaining -= chunkLen
        }
    }

    private fun findEocdOffset(data: ByteArray): Int {
        val minOffset = maxOf(0, data.size - 65557)
        for (i in (data.size - 22) downTo minOffset) {
            if (data[i] == 0x50.toByte() &&
                data[i + 1] == 0x4b.toByte() &&
                data[i + 2] == 0x05.toByte() &&
                data[i + 3] == 0x06.toByte()
            ) {
                val commentLen = (data[i + 20].toInt() and 0xFF) or ((data[i + 21].toInt() and 0xFF) shl 8)
                if (i + 22 + commentLen == data.size) {
                    return i
                }
            }
        }
        return -1
    }

    // ---- Pure ASN.1 DER X.509 v3 Certificate & PKCS#7 SignedData Builder ----

    private val OID_SHA256_WITH_RSA = derOid(1, 2, 840, 113549, 1, 1, 11)
    private val OID_RSA_ENCRYPTION = derOid(1, 2, 840, 113549, 1, 1, 1)
    private val OID_SHA256 = derOid(2, 16, 840, 1, 101, 3, 4, 2, 1)
    private val OID_PKCS7_DATA = derOid(1, 2, 840, 113549, 1, 7, 1)
    private val OID_PKCS7_SIGNED_DATA = derOid(1, 2, 840, 113549, 1, 7, 2)
    private val OID_COMMON_NAME = derOid(2, 5, 4, 3)
    private val OID_ORG_NAME = derOid(2, 5, 4, 10)

    private fun generateSelfSignedX509Cert(keyPair: KeyPair): ByteArray {
        val version = derContextExplicit(0, derInteger(BigInteger.valueOf(2))) // v3
        val serial = derInteger(BigInteger.valueOf(System.currentTimeMillis() and 0x7FFFFFFFL).add(BigInteger.ONE))
        val sigAlg = derSequence(OID_SHA256_WITH_RSA, derNull())
        val dn = buildDistinguishedName("Web2APK Builder", "Web2APK")

        val now = System.currentTimeMillis()
        val notBefore = derUtcTime(Date(now - 86_400_000L))
        val notAfter = derGeneralizedTime(Date(now + 25L * 365L * 86_400_000L))
        val validity = derSequence(notBefore, notAfter)

        val subjectPublicKeyInfo = keyPair.public.encoded
        val tbsCertificate = derSequence(version, serial, sigAlg, dn, validity, dn, subjectPublicKeyInfo)

        val sig = Signature.getInstance("SHA256withRSA")
        sig.initSign(keyPair.private)
        sig.update(tbsCertificate)
        val signatureBytes = sig.sign()

        return derSequence(tbsCertificate, sigAlg, derBitString(signatureBytes))
    }

    private fun buildPkcs7SignedData(sfBytes: ByteArray, identity: SigningIdentity): ByteArray {
        val sig = Signature.getInstance("SHA256withRSA")
        sig.initSign(identity.privateKey)
        sig.update(sfBytes)
        val encryptedDigest = sig.sign()

        // Extract issuer DN and serialNumber directly from our TBS certificate
        val (issuerDer, serialDer) = extractIssuerAndSerial(identity.certDer)

        val sha256Alg = derSequence(OID_SHA256, derNull())
        val digestAlgorithms = derSet(sha256Alg)
        val contentInfo = derSequence(OID_PKCS7_DATA)
        val certificates = derContextExplicit(0, identity.certDer)

        val signerInfo = derSequence(
            derInteger(BigInteger.ONE), // version = 1
            derSequence(issuerDer, serialDer),
            sha256Alg,
            derSequence(OID_RSA_ENCRYPTION, derNull()),
            derOctetString(encryptedDigest)
        )
        val signerInfos = derSet(signerInfo)

        val signedData = derSequence(
            derInteger(BigInteger.ONE), // version = 1
            digestAlgorithms,
            contentInfo,
            certificates,
            signerInfos
        )

        return derSequence(OID_PKCS7_SIGNED_DATA, derContextExplicit(0, signedData))
    }

    private fun extractIssuerAndSerial(certDer: ByteArray): Pair<ByteArray, ByteArray> {
        // Certificate ::= SEQUENCE { tbsCertificate SEQUENCE { [0] version, serialNumber, signature, issuer, ... } }
        val certBody = skipTagAndLen(certDer, 0)
        val tbsBody = skipTagAndLen(certDer, certBody.first)
        var pos = tbsBody.first

        // [0] EXPLICIT version (optional)
        if ((certDer[pos].toInt() and 0xFF) == 0xA0) {
            pos = nextTlv(certDer, pos)
        }
        // serialNumber
        val serialEnd = nextTlv(certDer, pos)
        val serialDer = certDer.copyOfRange(pos, serialEnd)
        pos = serialEnd
        // signature AlgorithmIdentifier
        pos = nextTlv(certDer, pos)
        // issuer Name
        val issuerEnd = nextTlv(certDer, pos)
        val issuerDer = certDer.copyOfRange(pos, issuerEnd)
        return issuerDer to serialDer
    }

    private fun skipTagAndLen(data: ByteArray, offset: Int): Pair<Int, Int> {
        var p = offset + 1 // skip tag
        val first = data[p++].toInt() and 0xFF
        val len = if (first < 0x80) {
            first
        } else {
            val count = first and 0x7F
            var v = 0
            repeat(count) { v = (v shl 8) or (data[p++].toInt() and 0xFF) }
            v
        }
        return p to len
    }

    private fun nextTlv(data: ByteArray, offset: Int): Int {
        val (contentStart, len) = skipTagAndLen(data, offset)
        return contentStart + len
    }

    private fun buildDistinguishedName(cn: String, org: String): ByteArray {
        val cnAttr = derSet(derSequence(OID_COMMON_NAME, derUtf8String(cn)))
        val orgAttr = derSet(derSequence(OID_ORG_NAME, derUtf8String(org)))
        return derSequence(cnAttr, orgAttr)
    }

    private fun derTlv(tag: Int, value: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(tag)
        val len = value.size
        when {
            len < 0x80 -> out.write(len)
            len < 0x100 -> {
                out.write(0x81)
                out.write(len)
            }
            len < 0x10000 -> {
                out.write(0x82)
                out.write((len ushr 8) and 0xFF)
                out.write(len and 0xFF)
            }
            else -> {
                out.write(0x83)
                out.write((len ushr 16) and 0xFF)
                out.write((len ushr 8) and 0xFF)
                out.write(len and 0xFF)
            }
        }
        out.write(value)
        return out.toByteArray()
    }

    private fun derSequence(vararg items: ByteArray): ByteArray = derTlv(0x30, concat(*items))
    private fun derSet(vararg items: ByteArray): ByteArray = derTlv(0x31, concat(*items))
    private fun derContextExplicit(tagNum: Int, item: ByteArray): ByteArray = derTlv(0xA0 or tagNum, item)
    private fun derNull(): ByteArray = byteArrayOf(0x05, 0x00)
    private fun derInteger(value: BigInteger): ByteArray = derTlv(0x02, value.toByteArray())
    private fun derOctetString(bytes: ByteArray): ByteArray = derTlv(0x04, bytes)
    private fun derUtf8String(text: String): ByteArray = derTlv(0x0C, text.toByteArray(Charsets.UTF_8))
    private fun derBitString(bytes: ByteArray): ByteArray = derTlv(0x03, concat(byteArrayOf(0x00), bytes))

    private fun derUtcTime(date: Date): ByteArray {
        val sdf = SimpleDateFormat("yyMMddHHmmss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return derTlv(0x17, sdf.format(date).toByteArray(Charsets.US_ASCII))
    }

    private fun derGeneralizedTime(date: Date): ByteArray {
        val sdf = SimpleDateFormat("yyyyMMddHHmmss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return derTlv(0x18, sdf.format(date).toByteArray(Charsets.US_ASCII))
    }

    private fun derOid(vararg arcs: Int): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(arcs[0] * 40 + arcs[1])
        for (i in 2 until arcs.size) {
            var v = arcs[i]
            val stack = IntArray(8)
            var count = 0
            do {
                stack[count++] = v and 0x7F
                v = v ushr 7
            } while (v > 0)
            for (j in (count - 1) downTo 0) {
                val b = stack[j] or if (j > 0) 0x80 else 0
                out.write(b)
            }
        }
        return derTlv(0x06, out.toByteArray())
    }

    private fun int32Le(v: Int): ByteArray =
        ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array()

    private fun int64Le(v: Long): ByteArray =
        ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(v).array()

    private fun lengthPrefixed32(data: ByteArray): ByteArray = concat(int32Le(data.size), data)

    private fun concat(vararg arrays: ByteArray): ByteArray {
        var total = 0
        for (a in arrays) total += a.size
        val result = ByteArray(total)
        var pos = 0
        for (a in arrays) {
            System.arraycopy(a, 0, result, pos, a.size)
            pos += a.size
        }
        return result
    }

    private fun base64Encode(data: ByteArray): String {
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
        val sb = StringBuilder(((data.size + 2) / 3) * 4)
        var i = 0
        while (i < data.size) {
            val b0 = data[i].toInt() and 0xFF
            val b1 = if (i + 1 < data.size) data[i + 1].toInt() and 0xFF else 0
            val b2 = if (i + 2 < data.size) data[i + 2].toInt() and 0xFF else 0
            val triple = (b0 shl 16) or (b1 shl 8) or b2
            sb.append(alphabet[(triple ushr 18) and 0x3F])
            sb.append(alphabet[(triple ushr 12) and 0x3F])
            sb.append(if (i + 1 < data.size) alphabet[(triple ushr 6) and 0x3F] else '=')
            sb.append(if (i + 2 < data.size) alphabet[triple and 0x3F] else '=')
            i += 3
        }
        return sb.toString()
    }
}
