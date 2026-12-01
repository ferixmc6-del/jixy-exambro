# Jixys Overlay

A native Android (Kotlin + Jetpack Compose) floating assistant starter. Minimum Android: 9 / API 28.

## Fitur

- Layar pengaturan Material 3 dark, palet #0F0F0F / #1E1E1E / #00E5FF.
- Bubble overlay yang dapat digeser dan menempel di tepi layar; opacity dapat diubah dari menu.
- JixyGPT dalam jendela terpisah yang mengizinkan sentuhan di luar jendela (`FLAG_NOT_FOCUSABLE` dan `FLAG_NOT_TOUCH_MODAL`). Saat kolom pesan difokuskan, `FLAG_NOT_FOCUSABLE` dilepas agar keyboard Android dapat tampil; `FLAG_NOT_TOUCH_MODAL` tetap aktif.
- Lampiran gambar melalui `Intent.ACTION_GET_CONTENT` (`image/*`) dan pratinjau thumbnail.
- Gemini multimodal melalui Coroutines/IO. Gambar dikecilkan dan dikompresi JPEG sebelum di-base64-kan.
- Crop AI dan Translate menggunakan screenshot Accessibility, selector area, dan OCR ML Kit Latin. Translate menyalin hasil OCR ke clipboard dan mengirim permintaan terjemahan ke JixyGPT.

## Menyiapkan Gemini API key

Tambahkan baris ini ke `local.properties` di direktori root proyek:

```properties
GEMINI_API_KEY=YOUR_GEMINI_API_KEY
```

Gradle memasukkannya ke `BuildConfig.GEMINI_API_KEY`; `local.properties` sudah masuk `.gitignore`. Alternatif CI: set environment variable `GEMINI_API_KEY`. Jangan commit file lokal atau membagikan APK yang dibuat dengan key pribadi tanpa mempertimbangkan bahwa key di aplikasi client dapat diekstrak. Batasi key dengan kebijakan/quota yang sesuai.

## Build

```bash
./gradlew assembleDebug
```

APK debug, jika build berhasil, berada di `app/build/outputs/apk/debug/app-debug.apk`.

## Aktivasi dan penggunaan

1. Pasang APK, buka Jixys Overlay.
2. Izinkan tampil di atas aplikasi lain.
3. Aktifkan layanan **Jixys screen capture helper** di Pengaturan Aksesibilitas Android. Layanan tidak membaca isi jendela (canRetrieveWindowContent=false); dipakai hanya ketika pengguna menekan Crop AI/Translate.
4. Izinkan akses gambar. API key Gemini harus tersedia saat build untuk panggilan Gemini.
5. Ketuk bubble J untuk membuka menu. Seret untuk memindahkan; bubble akan menempel ke sisi terdekat.
6. Untuk crop, tarik pada screenshot untuk memilih area lalu tekan tombol aksi.

## Batasan screenshot Android

Aplikasi ini **tidak menggunakan MediaProjection**. Aksi global screenshot Accessibility tidak konsisten antar-OEM/versi: beberapa perangkat menyimpan gambar ke MediaStore, sementara yang lain hanya menampilkan pratinjau sistem atau memerlukan pengguna menekan Save. Aplikasi mencari gambar baru di galeri setelah aksi dan akan menampilkan pesan jika tidak ditemukan. Ini berarti Crop AI/Translate tidak dapat dijamin bekerja di setiap ROM tanpa penyesuaian vendor atau alur simpan manual. Android versi baru juga dapat membatasi akses gambar melalui kebijakan sistem. Screenshot mungkin memuat data sensitif; gunakan hanya atas tindakan eksplisit pengguna.

## QA yang masih perlu di perangkat

- Build/compile dan pemeriksaan source dapat dilakukan di CI/SDK Android.
- Smoke test overlay, keyboard non-modal, perilaku accessibility screenshot, izin media, OCR, dan unggah Gemini harus dilakukan pada perangkat Android 9 serta versi target. Emulator/perangkat dengan OEM berbeda dapat mengubah alur penyimpanan screenshot.
- Tidak ada tes otomatis yang mensimulasikan izin khusus sistem/Accessibility.
