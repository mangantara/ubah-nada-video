# Ubah Nada Video

Aplikasi web untuk menurunkan atau menaikkan nada lagu di video tanpa mengubah tempo. Gambar video disalin apa adanya (tidak di-encode ulang), hasilnya MP4. Semua diproses di browser HP atau komputer, video tidak diunggah ke mana pun.

- `index.html`: seluruh aplikasi dalam satu file (UI, login, jatah gratis).
- `core.js`, `core.wasm`: FFmpeg untuk browser (@ffmpeg/core 0.12.10, MIT/LGPL).
- `stretch.js`: Signalsmith Stretch 1.3.2 (MIT) untuk mengubah nada.
- `apps-script-jatah-uji-coba.gs`: Google Apps Script untuk login per aplikasi dan jatah 5 lagu gratis. Menggantikan `doGet` dari `apps-script-cek-per-aplikasi.gs` di repo olah-nilai-siswa; `aksi=cek` tetap sama.

## Login dan pembelian

Sama seperti aplikasi lain: pengguna masuk dengan email. Email yang ada di sheet pembeli dengan Produk `Aplikasi Ubah Nada Video` mendapat akses penuh. Pengguna lain mendapat 5 lagu gratis, dihitung per email dan per browser (sheet `Uji Coba` dan `Uji Coba Perangkat`), mana yang lebih banyak terpakai. Setelah habis, aplikasi menampilkan tombol ke halaman produk di Lynk (`LYNK_URL` di `index.html`).
