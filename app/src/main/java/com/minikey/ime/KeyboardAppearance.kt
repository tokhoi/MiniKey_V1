package com.minikey.ime

import android.content.SharedPreferences
import android.graphics.Color
import kotlin.math.pow

data class KeyboardAppearance(val background: Int, val key: Int, val control: Int, val accent: Int, val style: String, val glassOpacity: Float = .24f,
    val edge: String = "liquid", val scene: String = "aurora", val blur: Int = 9, val liveGlass: Boolean = false) {
    companion object {
        fun from(prefs: SharedPreferences): KeyboardAppearance {
            val dark = prefs.getBoolean("dark", true)
            val scene = prefs.getString("glass_scene", "aurora") ?: "aurora"
            val palette = GlassScenes.palette(scene)
            val glass = prefs.getString("key_style", "glass") == "glass"
            val base = if (dark) 0xff1e1f22.toInt() else 0xffd2d5db.toInt()
            val selected = if (glass) base else prefs.getInt("background_color", base)
            val background = mix(base, selected or 0xff000000.toInt(), Color.alpha(selected) / 255f)
            val key = if (glass) { if (dark) Color.WHITE else Color.BLACK } else prefs.getInt("key_color", if (dark) 0xff5b5e64.toInt() else Color.WHITE)
            return KeyboardAppearance(background, key, mix(key, background, .45f),
                prefs.getInt("accent_color", if (glass) 0xffdce8f3.toInt() else 0xff85b9ff.toInt()), prefs.getString("key_style", "glass") ?: "glass", prefs.getInt("glass_opacity", 24).coerceIn(8, 70) / 100f,
                prefs.getString("glass_edge", "liquid") ?: "liquid", scene, prefs.getInt("glass_blur", 9).coerceIn(0, 24), glass)
        }
        fun mix(a: Int, b: Int, fraction: Float): Int {
            val t = fraction.coerceIn(0f, 1f)
            fun channel(x: Int, y: Int) = (x * (1 - t) + y * t).toInt()
            return Color.argb(channel(Color.alpha(a), Color.alpha(b)), channel(Color.red(a), Color.red(b)), channel(Color.green(a), Color.green(b)),
                channel(Color.blue(a), Color.blue(b)))
        }
        fun ink(background: Int): Int {
            fun linear(c: Int): Double { val v = c / 255.0; return if (v <= .04045) v / 12.92 else ((v + .055) / 1.055).pow(2.4) }
            val l = .2126 * linear(Color.red(background)) + .7152 * linear(Color.green(background)) + .0722 * linear(Color.blue(background))
            return if (l > .179) Color.BLACK else Color.WHITE
        }
    }
}
