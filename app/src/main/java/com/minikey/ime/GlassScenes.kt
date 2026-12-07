package com.minikey.ime

data class GlassPalette(val wash: Int, val key: Int, val accent: Int, val colors: IntArray, val glow: IntArray)
object GlassScenes {
    val names = linkedMapOf("aurora" to "Cực quang", "sunset" to "Hoàng hôn", "jade" to "Ngọc lam")
    fun palette(scene: String): GlassPalette = when (scene) {
        "sunset" -> GlassPalette(0xffd098a4.toInt(), 0xfff3c0b8.toInt(), 0xffec9bb8.toInt(),
            intArrayOf(0xff5b2449.toInt(), 0xffa03e56.toInt(), 0xffa74062.toInt(), 0xff633664.toInt()),
            intArrayOf(0xffffc486.toInt(), 0xffef7196.toInt(), 0xffffe0ab.toInt()))
        "jade" -> GlassPalette(0xffb7dace.toInt(), 0xffd6ebe4.toInt(), 0xff84bcba.toInt(),
            intArrayOf(0xff073f45.toInt(), 0xff12646c.toInt(), 0xff087473.toInt(), 0xff153e60.toInt()),
            intArrayOf(0xffa7efb7.toInt(), 0xff4cdde1.toInt(), 0xffdbffd2.toInt()))
        else -> GlassPalette(0xff3d3171.toInt(), 0xff7f6bc1.toInt(), 0xff9679e5.toInt(),
            intArrayOf(0xff18163e.toInt(), 0xff202956.toInt(), 0xff49338d.toInt(), 0xff28336c.toInt()),
            intArrayOf(0xffb677ff.toInt(), 0xff66ccfa.toInt(), 0xfff7adee.toInt()))
    }
    fun edgeStrength(edge: String) = when (edge) { "magic" -> 1f; "material" -> .28f; else -> .62f }
}
