# Ubah Nada Video

Aplikasi web untuk menurunkan atau menaikkan nada lagu di video tanpa mengubah tempo. Gambar video disalin apa adanya (tidak di-encode ulang), hasilnya MP4. Semua diproses di browser HP atau komputer, video tidak diunggah ke mana pun.

- `index.html`: seluruh aplikasi dalam satu file (UI, login, jatah gratis).
- `core.js`, `core.wasm`: FFmpeg untuk browser (@ffmpeg/core 0.12.10, MIT/LGPL).
- `stretch.js`: Signalsmith Stretch 1.3.2 (MIT) untuk mengubah nada.
- `apps-script-ubah-nada.gs`: Google Apps Script terpisah khusus aplikasi ini (URL dan spreadsheet sendiri). Hanya membaca sheet pembeli lama, tidak mengubah script katrol-nilai dan olah-nilai-siswa. Cara pasang ada di bagian atas file.

## Login dan pembelian

Sama seperti aplikasi lain: pengguna masuk dengan email. Email yang ada di sheet pembeli dengan Produk `Aplikasi Ubah Nada Video` mendapat akses penuh. Pengguna lain mendapat 5 lagu gratis, dihitung per email dan per browser (sheet `Uji Coba` dan `Uji Coba Perangkat`), mana yang lebih banyak terpakai. Setelah habis, aplikasi menampilkan tombol ke halaman produk di Lynk (`LYNK_URL` di `index.html`).

## Aplikasi Android (folder `android/`)

Versi native yang lebih cepat: video disalin dengan MediaExtractor/MediaMuxer, audio didecode dan diencode dengan MediaCodec bawaan HP, nada diubah oleh Signalsmith Stretch (C++, lewat JNI). Login dan jatah memakai Apps Script yang sama. APK dibuat otomatis oleh GitHub Actions (`.github/workflows/android.yml`) dan diterbitkan di halaman Releases.
