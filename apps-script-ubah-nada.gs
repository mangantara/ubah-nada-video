/**
 * APPS SCRIPT TERPISAH KHUSUS UBAH NADA VIDEO
 * Tidak mengubah Apps Script katrol-nilai / olah-nilai-siswa sama sekali.
 * Memakai spreadsheet pembeli yang SAMA (yang diisi Lynk). Script ini membaca daftar pembeli,
 * lalu menambahkan dua tab baru di spreadsheet itu: "Uji Coba" dan "Uji Coba Perangkat".
 * Kolom di tab baru sengaja tidak bernama "Email"/"Produk", jadi script lama tidak membacanya.
 *
 *   aksi=kuota  -> { ok, beli, sisa, batas }   (cek sisa jatah tanpa mengurangi)
 *   aksi=pakai  -> { ok, beli, sisa, batas }   (kurangi 1 jatah; ok=false kalau sudah habis)
 * Jatah dihitung per email DAN per browser (parameter perangkat); yang paling banyak terpakai yang dipakai.
 *
 * CARA PASANG:
 * 1. Buka https://script.google.com lalu klik Proyek baru (New project). Ini proyek script baru,
 *    BUKAN spreadsheet baru, dan Apps Script lama tidak disentuh.
 * 2. Hapus isi Code.gs, tempel seluruh file ini.
 * 3. Isi SHEET_ID di bawah dengan ID spreadsheet pembeli yang sudah ada (yang diisi oleh Lynk).
 *    ID adalah bagian link di antara /d/ dan /edit, contoh:
 *    https://docs.google.com/spreadsheets/d/INI_ID_NYA/edit
 * 4. Simpan, lalu Terapkan (Deploy) > Penerapan baru (New deployment) > Jenis: Aplikasi web (Web app).
 *    Jalankan sebagai: Saya (Me). Yang memiliki akses: Siapa saja (Anyone). Klik Terapkan dan izinkan akses.
 * 5. Salin URL yang berakhiran /exec dan kirimkan untuk dipasang di aplikasi.
 */

var SHEET_ID = 'ISI_ID_SPREADSHEET_PEMBELI';
var PRODUK_BAWAAN = 'Aplikasi Ubah Nada Video';
var SHEET_UJI = 'Uji Coba';
var SHEET_PERANGKAT = 'Uji Coba Perangkat';
// Jumlah konversi gratis per email, per produk. Produk yang tidak ada di sini tidak punya jatah gratis.
var JATAH_GRATIS = {
  'aplikasi ubah nada video': 5
};

function doGet(e) {
  var p = (e && e.parameter) || {};
  var produk = String(p.produk || PRODUK_BAWAAN);
  if (p.aksi === 'kuota' || p.aksi === 'pakai') {
    var email = normal_(p.email);
    if (!/^\S+@\S+\.\S+$/.test(email)) return jsonOut_({ ok: false, error: 'email tidak valid' });
    if (sudahBeli_(email, produk)) return jsonOut_({ ok: true, beli: true, sisa: -1, batas: 0 });
    var batas = JATAH_GRATIS[normal_(produk)] || 0;
    var perangkat = String(p.perangkat || '').replace(/[^\w-]/g, '').slice(0, 64);
    var lock = LockService.getScriptLock();
    lock.waitLock(10000);
    try {
      var cE = hitung_(SHEET_UJI, ['Email pengguna', 'Aplikasi', 'Pakai', 'Terakhir'], email, produk);
      var cP = perangkat ? hitung_(SHEET_PERANGKAT, ['Perangkat', 'Aplikasi', 'Pakai', 'Terakhir', 'Email terakhir'], perangkat, produk) : null;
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
  var ss = SpreadsheetApp.openById(SHEET_ID);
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
  var sheets = SpreadsheetApp.openById(SHEET_ID).getSheets();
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
