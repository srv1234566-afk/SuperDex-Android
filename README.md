# SuperDex Android

Desktop environment dalam satu aplikasi Android (Kotlin + Jetpack Compose + Material 3), terinspirasi pengalaman desktop ala Samsung DeX. Identitas dan ikon SuperDex sendiri; tidak memakai aset Samsung.

## Status build (baca dulu)
Kode sumber ditulis dan diperiksa sintaksnya, **tetapi belum pernah di-compile atau dijalankan di perangkat**.
Lingkungan tempat kode ini dibuat tidak punya akses ke Android SDK/Google Maven, sehingga APK/AAB belum dibuat.
Kemungkinan masih ada error kompilasi kecil (mis. nama ikon, import) dan bug perilaku yang baru terlihat saat dijalankan.
Silakan build di Android Studio atau lewat GitHub Actions di bawah, lalu kirim log error jika ada.

## Membuka & menjalankan
1. Buka folder ini di Android Studio (Ladybug atau lebih baru), tunggu Gradle Sync.
2. Pilih perangkat/emulator (Android 8.0+) lalu Run.

## Membuat APK / AAB
- Android Studio: *Build → Build Bundle(s) / APK(s)*.
- Terminal: `./build.sh` → hasil di `dist/` (`SuperDex-debug.apk`, `SuperDex-release.apk`, `SuperDex-release.aab`).
- Tanpa Android Studio: unggah proyek ke GitHub; workflow `.github/workflows/build.yml` membuat ketiga berkas dan menyimpannya sebagai artifact.

### Penandatanganan release
Salin `keystore.properties.example` → `keystore.properties` dan isi. Buat keystore:
`keytool -genkeypair -v -keystore superdex-release.jks -alias superdex -keyalg RSA -keysize 2048 -validity 10000`
Tanpa `keystore.properties`, APK release ditandatangani kunci debug (cukup untuk uji, **tidak** untuk Google Play).

## Fitur
- **Desktop**: wallpaper (5 bawaan + gambar sendiri), ikon yang bisa diseret (posisi tersimpan, tukar tempat), menu tekan-lama.
- **Taskbar**: launcher, aplikasi favorit + jendela terbuka, tampilkan desktop, notifikasi, quick settings, jam/tanggal.
- **Window manager**: jendela mengambang, seret, resize (kanan/bawah/pojok), minimize, maximize (ketuk dua kali judul), close, banyak jendela sekaligus. Di layar sempit (<600dp) jendela otomatis maximize.
- **Aplikasi**: Files (jelajah, buat, ganti nama, salin/potong/tempel, hapus, buka), Browser (WebView), Calculator, Notepad (simpan otomatis), Gallery (MediaStore + pemilih foto, zoom, jadikan wallpaper), Settings, Terminal (shell `sh` asli di sandbox), Calendar (acara tersimpan).
- **Notification Center**: menampilkan peristiwa dari SuperDex sendiri (lihat batasan).
- **Mode gelap/terang**, animasi transisi, layout responsif.
- **Keyboard**: Ctrl+Spasi launcher, Alt+Tab, Alt+F4, Meta+↑/↓/D/E, Ctrl+Alt+T/N/Q, Esc.

## Batasan Android (jujur)
- **Wi-Fi, Bluetooth, Mode Pesawat** tidak bisa di-toggle aplikasi biasa; tombol membuka panel/pengaturan resmi dan status dibaca ulang saat kembali.
- **Kecerahan** hanya untuk jendela SuperDex; **volume media** dan **mode gelap** berubah langsung.
- **Notification Center** tidak membaca notifikasi aplikasi lain (butuh izin Notification Listener dari pengguna; belum diimplementasikan).
- **Monitor eksternal**: SuperDex beradaptasi dengan ukuran layar tempat ia berjalan. Memindahkan aplikasi ke monitor adalah tugas mode desktop Android/OEM (mis. Samsung DeX, desktop mode Android 15+); SuperDex tidak membuat layar kedua sendiri.
- **Jendela aplikasi pihak ketiga** tidak bisa ditanam; "multitasking" berlaku untuk aplikasi internal.
- **Files**: akses penyimpanan bersama memakai `MANAGE_EXTERNAL_STORAGE`. Google Play membatasi izin ini; untuk rilis Play, hapus izin itu dan beralih ke Storage Access Framework.
- **Terminal** berjalan dengan hak akses aplikasi (bukan root), dibatasi 15 detik per perintah.
- Dapat dipilih sebagai aplikasi Home (intent HOME), tetapi tidak menggantikan antarmuka sistem.

## Struktur
`data/` state, penyimpanan, kontrol sistem · `wm/` window manager · `ui/` desktop, taskbar, panel, tema · `apps/` delapan aplikasi.
