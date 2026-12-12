# GeoDash OSS

Game platformer ritme 2D untuk Android, terinspirasi genre "geometry dash". Seluruh kode, grafis, dan level dibuat orisinal. Dibangun dengan Kotlin + Canvas bawaan Android (tanpa dependensi tambahan).

## Kontrol
Sentuh layar untuk melompat. Tahan untuk lompat terus.

## Build
APK debug dibangun otomatis lewat GitHub Actions (tab **Actions** -> artifact `geodash-oss-debug`).

## Peta jalan
1. [x] Fondasi: game loop, kubus, lompat, lantai bergulir
2. [ ] Rintangan: duri, blok, tabrakan
3. [ ] Level dari file, progress bar, mati/ulang
4. [ ] Mode pesawat, portal gravitasi, pad lompat
5. [ ] Musik/SFX, menu, skin, simpan skor
6. [ ] Rilis

## Membuat level
Level ada di `app/src/main/assets/levels/` (format teks, lihat `Level.kt`):
`#` = blok, `^` = duri, `.` = kosong; baris paling bawah = lantai.

## Musik
`app/src/main/res/raw/music_loop.wav` dibuat dengan `python3 tools/gen_music.py app/src/main/res/raw/music_loop.wav` (komposisi orisinal, perlu numpy).
