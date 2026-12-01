# Jixys Overlay

A native Android (Kotlin + Jetpack Compose) floating assistant starter. Minimum Android: 9 / API 28.

## Fitur

- Layar pengaturan Material 3 dark, palet #0F0F0F / #1E1E1E / #00E5FF.
- Bubble overlay yang dapat digeser dan menempel di tepi layar; opacity dapat diubah dari menu.
- JixyGPT dalam jendela Compose yang dapat digeser dari header dan diubah ukurannya dari sudut kanan bawah, dengan batas ukuran/posisi layar. Sentuhan luar diteruskan saat idle; selama drag/resize sentuhan luar dimodal-kan sementara. Fokus keyboard mengatur `FLAG_NOT_FOCUSABLE` secara dinamis.
- Chat memakai `LazyColumn` dengan auto-scroll saat pesan/IME berubah, animasi masuk untuk gelembung pesan, dan tombol kirim yang berdenyut saat ada permintaan.
- Lampiran gambar melalui `Intent.ACTION_GET_CONTENT` (`image/*`) dan pratinjau thumbnail.
- Groq Chat Completions multimodal melalui Coroutines/IO dengan model vision `qwen/qwen3.8-27b`. Gambar dikecilkan dan dikompresi JPEG sebelum dikirim sebagai Base64.
- Crop AI dan Translate menggunakan screenshot Accessibility, selector area, dan OCR ML Kit Latin. Translate menyalin hasil OCR ke clipboard dan mengirim permintaan terjemahan ke JixyGPT.

## Menyiapkan Groq API key

Tambahkan baris ini ke `local.properties` di direktori root proyek:

```properties
GROQ_API_KEY=YOUR_GROQ_API_KEY
```

Gradle memasukkannya ke `BuildConfig.GROQ_API_KEY`; `local.properties` sudah masuk `.gitignore`. Alternatif CI: set environment variable `GROQ_API_KEY` (environment variable memiliki prioritas jika keduanya diatur). Jangan commit file lokal atau membagikan APK yang dibuat dengan key pribadi tanpa mempertimbangkan bahwa key yang dimasukkan ke aplikasi client dapat diekstrak. Batasi key dengan kebijakan/quota yang sesuai.

## Build

```bash
./gradlew assembleDebug
```

APK debug, jika build berhasil, berada di `app/build/outputs/apk/debug/app-debug.apk`.

## Aktivasi dan penggunaan

1. Pasang APK, buka Jixys Overlay.
2. Izinkan tampil di atas aplikasi lain.
3. Aktifkan layanan **Jixys screen capture helper** di Pengaturan Aksesibilitas Android. Layanan tidak membaca isi jendela (canRetrieveWindowContent=false); dipakai hanya ketika pengguna menekan Crop AI/Translate.
4. Izinkan akses gambar. API key Groq harus tersedia saat build untuk mengirim permintaan ke endpoint Chat Completions Groq.
5. Ketuk bubble J untuk membuka menu. Seret untuk memindahkan; bubble akan menempel ke sisi terdekat.
6. Untuk crop, tarik pada screenshot untuk memilih area lalu tekan tombol aksi.

## Batasan screenshot Android

Aplikasi ini **tidak menggunakan MediaProjection**. Aksi global screenshot Accessibility tidak konsisten antar-OEM/versi: beberapa perangkat menyimpan gambar ke MediaStore, sementara yang lain hanya menampilkan pratinjau sistem atau memerlukan pengguna menekan Save. Aplikasi mencari gambar baru di galeri setelah aksi dan akan menampilkan pesan jika tidak ditemukan. Ini berarti Crop AI/Translate tidak dapat dijamin bekerja di setiap ROM tanpa penyesuaian vendor atau alur simpan manual. Android versi baru juga dapat membatasi akses gambar melalui kebijakan sistem. Screenshot mungkin memuat data sensitif; gunakan hanya atas tindakan eksplisit pengguna.

## QA yang masih perlu di perangkat

- Build/compile dan pemeriksaan source dapat dilakukan di CI/SDK Android.
- Smoke test drag/resize overlay, keyboard/IME, sentuhan luar, perilaku accessibility screenshot, izin media, OCR, serta permintaan teks dan gambar ke Groq tetap perlu dilakukan pada perangkat Android 9 serta versi target. Emulator/perangkat dengan OEM berbeda dapat mengubah alur overlay dan penyimpanan screenshot.
- Tidak ada tes otomatis yang mensimulasikan izin khusus sistem/Accessibility.
