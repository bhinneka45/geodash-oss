# GeoDash OSS

Game platformer ritme 2D untuk Android, terinspirasi genre "geometry dash". Seluruh kode, grafis, dan level dibuat orisinal. Dibangun dengan Kotlin + Canvas bawaan Android (tanpa dependensi tambahan).

## Kontrol
Kubus: tahan layar untuk lompat; makin lama ditahan makin tinggi dan jauh (ketuk singkat = lompat pendek).
Pesawat: tahan untuk naik, lepas untuk turun.

## Build
APK debug dibangun otomatis lewat GitHub Actions (tab **Actions** -> artifact `geodash-oss-debug`).

## Peta jalan
1. [x] Fondasi: game loop, kubus, lompat, lantai bergulir
2. [x] Rintangan: duri, blok, tabrakan
3. [x] Level dari file, progress bar, mati/ulang
4. [x] Lompatan variabel, mode pesawat, portal gravitasi, pad lompat
5. [ ] Musik/SFX, menu, skin, simpan skor
6. [ ] Rilis

## Membuat level
Level ada di `app/src/main/assets/levels/` (format teks, lihat `Level.kt`):
`#` blok, `^` duri, `v` duri menggantung, `P`/`p` pad lompat (atas/bawah), `S` portal pesawat, `C` portal kubus,
`U`/`D` portal gravitasi terbalik/normal, `.` kosong. Baris paling bawah = lantai; tinggi ideal 7 baris.
Cek apakah level bisa diselesaikan: `python3 tools/check_level.py app/src/main/assets/levels/level1.txt`.

## Musik
`app/src/main/res/raw/music_loop.wav` dibuat dengan `python3 tools/gen_music.py app/src/main/res/raw/music_loop.wav` (komposisi orisinal, perlu numpy).
