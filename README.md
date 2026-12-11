# INSLOLO

Client Android (Kotlin) tidak resmi untuk API Melolo (com.worldance.drama / api.tmtreader.com).
Dibangun dari hasil reverse engineering; 100% kode sendiri (bukan repack APK asli).

## Struktur

- `engine/` — modul JVM murni (tanpa dependency Android):
  - `MeloloSign.kt` — mesin signing ByteDance: SM3, Simon128/256, Argus, Ladon, Gorgon, protobuf varint.
  - `MeloloClient.kt` — client API: build URL + sign headers + HTTP.
  - Bisa di-test langsung di JVM: `gradle :engine:run`.
- `app/` — aplikasi Android (UI search + browse episode), pakai mesin di atas.

## Fitur v1

- Search drama (GET `/i18n_novel/search/page/v1/`) — terverifikasi code 0.
- Detail drama + daftar episode (POST `/novel/player/video_detail/v1/`) — terverifikasi code 0.
- Download/URL video: BELUM — endpoint video model (`multi_video_model`) butuh signing metasec
  native (libmetasec_ml.so) yang belum tembus tanpa oracle VM. Lihat repo `melolo-re` untuk oracle.

## Build

Syarat: JDK 17, Android SDK (platform 34 + build-tools 34), Gradle 8.7.

```bash
# test engine (JVM, tanpa Android SDK)
gradle :engine:run

# build APK debug
gradle :app:assembleDebug
# hasil: app/build/outputs/apk/debug/app-debug.apk
```

## Catatan

Ini client tidak resmi. Endpoint dan identitas device disediakan sebagai default untuk riset;
pakai dengan risiko sendiri dan sesuai kebijakan penyedia layanan.
