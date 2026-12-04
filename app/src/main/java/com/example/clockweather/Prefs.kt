package com.example.clockweather

import android.content.Context

object Prefs {
    fun sp(c: Context) = c.getSharedPreferences("cfg", Context.MODE_PRIVATE)
    fun b(c: Context, k: String, d: Boolean) = sp(c).getBoolean(k, d)
    fun i(c: Context, k: String, d: Int) = sp(c).getInt(k, d)
    fun s(c: Context, k: String, d: String) = sp(c).getString(k, d) ?: d

    /** Chữ tùy chỉnh; để trống thì dùng mặc định. */
    fun label(c: Context, k: String, def: String): String = s(c, k, "").trim().ifEmpty { def }
}
