/**
 * CEK LOGIN PER APLIKASI + JATAH UJI COBA (untuk Ubah Nada Video dan aplikasi berikutnya)
 *
 * Isi file ini menggantikan doGet dari apps-script-cek-per-aplikasi.gs (repo olah-nilai-siswa).
 * aksi=cek tetap sama persis, jadi katrol-nilai dan olah-nilai-siswa tetap jalan.
 * Tambahan:
 *   aksi=kuota  -> { ok, beli, sisa, batas }   (cek sisa jatah tanpa mengurangi)
 *   aksi=pakai  -> { ok, beli, sisa, batas }   (kurangi 1 jatah; ok=false kalau sudah habis)
 * Jatah dihitung per email DAN per browser (parameter perangkat). Yang dipakai adalah yang paling banyak,
 * jadi ganti email di browser yang sama tidak menambah jatah.
 * Dicatat di sheet "Uji Coba" (per email) dan "Uji Coba Perangkat" (per browser), dibuat otomatis.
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
var SHEET_PERANGKAT = 'Uji Coba Perangkat';
// Jumlah konversi gratis per email, per produk. Produk yang tidak ada di sini tidak punya jatah gratis.
var JATAH_GRATIS = {
  'aplikasi ubah nada video': 5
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
    var perangkat = String(p.perangkat || '').replace(/[^\w-]/g, '').slice(0, 64);
    var lock = LockService.getScriptLock();
    lock.waitLock(10000);
    try {
      var cE = hitung_(SHEET_UJI, ['Email', 'Produk', 'Pakai', 'Terakhir'], email, produk);
      var cP = perangkat ? hitung_(SHEET_PERANGKAT, ['Perangkat', 'Produk', 'Pakai', 'Terakhir', 'Email terakhir'], perangkat, produk) : null;
      var pakai = Math.max(cE.pakai, cP ? cP.pakai : 0);
      if (p.aksi === 'kuota') {
        return jsonOut_({ ok: true, beli: false, sisa: Math.max(0, batas - pakai), batas: batas });
      }
      if (pakai >= batas) return jsonOut_({ ok: false, beli: false, sisa: 0, batas: batas });
      simpan_(cE, [email, produk, cE.pakai + 1, new Date()]);
      if (cP) simpan_(cP, [perangkat, produk, cP.pakai + 1, new Date(), email]);
      return jsonOut_({ ok: true, beli: false, sisa: Math.max(0, batas - pakai - 1), batas: batas });
    } finally {
      lock.releaseLock();
    }
  }
  return jsonOut_({ ok: false, error: 'aksi tidak dikenal' });
}

function hitung_(nama, kepala, kunci, produk) {
  var ss = SpreadsheetApp.getActive();
  var sh = ss.getSheetByName(nama);
  if (!sh) { sh = ss.insertSheet(nama); sh.appendRow(kepala); }
  var data = sh.getDataRange().getValues();
  for (var r = 1; r < data.length; r++) {
    if (normal_(data[r][0]) === normal_(kunci) && normal_(data[r][1]) === normal_(produk)) {
      return { sh: sh, baris: r + 1, pakai: Number(data[r][2]) || 0 };
    }
  }
  return { sh: sh, baris: -1, pakai: 0 };
}

function simpan_(c, nilai) {
  if (c.baris < 0) c.sh.appendRow(nilai);
  else c.sh.getRange(c.baris, 1, 1, nilai.length).setValues([nilai]);
}

function sudahBeli_(email, produk) {
  email = normal_(email);
  produk = normal_(produk);
  if (!email || !produk) return false;
  var sheets = SpreadsheetApp.getActive().getSheets();
  for (var s = 0; s < sheets.length; s++) {
    var nm = sheets[s].getName();
    if (nm === SHEET_UJI || nm === SHEET_PERANGKAT) continue;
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
