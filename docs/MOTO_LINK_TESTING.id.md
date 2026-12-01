# RYDNEX LINK: build, install, dan tes

Panduan untuk mengetes RYDNEX (head unit) bersama RYDNEX LINK (HP utama) dari branch `moto-link`.

## 1. Build

Semua perintah dijalankan dari folder `android/` di checkout utama. Build head unit butuh `android/local.properties` dan `android/app/secure.properties` (kunci rilis), yang sudah ada di checkout ini.

**Head unit (RYDNEX), release fdroid:**

```bash
./gradlew :app:assembleFdroidRelease -Parm64
```

Hasilnya: `android/app/build/outputs/apk/fdroid/release/OrganicMaps-<versi>-fdroid-release.apk`. Build pertama sekitar 10 menit, berikutnya lebih cepat.

Harus build **release fdroid**, bukan debug. Head unit memakai build yang ditandatangani kunci rilis, dan build dengan tanda tangan lain tidak bisa dipasang menimpa tanpa uninstall. Uninstall menghapus peta dan data.

**HP utama (RYDNEX LINK), debug:**

```bash
./gradlew :motolink:assembleDebug
```

Hasilnya: `android/motolink/build/outputs/apk/debug/motolink-debug.apk`.

**Unit test (opsional, cepat):**

```bash
./gradlew :motolink-protocol:test :motolink:testDebugUnitTest
```

## 2. Install

Cek kedua perangkat terlihat oleh adb (USB atau Wireless debugging):

```bash
adb devices -l
```

Head unit muncul sebagai `Zenfone_Max_Pro_M1`, HP utama sebagai `SM_S711B`. Pakai nama serial dari daftar itu di perintah berikut.

**Head unit** (`-r` = timpa, data tetap):

```bash
adb -s <serial-head-unit> install -r app/build/outputs/apk/fdroid/release/OrganicMaps-*-fdroid-release.apk
```

**HP utama:**

```bash
adb -s <serial-hp> install -r motolink/build/outputs/apk/debug/motolink-debug.apk
```

Jangan pernah `adb uninstall id.moto.nav` di head unit.

Setelah install pertama di HP, buka RYDNEX LINK dan selesaikan daftar **Setup**: Nearby devices, Pair, Notification access, Location, Notifications, Full-screen alarm, dan Run in background. Kalau Notification access tidak bisa ditekan, ketuk kotak "If access is greyed out" lalu aktifkan **Allow restricted settings** lewat menu ⋮.

## 3. Cara tes

Lihat log kedua sisi sambil mengetes:

```bash
adb -s <serial-head-unit> logcat -s MotoLink
```

```bash
adb -s <serial-hp> logcat -s MotoLink
```

### Link dan baterai (M1)
- [ ] Kunci kontak ON → dalam sekitar 10 detik RYDNEX LINK menampilkan **Connected** dan head unit memunculkan toast "Phone connected".
- [ ] **Settings → Phone link** di head unit menampilkan nama HP, baterai, "since …", versi RYDNEX LINK, serta tombol **Find phone** dan **Forget phone**.
- [ ] Baterai HP tampil di samping jam head unit. Baterai head unit tampil di kartu status RYDNEX LINK.
- [ ] Kunci kontak OFF lalu ON lagi → tersambung sendiri tanpa membuka app.
- [ ] HP dikantongi dengan layar mati selama perjalanan (sekitar 1 jam) → link tetap hidup.

### Notifikasi dan panggilan (M2)
- [ ] RYDNEX LINK → **Notifications**: nyalakan WhatsApp. Semua app lain mati di awal.
- [ ] Kirim pesan WhatsApp ke HP → banner 5 detik di head unit dengan ikon WhatsApp, label "WHATSAPP · jam", dan nama pengirim. Pesan juga masuk ke halaman Notifications di kanan bawah.
- [ ] Buka atau hapus notifikasi itu di HP → barisnya hilang dari head unit.
- [ ] App yang dimatikan tidak muncul di head unit.
- [ ] **Hide message text** nyala → banner hanya menampilkan app dan pengirim.
- [ ] Lebih dari 5 pesan dalam 10 detik dari satu app → muncul satu ringkasan "N new notifications".
- [ ] Telepon biasa masuk → banner hijau "INCOMING CALL" dengan nama penelepon. Banner hilang saat diangkat atau ditolak di HP.
- [ ] Panggilan WhatsApp masuk → banner "WHATSAPP CALL".

### Cuaca (M3)
- [ ] RYDNEX LINK menampilkan kartu **Weather** (suhu, kondisi, kota, info hujan, jam update).
- [ ] Head unit saat tidak navigasi: kartu kanan atas berisi cuaca dengan grafik hujan 12 jam dan status GPS kecil.
- [ ] Saat navigasi, kartu kanan atas kembali ke belokan dan ETA.
- [ ] Kalau jam berikutnya ≥ 60% hujan → banner "Rain expected around …" dengan ikon hujan.
- [ ] Panel kanan bawah hanya berisi Music dan Notifications.

### Kirim tempat (M5)
- [ ] Google Maps → pilih tempat → **Share → RYDNEX LINK** → RYDNEX LINK terbuka dengan sheet: nama, alamat, koordinat "exact pin", peta kecil, dan tombol Navigate, Show on map, serta Save place.
- [ ] **Navigate** saat tidak navigasi → rute langsung dimulai di head unit.
- [ ] **Navigate** saat sedang navigasi → banner "PLACE FROM PHONE" dengan tombol **Go**. Rute lama tetap jalan sampai Go ditekan.
- [ ] **Show on map** → peta head unit zoom ke tempat itu, plus banner dengan Go.
- [ ] **Save place** → tempat masuk ke **Saved places** di head unit.
- [ ] Share saat motor mati → di kartu Places muncul "waiting for RYDNEX". Setelah kunci kontak ON, statusnya berubah menjadi "sent".
- [ ] Ketuk tempat di kartu Places → sheet yang sama terbuka lagi.

### Find phone (M4)
- [ ] HP dalam mode senyap. Di head unit: menu aplikasi → **Find phone**, atau **Settings → Phone link → Find phone**.
- [ ] HP berbunyi keras, dan layar merah "RYDNEX is looking for this phone" muncul di atas lock screen.
- [ ] Tekan **Found it** di HP → bunyi berhenti dan modal di head unit tertutup.
- [ ] Ulangi, lalu tekan **Found it** di head unit → HP berhenti berbunyi.
- [ ] Biarkan → berhenti sendiri setelah 60 detik.
- [ ] Volume alarm HP kembali seperti sebelum dites.

### Chronos dihapus (M6)
- [ ] Tidak ada lagi tulisan "Chronos" di head unit (Settings, Setup, menu aplikasi).
- [ ] App Chronos di HP boleh di-uninstall. Semua fitur di atas tetap jalan.

## Kalau ada masalah

- **Tidak tersambung:** cek Bluetooth kedua perangkat, lalu lihat log `MotoLink`. Kalau RYDNEX LINK menulis "Pair again", buka **Settings → Phone link → Pair new phone** di head unit lalu tekan **Pair** di HP.
- **Share gagal ("Couldn't find a location"):** kirim teks share-nya. Di build debug, langkah redirect tercatat di log sebagai `Shared link: …`.
- **Cuaca tidak update saat HP di saku:** catat jamnya. Android bisa memblokir akses lokasi untuk app yang sedang di background.
