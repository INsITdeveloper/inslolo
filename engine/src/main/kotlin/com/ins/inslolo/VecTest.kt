package com.ins.inslolo

fun main() {
    val m = MeloloSign

    val sm3 = m.sm3("the quick brown fox jumps over the lazy dog".toByteArray(Charsets.UTF_8))
    println("sm3=" + sm3.joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') })

    val blk = m.hexToBytes("00112233445566778899aabbccddeeff")
    val simon = m.simonEnc(
        Pair(m.readU64LE(blk, 0), m.readU64LE(blk, 8)),
        arrayOf(0x0102030405060708uL, 0x1112131415161718uL, 0x2122232425262728uL, 0x3132333435363738uL)
    )
    println("simon=" + simon.first.toString(16).padStart(16, '0') + "," + simon.second.toString(16).padStart(16, '0'))

    val argus = m.argusGetSign(
        MeloloSign.ArgusInput(
            query = "aid=645713&query=test&offset=0",
            stub = "ABCDEF",
            ts = 1730000000L,
            rand = 123456789L,
            deviceId = "7717224839166346805",
            installId = "7717226390294267701",
            appVersion = "5.5.7",
            sdkVersion = "v04.04.05-ov-android",
            sdkVersionInt = 134744640L,
            aid = 645713L,
            licenseId = "1596092600",
            deviceType = "SM-A155F"
        )
    )
    println("argus=$argus")

    val ladon = m.ladonEncrypt(1730000000L, "1596092600", 645713L, byteArrayOf(0xde.toByte(), 0xad.toByte(), 0xbe.toByte(), 0xef.toByte()))
    println("ladon=$ladon")

    val gorgon = m.gorgonCalculate("/i18n_novel/search/page/v1/?aid=645713&query=test", "ABCDEF", "", "1730000000")
    println("gorgon=$gorgon")
}
