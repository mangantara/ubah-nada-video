/**
 * CEK LOGIN PER APLIKASI + JATAH UJI COBA (untuk Ubah Nada Video dan aplikasi berikutnya)
 *
 * Isi file ini menggantikan doGet dari apps-script-cek-per-aplikasi.gs (repo olah-nilai-siswa).
 * aksi=cek tetap sama persis, jadi katrol-nilai dan olah-nilai-siswa tetap jalan.
 * Tambahan:
 *   aksi=kuota  -> { ok, beli, sisa, batas }   (cek sisa jatah tanpa mengurangi)
 *   aksi=pakai  -> { ok, beli, sisa, batas }   (kurangi 1 jatah; ok=false kalau sudah habis)
 * Jatah dicatat di sheet "Uji Coba" (dibuat otomatis) dengan kolom Email, Produk, Pakai, Terakhir.
 * Pembeli (ada di sheet pembeli dengan Produk yang cocok) tidak dibatasi.
 *
 * CARA PASANG:
 * 1. Buka Apps Script yang dipakai katrol-nilai dan olah-nilai-siswa.
 * 2. Hapus fungsi doGet, sudahBeli_, normal_, dan jsonOut_ yang lama (dari file cek-per-aplikasi).
 *    Fungsi lain (misalnya doPost untuk Lynk) JANGAN dihapus.
 * 3. Tempel seluruh isi file ini di bagian paling bawah, lalu klik Simpan.
 * 4. Klik Terapkan (Deploy) > Kelola penerapan (Manage deployments) > ikon pensil >
 *    Versi: Versi baru (New version) > Terapkan. URL /exec tetap sama.
 */

var PRODUK_BAWAAN = 'Aplikasi Katrol Nilai';
var SHEET_UJI = 'Uji Coba';
// Jumlah konversi gratis per email, per produk. Produk yang tidak ada di sini tidak punya jatah gratis.
var JATAH_GRATIS = {
  'aplikasi ubah nada video': 20
};

function doGet(e) {
  var p = (e && e.parameter) || {};
  var produk = String(p.produk || PRODUK_BAWAAN);
  if (p.aksi === 'cek') {
    return jsonOut_({ ok: sudahBeli_(p.email, produk) });
  }
  if (p.aksi === 'kuota' || p.aksi === 'pakai') {
    var email = normal_(p.email);
    if (!/^\S+@\S+\.\S+$/.test(email)) return jsonOut_({ ok: false, error: 'email tidak valid' });
    if (sudahBeli_(email, produk)) return jsonOut_({ ok: true, beli: true, sisa: -1, batas: 0 });
    var batas = JATAH_GRATIS[normal_(produk)] || 0;
    var lock = LockService.getScriptLock();
    lock.waitLock(10000);
    try {
      var sh = sheetUji_();
      var data = sh.getDataRange().getValues();
      var baris = -1, pakai = 0;
      for (var r = 1; r < data.length; r++) {
        if (normal_(data[r][0]) === email && normal_(data[r][1]) === normal_(produk)) {
          baris = r + 1; pakai = Number(data[r][2]) || 0; break;
        }
      }
      if (p.aksi === 'kuota') {
        return jsonOut_({ ok: true, beli: false, sisa: Math.max(0, batas - pakai), batas: batas });
      }
      if (pakai >= batas) return jsonOut_({ ok: false, beli: false, sisa: 0, batas: batas });
      pakai++;
      if (baris < 0) sh.appendRow([email, produk, pakai, new Date()]);
      else sh.getRange(baris, 3, 1, 2).setValues([[pakai, new Date()]]);
      return jsonOut_({ ok: true, beli: false, sisa: batas - pakai, batas: batas });
    } finally {
      lock.releaseLock();
    }
  }
  return jsonOut_({ ok: false, error: 'aksi tidak dikenal' });
}

function sheetUji_() {
  var ss = SpreadsheetApp.getActive();
  var sh = ss.getSheetByName(SHEET_UJI);
  if (!sh) {
    sh = ss.insertSheet(SHEET_UJI);
    sh.appendRow(['Email', 'Produk', 'Pakai', 'Terakhir']);
  }
  return sh;
}

function sudahBeli_(email, produk) {
  email = normal_(email);
  produk = normal_(produk);
  if (!email || !produk) return false;
  var sheets = SpreadsheetApp.getActive().getSheets();
  for (var s = 0; s < sheets.length; s++) {
    if (sheets[s].getName() === SHEET_UJI) continue;
    var data = sheets[s].getDataRange().getValues();
    if (data.length < 2) continue;
    var head = data[0].map(normal_);
    var iEmail = head.indexOf('email');
    var iProduk = head.indexOf('produk');
    if (iEmail < 0 || iProduk < 0) continue;
    for (var r = 1; r < data.length; r++) {
      if (normal_(data[r][iEmail]) !== email) continue;
      if (normal_(data[r][iProduk]).indexOf(produk) >= 0) return true;
    }
  }
  return false;
}

function normal_(x) {
  return String(x == null ? '' : x).trim().toLowerCase().replace(/\s+/g, ' ');
}

function jsonOut_(o) {
  return ContentService.createTextOutput(JSON.stringify(o))
    .setMimeType(ContentService.MimeType.JSON);
}
