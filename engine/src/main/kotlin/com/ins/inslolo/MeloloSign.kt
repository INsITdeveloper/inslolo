package com.ins.inslolo

import java.security.MessageDigest
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Pure-JVM port of the Melolo (ByteDance i18n_novel) signing engine from melolo.cjs.
 * Verified against the Node reference vectors (SM3, Simon, Argus, Ladon, Gorgon).
 */
object MeloloSign {

    // ---- shared helpers -------------------------------------------------

    fun concat(vararg arrays: ByteArray): ByteArray {
        var total = 0
        for (a in arrays) total += a.size
        val out = ByteArray(total)
        var off = 0
        for (a in arrays) { System.arraycopy(a, 0, out, off, a.size); off += a.size }
        return out
    }

    fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim()
        val out = ByteArray(clean.length / 2)
        for (i in out.indices) out[i] = Integer.parseInt(clean.substring(i * 2, i * 2 + 2), 16).toByte()
        return out
    }

    fun md5(b: ByteArray): ByteArray = MessageDigest.getInstance("MD5").digest(b)

    fun aesCbcEncrypt(data: ByteArray, key: ByteArray, iv: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/CBC/PKCS5Padding")
        c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
        return c.doFinal(data)
    }

    fun readU64LE(b: ByteArray, off: Int): ULong {
        var v = 0uL
        for (i in 0 until 8) v = v or (((b[off + i].toLong() and 0xFF).toULong()) shl (8 * i))
        return v
    }

    fun writeU64LE(b: ByteArray, off: Int, v: ULong) {
        for (i in 0 until 8) b[off + i] = (v shr (8 * i)).toByte()
    }

    // ---- SM3 ------------------------------------------------------------

    private val SM3_IV = intArrayOf(
        0x7380166f, 0x4914b2b9, 0x172442d7, 0xda8a0600.toInt(),
        0xa96f30bc.toInt(), 0x163138aa, 0xe38dee4d.toInt(), 0xb0fb0e4e.toInt()
    )

    private fun rotl32(a: Int, k: Int): Int {
        val kk = k % 32
        return (a shl kk) or (a ushr (32 - kk))
    }

    fun sm3(msg: ByteArray): ByteArray {
        val len = msg.size
        val padLen = if (len % 64 < 56) (56 - len % 64) else (120 - len % 64)
        val buf = ByteArray(len + padLen + 8)
        System.arraycopy(msg, 0, buf, 0, len)
        buf[len] = 0x80.toByte()
        val bits = len.toLong() * 8L
        var p = len + padLen
        for (s in intArrayOf(56, 48, 40, 32, 24, 16, 8, 0)) {
            buf[p++] = ((bits ushr s) and 0xFF).toByte()
        }

        var V = SM3_IV.copyOf()
        val groups = buf.size / 64
        for (g in 0 until groups) {
            val B = buf.copyOfRange(g * 64, (g + 1) * 64)
            val W = IntArray(68)
            for (i in 0 until 16) {
                W[i] = ((B[i * 4].toInt() and 0xFF) shl 24) or ((B[i * 4 + 1].toInt() and 0xFF) shl 16) or
                       ((B[i * 4 + 2].toInt() and 0xFF) shl 8) or (B[i * 4 + 3].toInt() and 0xFF)
            }
            for (j in 16 until 68) {
                val x = W[j - 16] xor W[j - 9] xor rotl32(W[j - 3], 15)
                val p1 = x xor rotl32(x, 15) xor rotl32(x, 23)
                W[j] = p1 xor rotl32(W[j - 13], 7) xor W[j - 6]
            }
            val W1 = IntArray(64)
            for (j in 0 until 64) W1[j] = W[j] xor W[j + 4]

            var A = V[0]; var Bb = V[1]; var C = V[2]; var D = V[3]
            var E = V[4]; var F = V[5]; var G = V[6]; var H = V[7]
            for (j in 0 until 64) {
                val T = if (j < 16) 0x79cc4519 else 0x7a879d8a
                val SS1 = rotl32(rotl32(A, 12) + E + rotl32(T, j), 7)
                val SS2 = SS1 xor rotl32(A, 12)
                val FF = if (j < 16) (A xor Bb xor C) else ((A and Bb) or (A and C) or (Bb and C))
                val GG = if (j < 16) (E xor F xor G) else ((E and F) or (E.inv() and G))
                val TT1 = FF + D + SS2 + W1[j]
                val TT2 = GG + H + SS1 + W[j]
                D = C
                C = rotl32(Bb, 9)
                Bb = A
                A = TT1
                H = G
                G = rotl32(F, 19)
                F = E
                E = TT2 xor rotl32(TT2, 9) xor rotl32(TT2, 17)
            }
            V = intArrayOf(
                A xor V[0], Bb xor V[1], C xor V[2], D xor V[3],
                E xor V[4], F xor V[5], G xor V[6], H xor V[7]
            )
        }
        val out = ByteArray(32)
        for (i in V.indices) {
            val v = V[i]
            out[i * 4] = ((v ushr 24) and 0xFF).toByte()
            out[i * 4 + 1] = ((v ushr 16) and 0xFF).toByte()
            out[i * 4 + 2] = ((v ushr 8) and 0xFF).toByte()
            out[i * 4 + 3] = (v and 0xFF).toByte()
        }
        return out
    }

    // ---- Simon 128/256 (72 rounds) --------------------------------------

    private val U64Z = 0x3DC94C3A046D678BuL

    private fun rotl64(v: ULong, n: Int): ULong = (v shl n) or (v shr (64 - n))
    private fun rotr64(v: ULong, n: Int): ULong = (v shl (64 - n)) or (v shr n)

    private fun simonKeyExpand(k: Array<ULong>): Array<ULong> {
        val key = Array<ULong>(72) { 0uL }
        key[0] = k[0]; key[1] = k[1]; key[2] = k[2]; key[3] = k[3]
        for (i in 4 until 72) {
            var tmp = rotr64(key[i - 1], 3)
            tmp = tmp xor key[i - 3]
            tmp = tmp xor rotr64(tmp, 1)
            val zbit = (U64Z shr ((i - 4) % 62)) and 1uL
            key[i] = key[i - 4].inv() xor tmp xor zbit xor 3uL
        }
        return key
    }

    fun simonEnc(pt: Pair<ULong, ULong>, k: Array<ULong>): Pair<ULong, ULong> {
        val key = simonKeyExpand(k)
        var xi = pt.first
        var xi1 = pt.second
        for (i in 0 until 72) {
            val tmp = xi
            val f = (rotl64(xi, 1) and rotl64(xi, 8)) xor rotl64(xi, 2)
            xi = xi1 xor f xor key[i]
            xi1 = tmp
        }
        return Pair(xi, xi1)
    }

    // ---- protobuf varint encode -----------------------------------------

    class PbField(val idx: Long, val type: String, val v: Long = 0L, val b: ByteArray = ByteArray(0))

    fun pbEncode(fields: List<PbField>): ByteArray {
        val parts = ArrayList<ByteArray>()
        fun pushVarint(v: Long) {
            var x = v
            val tmp = ArrayList<Byte>()
            while (true) {
                if (x >= 0x80) { tmp.add((((x and 0x7F) or 0x80) and 0xFF).toByte()); x = x ushr 7 }
                else { tmp.add((x and 0xFF).toByte()); break }
            }
            parts.add(tmp.toByteArray())
        }
        for (f in fields) {
            pushVarint(f.idx * 8 + if (f.type == "v") 0 else 2)
            if (f.type == "v") pushVarint(f.v)
            else {
                pushVarint(f.b.size.toLong())
                parts.add(f.b)
            }
        }
        var total = 0
        for (p in parts) total += p.size
        val out = ByteArray(total)
        var off = 0
        for (p in parts) { System.arraycopy(p, 0, out, off, p.size); off += p.size }
        return out
    }

    // ---- Argus ----------------------------------------------------------

    private val ARGUS_SIGN_KEY = hexToBytes(
        "ac1adaae95a7af94a5114ab3b3a97dd80050aa0a39314c40528caec95256c28c"
    )

    fun bodyHash(stub: String?): ByteArray {
        val input = if (stub != null) hexToBytes(stub) else ByteArray(16)
        return sm3(input).copyOfRange(0, 6)
    }

    fun queryHash(query: String?): ByteArray =
        sm3((query ?: "").toByteArray(Charsets.UTF_8)).copyOfRange(0, 6)

    class ArgusInput(
        val query: String,
        val stub: String?,
        val ts: Long,
        val rand: Long,
        val deviceId: String,
        val installId: String,
        val appVersion: String,
        val sdkVersion: String,
        val sdkVersionInt: Long,
        val aid: Long,
        val licenseId: String,
        val deviceType: String?
    )

    fun argusGetSign(o: ArgusInput): String {
        val fields = ArrayList<PbField>()
        fields.add(PbField(1, "v", 1077940818L))
        fields.add(PbField(2, "v", 2L))
        fields.add(PbField(3, "v", o.rand))
        fields.add(PbField(4, "b", b = o.aid.toString().toByteArray(Charsets.UTF_8)))
        fields.add(PbField(5, "b", b = o.deviceId.toByteArray(Charsets.UTF_8)))
        fields.add(PbField(6, "b", b = o.licenseId.toByteArray(Charsets.UTF_8)))
        fields.add(PbField(7, "b", b = o.appVersion.toByteArray(Charsets.UTF_8)))
        fields.add(PbField(8, "b", b = o.sdkVersion.toByteArray(Charsets.UTF_8)))
        fields.add(PbField(9, "v", o.sdkVersionInt))
        fields.add(PbField(10, "b", b = ByteArray(8)))
        fields.add(PbField(11, "v", 0L))
        fields.add(PbField(12, "v", o.ts * 2L))
        fields.add(PbField(13, "b", b = bodyHash(o.stub)))
        fields.add(PbField(14, "b", b = queryHash(o.query)))
        fields.add(PbField(15, "pb", b = pbEncode(listOf(
            PbField(1, "v", 1L), PbField(2, "v", 1L), PbField(3, "v", 1L), PbField(7, "v", 3348294860L)
        ))))
        fields.add(PbField(16, "b", b = ByteArray(0)))
        fields.add(PbField(20, "b", b = "none".toByteArray(Charsets.UTF_8)))
        fields.add(PbField(21, "v", 738L))
        fields.add(PbField(25, "v", 2L))
        fields.add(PbField(26, "b", b = o.installId.toByteArray(Charsets.UTF_8)))
        if (o.deviceType != null) {
            fields.add(PbField(23, "pb", b = pbEncode(listOf(
                PbField(1, "b", b = o.deviceType.toByteArray(Charsets.UTF_8))
            ))))
        }

        val pb = pbEncode(fields)
        val padLen = 16 - (pb.size % 16)
        val padded = ByteArray(pb.size + padLen)
        System.arraycopy(pb, 0, padded, 0, pb.size)
        for (i in pb.size until padded.size) padded[i] = padLen.toByte()

        val sm3Key = sm3(concat(ARGUS_SIGN_KEY, byteArrayOf(0xf2.toByte(), 0x81.toByte(), 0x61.toByte(), 0x6f.toByte()), ARGUS_SIGN_KEY))
        val simonKey = Array(4) { i -> readU64LE(sm3Key, i * 8) }

        val enc = ByteArray(padded.size)
        for (i in 0 until padded.size / 16) {
            val ct = simonEnc(Pair(readU64LE(padded, i * 16), readU64LE(padded, i * 16 + 8)), simonKey)
            writeU64LE(enc, i * 16, ct.first)
            writeU64LE(enc, i * 16 + 8, ct.second)
        }

        val bbuf = concat(byteArrayOf(0xf2.toByte(), 0xf7.toByte(), 0xfc.toByte(), 0xff.toByte(), 0xf2.toByte(), 0xf7.toByte(), 0xfc.toByte(), 0xff.toByte()), enc)
        for (i in 8 until bbuf.size) bbuf[i] = (bbuf[i].toInt() xor bbuf[i % 8].toInt()).toByte()
        val rev = bbuf.reversedArray()

        val payload = concat(
            byteArrayOf(0xa6.toByte(), 0x6e.toByte(), 0xad.toByte(), 0x9f.toByte(), 0x77.toByte(), 0x01.toByte(), 0xd0.toByte(), 0x0c.toByte(), 0x18.toByte()),
            rev,
            byteArrayOf(0x61.toByte(), 0x6f.toByte())
        )
        val aesKey = md5(ARGUS_SIGN_KEY.copyOfRange(0, 16))
        val aesIv = md5(ARGUS_SIGN_KEY.copyOfRange(16, 32))
        val ct = aesCbcEncrypt(payload, aesKey, aesIv)
        return Base64.getEncoder().encodeToString(concat(byteArrayOf(0xf2.toByte(), 0x81.toByte()), ct))
    }

    // ---- Ladon ----------------------------------------------------------

    fun ladonEncrypt(ts: Long, licenseId: String, aid: Long, randBytes: ByteArray): String {
        val rb = randBytes
        val dataStr = "$ts-$licenseId-$aid"
        val keygen = concat(rb, aid.toString().toByteArray(Charsets.UTF_8))
        val md5hexBytes = md5(keygen)

        val table = ByteArray(34 * 8)
        System.arraycopy(md5hexBytes, 0, table, 0, 16)
        var k1 = readU64LE(table, 8)
        var k2 = readU64LE(table, 0)
        for (j in 2 until 34) {
            val rorK1_8 = (k1 shr 8) or (k1 shl 56)
            var tmp = (rorK1_8 + k2) xor (j - 2).toULong()
            val rorK2_61 = (k2 shl 3) or (k2 shr 61)
            val nk = tmp xor rorK2_61
            writeU64LE(table, j * 8, nk)
            k2 = k1
            k1 = nk
        }

        val data = dataStr.toByteArray(Charsets.UTF_8)
        val size = data.size
        val mod = size % 16
        val newSize = if (mod > 0) size + (16 - mod) else size
        val padded = ByteArray(newSize)
        System.arraycopy(data, 0, padded, 0, size)
        if (mod > 0) {
            val padByte = 16 - mod
            for (i in size until newSize) padded[i] = padByte.toByte()
        }
        val out = ByteArray(newSize)
        for (i in 0 until newSize / 16) {
            var d0 = readU64LE(padded, i * 16)
            var d1 = readU64LE(padded, i * 16 + 8)
            for (r in 0 until 0x22) {
                val keyVal = readU64LE(table, r * 8)
                val rorD1_8 = (d1 shr 8) or (d1 shl 56)
                d1 = keyVal xor (d0 + rorD1_8)
                val rorD0_61 = (d0 shl 3) or (d0 shr 61)
                d0 = d1 xor rorD0_61
            }
            writeU64LE(out, i * 16, d0)
            writeU64LE(out, i * 16 + 8, d1)
        }
        return Base64.getEncoder().encodeToString(concat(rb, out))
    }

    // ---- Gorgon ---------------------------------------------------------

    private val GORGON_HEX = byteArrayOf(0x1e, 0x40, 0xe0.toByte(), 0xd9.toByte(), 0x93.toByte(), 0x45, 0x00, 0xb4.toByte())

    fun rc4Xor(input: ByteArray, keyBytes: ByteArray): ByteArray {
        val sbox = IntArray(256) { it }
        var j = 0
        for (i in 0 until 256) {
            j = (j + sbox[i] + (keyBytes[i % keyBytes.size].toInt() and 0xFF)) % 256
            val t = sbox[i]; sbox[i] = sbox[j]; sbox[j] = t
        }
        val out = input.copyOf()
        var iPtr = 0
        var jPtr = 0
        for (idx in out.indices) {
            iPtr = (iPtr + 1) % 256
            jPtr = (sbox[iPtr] + jPtr) % 256
            val t = sbox[iPtr]; sbox[iPtr] = sbox[jPtr]; sbox[jPtr] = t
            out[idx] = (out[idx].toInt() xor sbox[(sbox[iPtr] + sbox[jPtr]) % 256]).toByte()
        }
        return out
    }

    fun customByteHandle(input: ByteArray): ByteArray {
        val out = input.copyOf()
        for (i in 0 until 20) {
            val A = out[i].toInt() and 0xFF
            val hx = A.toString(16).padStart(2, '0')
            val B = Integer.parseInt("${hx[1]}${hx[0]}", 16)
            val C = out[(i + 1) % 20].toInt() and 0xFF
            val D = B xor C
            var E = 0
            for (b in 0 until 8) if (D and (1 shl b) != 0) E = E or (1 shl (7 - b))
            out[i] = ((E.inv() xor 20) and 0xFF).toByte()
        }
        return out
    }

    fun gorgonCalculate(pathQuery: String, stub: String?, cookieStr: String?, khronosStr: String): String {
        val gi = ByteArray(20)
        val p1 = md5(pathQuery.toByteArray(Charsets.UTF_8))
        System.arraycopy(p1, 0, gi, 0, 4)
        if (stub != null && stub.isNotEmpty()) {
            val s = md5(stub.toByteArray(Charsets.UTF_8))
            System.arraycopy(s, 0, gi, 4, 4)
        }
        if (cookieStr != null && cookieStr.isNotEmpty()) {
            val c = md5(cookieStr.toByteArray(Charsets.UTF_8))
            System.arraycopy(c, 0, gi, 8, 4)
        }
        val kh = (khronosStr.toLong() and 0xFFFFFFFFL).toInt()
        gi[16] = ((kh ushr 24) and 0xFF).toByte()
        gi[17] = ((kh ushr 16) and 0xFF).toByte()
        gi[18] = ((kh ushr 8) and 0xFF).toByte()
        gi[19] = (kh and 0xFF).toByte()

        val handled = customByteHandle(rc4Xor(gi, GORGON_HEX))
        val hex = handled.joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
        val prefix = listOf(GORGON_HEX[7], GORGON_HEX[3], GORGON_HEX[1], GORGON_HEX[6])
            .joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
        return "0404" + prefix + hex
    }
}
