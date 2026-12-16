package id.mangantara.ubahnada

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

/** Login email pembelian Lynk + jatah gratis, memakai Apps Script yang sama dengan versi web. */
@SuppressLint("HardwareIds")
class Akun(private val ctx: Context) {
    companion object {
        const val AUTH_URL = "https://script.google.com/macros/s/AKfycbwIG4Ku6YGV5jhRtpgfTCWgFvpzzQkAtfBKYPQ7EIwrVyIou8dRjlcKXDraBiJ_zdKGNw/exec"
        const val APP_ID = "ubah-nada-video-android"
        const val PRODUK = "Aplikasi Ubah Nada Video"
        const val LYNK_URL = "https://lynk.id/"
    }

    data class Kuota(val ok: Boolean, val beli: Boolean, val sisa: Int, val batas: Int, val error: String?)

    private val pref = ctx.getSharedPreferences("akun", Context.MODE_PRIVATE)

    var email: String?
        get() = pref.getString("email", null)
        set(v) { pref.edit().putString("email", v).apply() }

    /** ID perangkat: ANDROID_ID (tetap walau aplikasi dipasang ulang), cadangan UUID acak. */
    val perangkat: String by lazy {
        val aid = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ANDROID_ID)
        if (!aid.isNullOrBlank() && aid != "9774d56d682e549c") "and-$aid"
        else pref.getString("uuid", null) ?: ("and-" + UUID.randomUUID().toString()).also { pref.edit().putString("uuid", it).apply() }
    }

    var errTerakhir: String = ""

    /** Panggil server, coba ulang sampai 3 kali (koneksi lama di HP kadang terputus). */
    fun panggil(aksi: String, em: String = email ?: ""): Kuota {
        var akhir: Exception? = null
        for (i in 0 until 3) {
            try { return panggilSekali(aksi, em) } catch (e: Exception) {
                akhir = e; errTerakhir = "${e.javaClass.simpleName}: ${e.message ?: ""}".take(160)
                Thread.sleep(800L * (i + 1))
            }
        }
        throw akhir!!
    }

    private fun panggilSekali(aksi: String, em: String): Kuota {
        fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
        val url = "$AUTH_URL?aksi=$aksi&app=${enc(APP_ID)}&produk=${enc(PRODUK)}&email=${enc(em)}&perangkat=${enc(perangkat)}"
        var u = URL(url)
        var con: HttpURLConnection
        var lompat = 0
        while (true) {
            con = u.openConnection() as HttpURLConnection
            con.connectTimeout = 20_000; con.readTimeout = 30_000
            con.useCaches = false
            con.setRequestProperty("Connection", "close")
            con.instanceFollowRedirects = true
            val kode = con.responseCode
            if (kode in 300..399 && lompat++ < 5) { u = URL(con.getHeaderField("Location")); con.disconnect(); continue }
            break
        }
        val teks = con.inputStream.bufferedReader().use { it.readText() }
        con.disconnect()
        val j = JSONObject(teks)
        return Kuota(
            j.optBoolean("ok", false), j.optBoolean("beli", false),
            j.optInt("sisa", 0), j.optInt("batas", 5),
            if (j.has("error")) j.optString("error") else null
        )
    }
}
