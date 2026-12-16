package id.mangantara.ubahnada

import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import java.io.File
import kotlin.concurrent.thread
import kotlin.math.abs

class MainActivity : Activity() {
    private val ORANYE = Color.parseColor("#FF4A1C")
    private val TINTA = Color.parseColor("#111111")
    private val ABU = Color.parseColor("#5B5552")
    private val KODE_PILIH = 1
    private val KODE_SIMPAN = 2

    private lateinit var akun: Akun
    private lateinit var isi: LinearLayout
    private var videoUri: Uri? = null
    private var namaVideo = "video"
    private var semitone = -2
    private var beli = false
    private var sisa = 0
    private var batas = 5
    private var sibuk = false
    private var hasil: File? = null

    // tampilan utama
    private lateinit var tKuota: TextView
    private lateinit var tVideo: TextView
    private lateinit var tNada: TextView
    private lateinit var tKet: TextView
    private lateinit var bProses: Button
    private lateinit var bar: ProgressBar
    private lateinit var tStatus: TextView
    private lateinit var kotakBeli: LinearLayout
    private lateinit var kotakHasil: LinearLayout
    private lateinit var tHasil: TextView

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        akun = Akun(this)
        window.statusBarColor = ORANYE
        val gulir = ScrollView(this)
        val akar = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val kepala = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(ORANYE); setPadding(dp(20), dp(24), dp(20), dp(20))
            addView(teks("Ubah nada lagu di video", 30, Typeface.BOLD, TINTA))
            addView(teks("Turunkan atau naikkan nada tanpa mengubah tempo. Gambar video tetap asli.", 15, Typeface.NORMAL, TINTA).apply { setPadding(0, dp(6), 0, 0) })
        }
        akar.addView(kepala)
        isi = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(16), dp(20), dp(40)) }
        akar.addView(isi)
        gulir.addView(akar)
        setContentView(gulir)

        if (intent?.action == Intent.ACTION_SEND) {
            @Suppress("DEPRECATION")
            (intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))?.let { videoUri = it }
        }
        if (akun.email == null) tampilLogin("") else { tampilUtama(); cekKuota(false) }
    }

    // ---------- bantuan tampilan ----------
    private fun teks(t: String, sp: Int, gaya: Int = Typeface.NORMAL, warna: Int = TINTA) = TextView(this).apply {
        text = t; setTextSize(TypedValue.COMPLEX_UNIT_SP, sp.toFloat()); setTypeface(typeface, gaya); setTextColor(warna)
    }
    private fun tombol(t: String, utama: Boolean = true, warna: Int = TINTA, aksi: (View) -> Unit) = Button(this).apply {
        text = t; isAllCaps = false; setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
        setTextColor(if (utama) Color.WHITE else TINTA)
        background = GradientDrawable().apply {
            cornerRadius = dp(28).toFloat()
            if (utama) setColor(warna) else { setColor(Color.TRANSPARENT); setStroke(dp(2), TINTA) }
        }
        minHeight = dp(52); setOnClickListener(aksi)
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) }
    }
    private fun judul(t: String) = teks(t, 22, Typeface.BOLD).apply { setPadding(0, dp(22), 0, dp(6)) }

    // ---------- login ----------
    private fun tampilLogin(pesan: String) {
        isi.removeAllViews()
        isi.addView(judul("Masuk"))
        isi.addView(teks("Masukkan email Anda. Pengguna baru mendapat 5 lagu gratis. Kalau sudah membeli di Lynk, pakai email yang sama dengan saat membeli agar aksesnya tanpa batas.", 15, warna = ABU))
        val input = EditText(this).apply {
            hint = "nama@email.com"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f); setText(akun.email ?: "")
        }
        isi.addView(input)
        val tPesan = teks(pesan, 15, Typeface.BOLD, ORANYE).apply { setPadding(0, dp(10), 0, 0) }
        lateinit var b: Button
        b = tombol("Masuk") {
            val em = input.text.toString().trim().lowercase()
            if (!Regex("^\\S+@\\S+\\.\\S+$").matches(em)) { tPesan.text = "Format email belum benar."; return@tombol }
            b.isEnabled = false; tPesan.setTextColor(ABU); tPesan.text = "Memeriksa…"
            thread {
                val r = runCatching { akun.panggil("kuota", em) }
                runOnUiThread {
                    b.isEnabled = true; tPesan.setTextColor(ORANYE)
                    val k = r.getOrNull()
                    when {
                        k == null -> tPesan.text = "Tidak bisa terhubung. Periksa internet, lalu coba lagi."
                        !k.ok -> tPesan.text = "Server belum siap (${k.error ?: "tidak diketahui"})."
                        else -> { akun.email = em; terapkan(k); tampilUtama() }
                    }
                }
            }
        }
        isi.addView(b); isi.addView(tPesan)
    }

    private fun terapkan(k: Akun.Kuota) { beli = k.beli; sisa = k.sisa; batas = k.batas }

    // ---------- utama ----------
    private fun tampilUtama() {
        isi.removeAllViews()
        val baris = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        baris.addView(teks("Masuk sebagai ${akun.email}", 14, warna = ABU).apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f) })
        baris.addView(teks("Keluar", 14, Typeface.BOLD).apply {
            setPadding(dp(12), dp(10), 0, dp(10))
            setOnClickListener { if (!sibuk) { akun.email = null; tampilLogin("") } }
        })
        isi.addView(baris)
        tKuota = teks("Memeriksa jatah…", 15, Typeface.BOLD).apply { setPadding(0, dp(4), 0, 0) }
        isi.addView(tKuota)

        kotakBeli = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(16), dp(16), dp(16)); visibility = View.GONE
            background = GradientDrawable().apply { cornerRadius = dp(16).toFloat(); setStroke(dp(2), ORANYE); setColor(Color.parseColor("#FAF7F5")) }
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) }
            addView(teks("Jatah gratis sudah habis", 20, Typeface.BOLD))
            addView(teks("Beli aplikasinya di Lynk untuk konversi tanpa batas. Setelah membayar, tekan \"Saya sudah membeli\" dengan email yang sama dengan email pembelian.", 15))
            addView(tombol("Beli aplikasi di Lynk", warna = ORANYE) { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Akun.LYNK_URL))) })
            addView(tombol("Saya sudah membeli, cek lagi", utama = false) { cekKuota(true) })
        }
        isi.addView(kotakBeli)

        isi.addView(judul("1. Pilih video"))
        isi.addView(tombol("Pilih video", utama = false) {
            val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE); type = "video/*" }
            startActivityForResult(i, KODE_PILIH)
        })
        tVideo = teks("Belum ada video dipilih", 14, warna = ABU).apply { setPadding(0, dp(8), 0, 0) }
        isi.addView(tVideo)

        isi.addView(judul("2. Atur nada"))
        val bNada = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val kecil = { t: String, a: () -> Unit -> tombol(t, utama = false) { a() }.apply { layoutParams = LinearLayout.LayoutParams(dp(56), dp(56)); setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f) } }
        tNada = teks("", 48, Typeface.BOLD).apply { gravity = Gravity.CENTER; layoutParams = LinearLayout.LayoutParams(dp(110), -2) }
        bNada.addView(kecil("−") { ubahNada(semitone - 1) })
        bNada.addView(tNada)
        bNada.addView(kecil("+") { ubahNada(semitone + 1) })
        tKet = teks("", 14, warna = ABU).apply { setPadding(dp(12), 0, 0, 0) }
        bNada.addView(tKet)
        isi.addView(bNada)
        ubahNada(semitone)

        isi.addView(judul("3. Proses"))
        bProses = tombol("Ubah nada & simpan") { mulai() }
        isi.addView(bProses)
        bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 1000; visibility = View.GONE }
        isi.addView(bar)
        tStatus = teks("", 15, Typeface.BOLD).apply { setPadding(0, dp(8), 0, 0) }
        isi.addView(tStatus)

        kotakHasil = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }
        tHasil = teks("", 14, warna = ABU)
        kotakHasil.addView(tHasil)
        isi.addView(kotakHasil)

        videoUri?.let { pilihVideo(it) }
        tampilKuota()
    }

    private fun ubahNada(v: Int) {
        semitone = v.coerceIn(-12, 12)
        tNada.text = when { semitone > 0 -> "+$semitone"; semitone < 0 -> "−${abs(semitone)}"; else -> "0" }
        val a = abs(semitone)
        tKet.text = "semitone\n" + when {
            a == 0 -> "nada asli"
            else -> (if (semitone < 0) "turun " else "naik ") + if (a % 2 == 0) "${a / 2} nada penuh" else if (a == 1) "setengah nada" else "${a / 2},5 nada"
        }
    }

    private fun tampilKuota() {
        if (!::tKuota.isInitialized) return
        tKuota.text = if (beli) "Akses penuh" else "Sisa gratis: $sisa dari $batas lagu"
        tKuota.setTextColor(if (!beli && sisa <= 2) ORANYE else TINTA)
        kotakBeli.visibility = if (!beli && sisa <= 0) View.VISIBLE else View.GONE
    }

    private fun cekKuota(beriTahu: Boolean, lanjut: ((Boolean) -> Unit)? = null) {
        thread {
            val r = runCatching { akun.panggil("kuota") }.getOrNull()
            runOnUiThread {
                if (r != null && r.ok) terapkan(r)
                tampilKuota()
                if (beriTahu) tStatus.text = when {
                    r == null -> "Tidak bisa terhubung. Coba lagi."
                    beli -> "Akses penuh aktif. Terima kasih!"
                    else -> "Pembelian belum ditemukan. Kalau baru bayar, tunggu semenit lalu coba lagi."
                }
                lanjut?.invoke(r != null && r.ok)
            }
        }
    }

    private fun pilihVideo(u: Uri) {
        videoUri = u
        var ukuran = 0L
        contentResolver.query(u, null, null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val iN = c.getColumnIndex(OpenableColumns.DISPLAY_NAME); val iS = c.getColumnIndex(OpenableColumns.SIZE)
                if (iN >= 0) namaVideo = c.getString(iN) ?: "video"
                if (iS >= 0) ukuran = c.getLong(iS)
            }
        }
        tVideo.text = namaVideo + if (ukuran > 0) " · ${ukuran / 1048576} MB" else ""
        tVideo.setTextColor(TINTA)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(kode: Int, hasilKode: Int, data: Intent?) {
        super.onActivityResult(kode, hasilKode, data)
        if (hasilKode != RESULT_OK || data?.data == null) return
        if (kode == KODE_PILIH) pilihVideo(data.data!!)
        if (kode == KODE_SIMPAN) salinKe(data.data!!)
    }

    // ---------- proses ----------
    private fun mulai() {
        val u = videoUri ?: run { tStatus.text = "Pilih video dulu."; return }
        if (sibuk) return
        bProses.isEnabled = false; tStatus.text = "Memeriksa jatah…"
        cekKuota(false) { terhubung ->
            if (!terhubung && !beli && sisa <= 0) {
                bProses.isEnabled = true
                tStatus.text = "Tidak bisa terhubung untuk cek jatah. Periksa internet.\n(${akun.errTerakhir})"
                return@cekKuota
            }
            if (!beli && sisa <= 0) { bProses.isEnabled = true; tStatus.text = ""; tampilKuota(); return@cekKuota }
            jalankan(u)
        }
    }

    private fun jalankan(u: Uri) {
        sibuk = true; kotakHasil.visibility = View.GONE; bar.visibility = View.VISIBLE; bar.progress = 0
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val st = semitone
        val keluar = File(cacheDir, "hasil.mp4").also { it.delete() }
        val t0 = System.currentTimeMillis()
        thread {
            val err = runCatching {
                Processor(this).proses(u, st.toFloat(), keluar) { p, s ->
                    runOnUiThread { bar.progress = (p * 1000).toInt(); tStatus.text = "$s ${(p * 100).toInt()}%" }
                }
            }.exceptionOrNull()
            val dtk = (System.currentTimeMillis() - t0) / 1000
            runOnUiThread {
                sibuk = false; bProses.isEnabled = true
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                if (err != null) {
                    bar.visibility = View.GONE
                    tStatus.text = if (err is ProsesGagal) err.message else "Gagal memproses: ${err.javaClass.simpleName} ${err.message ?: ""}"
                    return@runOnUiThread
                }
                hasil = keluar
                tStatus.text = "Selesai dalam $dtk detik"
                if (!beli) thread {
                    val r = runCatching { akun.panggil("pakai") }.getOrNull()
                    runOnUiThread { if (r != null) { if (r.batas > 0 || r.beli) terapkan(r); tampilKuota() } }
                }
                simpan()
            }
        }
    }

    private fun namaKeluar(): String {
        val dasar = namaVideo.substringBeforeLast('.')
        val tanda = when { semitone > 0 -> "+$semitone"; semitone < 0 -> "-${abs(semitone)}"; else -> "0" }
        return "$dasar ($tanda).mp4"
    }

    private fun simpan() {
        val f = hasil ?: return
        if (Build.VERSION.SDK_INT >= 29) {
            val cv = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, namaKeluar())
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/UbahNada")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val uri = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, cv)
            if (uri == null) { mintaLokasi(); return }
            thread {
                val ok = runCatching { contentResolver.openOutputStream(uri)!!.use { o -> f.inputStream().use { it.copyTo(o) } } }.isSuccess
                cv.clear(); cv.put(MediaStore.Video.Media.IS_PENDING, 0)
                contentResolver.update(uri, cv, null, null)
                runOnUiThread { if (ok) tampilHasil(uri, "Tersimpan di galeri: Movies/UbahNada/${namaKeluar()}") else mintaLokasi() }
            }
        } else mintaLokasi()
    }

    private fun mintaLokasi() {
        val i = Intent(Intent.ACTION_CREATE_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE); type = "video/mp4"; putExtra(Intent.EXTRA_TITLE, namaKeluar()) }
        startActivityForResult(i, KODE_SIMPAN)
    }

    private fun salinKe(tujuan: Uri) {
        val f = hasil ?: return
        thread {
            val ok = runCatching { contentResolver.openOutputStream(tujuan)!!.use { o -> f.inputStream().use { it.copyTo(o) } } }.isSuccess
            runOnUiThread { if (ok) tampilHasil(tujuan, "Tersimpan: ${namaKeluar()}") else tStatus.text = "Gagal menyimpan file." }
        }
    }

    private fun tampilHasil(uri: Uri, pesan: String) {
        tHasil.text = pesan
        if (kotakHasil.childCount == 1) {
            kotakHasil.addView(tombol("Putar video") {
                startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(it.tag as Uri, "video/mp4").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
            })
            kotakHasil.addView(tombol("Bagikan", utama = false) {
                startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("video/mp4").putExtra(Intent.EXTRA_STREAM, it.tag as Uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Bagikan video"))
            })
        }
        for (k in 1 until kotakHasil.childCount) kotakHasil.getChildAt(k).tag = uri
        kotakHasil.visibility = View.VISIBLE
    }
}
