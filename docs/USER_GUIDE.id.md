# Panduan pengguna RYDNEX

[English](USER_GUIDE.md)

Panduan ini membahas cara memasang RYDNEX di HP cadangan yang dipasang di motor, dan cara memakainya di jalan.

- [1. Yang dibutuhkan](#1-yang-dibutuhkan)
- [2. Install dan setup awal](#2-install-dan-setup-awal)
- [3. Layar utama](#3-layar-utama)
- [4. Navigasi](#4-navigasi)
- [5. Perintah suara](#5-perintah-suara)
- [6. Tempat tersimpan](#6-tempat-tersimpan)
- [7. Menghubungkan HP utama (RYDNEX LINK)](#7-menghubungkan-hp-utama-rydnex-link)
- [8. Tombol intercom untuk perintah suara (lanjutan)](#8-tombol-intercom-untuk-perintah-suara-lanjutan)
- [9. Dock dan menu aplikasi](#9-dock-dan-menu-aplikasi)
- [10. Trips](#10-trips)
- [11. Settings](#11-settings)
- [12. Otomatis ikut kunci kontak (root)](#12-otomatis-ikut-kunci-kontak-root)
- [13. Update](#13-update)
- [14. Mengatasi masalah](#14-mengatasi-masalah)

Catatan: tampilan app memakai bahasa Inggris, jadi nama menu dan tombol di panduan ini ditulis apa adanya.

## 1. Yang dibutuhkan

- HP Android cadangan dengan prosesor 64-bit ARM. Disarankan Android 9 ke atas.
- Ruang kosong sekitar 3 GB untuk peta, suara panduan, dan model suara.
- Holder HP. Sebaiknya juga ada colokan USB dari motor, karena layar tetap menyala selama HP dicas.
- Opsional:
  - Intercom helm Bluetooth, untuk mendengar arah dan memberi perintah suara.
  - HP utama dengan app **RYDNEX LINK**, untuk notifikasi, telepon, cuaca, dan kirim tempat.
  - Root (Magisk), untuk fitur ikut kunci kontak.

## 2. Install dan setup awal

1. Di HP head unit, download `RYDNEX-vX.Y.Z-arm64.apk` terbaru dari [Releases](https://github.com/edgarjuvianno/moto-nav/releases/latest), lalu buka. Izinkan instalasi dari browser atau file manager kalau diminta.
2. Tekan tombol Home, lalu pilih **RYDNEX** → **Always** supaya RYDNEX jadi layar utama. Kalau tidak muncul pilihan, buka **Pengaturan Android → Aplikasi → Aplikasi default → Aplikasi layar utama**.
3. Buka RYDNEX, lalu izinkan **Lokasi** dan **Notifikasi**.
4. Buka menu aplikasi (tombol kotak-kotak di kiri bawah) → **Settings**. Selama masih ada langkah yang belum beres, Settings terbuka di **Setup**:
   - **Needed:** **Home screen**, **Location**, dan **Guidance voice**. Tekan **Set**, **Allow**, atau **Download** di sebelahnya.
   - **Features:** perintah suara, kontrol musik, koneksi HP, dan tombol intercom mati sampai kamu nyalakan. RYDNEX menjelaskan dulu apa yang dibutuhkan sebelum Android bertanya. Lihat bagian 5, 7, dan 8.
5. Download peta offline wilayahmu: **Settings → Maps**, lalu tekan **Download** di sebelah pulau.

Kalau masih ada langkah yang belum beres, RYDNEX akan mengingatkan lewat banner di layar utama.

RYDNEX berjalan sepenuhnya offline. Internet hanya dibutuhkan untuk download peta, suara, dan update, sebaiknya lewat Wi-Fi.

Bar sinyal di kanan atas menunjukkan sinyal seluler HP: satu bar abu-abu, dua atau tiga orange, empat hijau. Jumlah bar yang menyala mengikuti kekuatan sinyal.

## 3. Layar utama

<img src="screenshots/home_light.jpg" width="600" alt="Layar utama"/>

| Bagian | Fungsi |
| --- | --- |
| Kotak pencarian | Cari tempat dan alamat. Saat riding, mengetuknya langsung membuka input suara. |
| ⛽ Tombol bensin | Mencari SPBU terdekat. |
| ⭐ Tombol bintang | Daftar tempat tersimpan, dan menyimpan lokasi saat ini. |
| Kartu cuaca / kecepatan | Saat tidak navigasi: cuaca dari HP utama, atau diambil sendiri oleh head unit kalau ada internet (SIM atau hotspot), dengan grafik peluang hujan 12 jam. Kalau belum ada prakiraan terbaru, kartu menampilkan kecepatan dan status GPS. Ketuk untuk membuka Trips. |
| Panel samping | Geser atau ketuk titik untuk pindah antara **Music** dan **Notifications**. Notifications menampilkan notifikasi HP head unit sendiri dari semua aplikasi, ditambah yang dikirim RYDNEX LINK dari HP utama. Kembali ke Music setelah 15 detik. |
| Tombol kotak-kotak (kiri bawah) | Menu aplikasi, Trips, Find phone, dan Settings. Terkunci saat riding. |
| Ikon dock | Aplikasi favorit. Tekan lama ikon untuk mengatur dock. |
| Jam, tanggal, baterai | Baterai HP head unit, dan baterai HP utama setelah RYDNEX LINK tersambung. |
| 🎤 Tombol mic | Perintah suara. |

RYDNEX menganggap kamu sedang riding kalau kecepatan di atas 15 km/jam, dan berhenti setelah 20 detik di bawah 5 km/jam. Saat riding, menu aplikasi terkunci dan kotak pencarian beralih ke input suara.

**Layar mati dan nyala:** saat layar dimatikan, RYDNEX selalu kembali ke peta. Saat layar dinyalakan, animasi splash diputar.

**Kontrol musik:** supaya lagu yang diputar bisa tampil, RYDNEX butuh akses notifikasi. Aktifkan dari **Settings → Setup → Music controls**, atau ketuk judul lagu sekali.

## 4. Navigasi

1. Cari tempat, tekan tombol bensin atau bintang, atau pakai perintah suara. Hasil pencarian, detail tempat dan tempat tersimpan muncul di panel kiri, di samping peta.
2. Pilih hasil, lalu tekan **Start**. Preview rute menampilkan waktu, jarak dan titik singgah. Tekan **+ Add stop** untuk mampir di jalan, lalu tekan **Start**. Kalau sedang berkendara, navigasi langsung mulai tanpa preview.
3. Panduan suara langsung aktif tanpa perlu menekan apa-apa lagi.
4. Saat navigasi, tekan **+ Add stop** di kiri bawah, pilih tempat, cek rute barunya, lalu tekan **Continue**.

Rute selalu menghindari jalan tol dan jalan bebas hambatan.

## 5. Perintah suara

Tekan tombol 🎤 atau pakai intercom (lihat [bagian 8](#8-tombol-intercom-untuk-perintah-suara-lanjutan)), lalu bicara **dalam bahasa Inggris** setelah layar mendengarkan muncul.

| Ucapkan | Hasilnya |
| --- | --- |
| "navigate to Garut", "take me to Alun-Alun Bandung" | Mencari tempat itu dan menampilkan hasilnya |
| "find a gas station", "gas station", "fuel" | Mencari SPBU terdekat |
| "find a hospital", "pharmacy", "parking", "mosque", "ATM" | Mencari tempat sejenis di sekitar |
| "take me home", "go home" | Navigasi ke tempat tersimpan bernama **home** |
| "navigate to office" | Navigasi ke tempat tersimpan sesuai nama panggilannya |
| "next song", "previous song" | Ganti lagu |
| "pause music", "play music" | Jeda atau lanjutkan musik |
| "open Musicolet", "open apps" | Membuka aplikasi atau menu aplikasi |

Kalimat pendek dan jelas paling mudah dikenali. Kata seperti "nearest" atau "near me" boleh dipakai. Nama tempat lokal yang susah diucapkan dalam bahasa Inggris bisa salah dengar, jadi simpan tempat yang sering didatangi (lihat [bagian 6](#6-tempat-tersimpan)) dengan nama panggilan yang gampang diucapkan.

## 6. Tempat tersimpan

Bookmarks dan Trip planner kini tampil sebagai **floating left panel** di atas peta penuh dengan tab switcher cepat **`Saved | Trips`**:

- **Simpan lokasi sekarang:** tekan ⭐ → **Save my current location**.
- **Simpan tempat:** ketuk tempat di peta atau di hasil pencarian, lalu tekan **☆ Save**. Preview tempat juga menampilkan jarak dan arah kompas (**Bearing**), serta tombol **`+ Plan`** untuk langsung merencanakan rute multi-stop ke titik tersebut.
- Beri nama panggilan pendek yang gampang diucapkan, misalnya **home**, **office**, atau **gym**. Lalu bilang "take me home" atau "navigate to office".
- **Hapus:** buka **Saved** (⭐ atau menu aplikasi → **Bookmarks**), ketuk tempatnya, lalu tekan **Delete**.

## 7. Menghubungkan HP utama (RYDNEX LINK)

**RYDNEX LINK** adalah app pendamping kecil untuk HP utamamu (Android 12 ke atas). App ini tersambung ke RYDNEX lewat Bluetooth yang terenkripsi.

Yang kamu dapat:
- Notifikasi dari app yang kamu pilih, lengkap dengan ikon aslinya, tampil sebagai banner 5 detik di atas plus daftar di panel Notifications. Notifikasi yang dibuka atau dihapus di HP ikut hilang dari head unit.
- Banner **Incoming call** dengan nama penelepon, untuk telepon biasa maupun panggilan app seperti WhatsApp. Banner hilang saat panggilan diangkat atau ditolak di HP.
- Cuaca untuk lokasi HP, dengan grafik peluang hujan 12 jam dan banner peringatan kalau akan hujan dalam satu jam ke depan.
- **Kirim tempat dari HP**: di Google Maps, Waze, OsmAnd, OpenStreetMap, HERE WeGo, atau Organic Maps (atau berupa koordinat teks), tekan **Share → RYDNEX LINK**, lalu **Navigate**, **Show on map**, atau **Save place**. Kalau motor sedang mati, tempatnya menunggu dan terkirim saat RYDNEX tersambung. Saat sedang navigasi, rute baru menunggu tombol **Go** supaya rute yang berjalan tidak terganti.
- Persentase baterai HP utama, dengan peringatan saat 20% atau kurang.
- **Find phone**: buka menu aplikasi → **Find phone**. Fitur **Find phone** di RYDNEX LINK harus nyala. HP utama berdering dengan volume alarm penuh, walaupun mode senyap, sampai kamu tekan **Found it** di salah satu layar, atau selama 60 detik.

Cara setup:
1. Install `RYDNEX-LINK-…apk` dari [Releases](https://github.com/edgarjuvianno/moto-nav/releases/latest) di HP utama. Kalau Google Play Protect bilang app diblokir, lihat [Install saat diblokir Play Protect](#install-saat-diblokir-play-protect) di bawah.
2. Di head unit, nyalakan Bluetooth. Di **Settings → Setup**, nyalakan **Phone link**.
3. Di head unit, buka **Settings → Phone link → + Pair a phone**. Head unit menampilkan PIN 4 digit; mode pairing terbuka selama 2 menit. Lokasi harus menyala di pengaturan Android head unit, kalau tidak Android menyembunyikan permintaan pairing dan tombolnya abu-abu.
4. Di HP utama, buka RYDNEX LINK dan tekan **Pair with RYDNEX**. Pilih RYDNEX, lalu ketik PIN-nya. Saat pertama kali, Android menampilkan 6 digit yang sama di kedua layar: tekan **Pair** di keduanya. Setelah 3 kali PIN salah, mode pairing ditutup; tekan **+ Pair a phone** lagi untuk PIN baru. Pairing butuh RYDNEX LINK 1.6.0 atau lebih baru.
5. Di RYDNEX LINK, izinkan **Nearby devices** di bagian **Needed** kalau masih ada. Lalu nyalakan **Features** yang kamu mau: **Forward notifications & calls**, **Weather on RYDNEX**, **Link status**, dan **Find phone**. Tiap fitur menjelaskan apa yang akan diminta Android sebelum muncul prompt, dan yang dimatikan tidak butuh izin apa pun. Kalau Android tidak mau memberi akses notifikasi, app menunjukkan cara mengizinkan restricted settings (**App info → ⋮ → Allow restricted settings**).
6. Di RYDNEX LINK, buka **Notifications** dan nyalakan app yang ingin tampil di motor. Semua app mati di awal. Telepon biasa selalu masuk.

Lalu Android bertanya sekali lagi di layar head unit: izinkan. Ini membuat head unit tampil di HP sebagai perangkat Bluetooth yang terhubung (remote tombol media yang tidak mengirim apa pun), sehingga Samsung One UI bisa menyalakan Driving mode atau Routines yang terkait.

Setelah itu HP tersambung sendiri beberapa detik setelah head unit menyala. RYDNEX mengingat semua HP yang pernah di-pairing, tapi hanya HP yang dipakai yang tersambung. Di **Settings → Phone link**, tekan **Use** di sebelah HP lain untuk pindah, **Rename** untuk ganti nama, atau **Forget** untuk menghapusnya. HP yang dihapus menampilkan **Forgotten** di RYDNEX LINK sampai di-pairing lagi.

### Install saat diblokir Play Protect

Di beberapa negara, termasuk Indonesia, Google Play Protect memblokir app yang dipasang dari browser, app chat, atau file manager kalau app itu membaca notifikasi. RYDNEX LINK butuh izin itu untuk meneruskan notifikasi. Android juga bisa memblokir app dari developer yang belum terdaftar di Google. App ini aman; pakai salah satu cara berikut:

- **Matikan Play Protect sementara:** buka Play Store, ketuk foto profil → **Play Protect** → ⚙️, lalu matikan **Scan apps with Play Protect**. Install APK-nya, lalu nyalakan lagi pengaturan itu.
- **Install dari komputer lewat ADB:** nyalakan **Opsi developer → USB debugging** (atau **Wireless debugging**) di HP, lalu jalankan `adb install -r RYDNEX-LINK-…apk`. Install lewat ADB tidak diblokir.
- Kalau Android bilang developer belum terverifikasi, ada opsi lanjutan untuk mengizinkan app dari developer yang belum terverifikasi. Izinkan, lalu install lagi.

## 8. Tombol intercom untuk perintah suara (lanjutan)

Kebanyakan intercom punya fungsi asisten suara atau "redial". RYDNEX bisa mengubah **redial** jadi "mulai mendengarkan", jadi kamu bisa memberi perintah suara tanpa menyentuh layar.

1. Di **Settings → Voice**, nyalakan **Intercom redial starts voice** di akhir daftar Voice input. Izinkan **Log panggilan**, lalu pilih RYDNEX sebagai aplikasi pengalihan panggilan saat Android bertanya.
2. Pairing intercom dengan HP head unit.
3. Kembali ke peta sekali. RYDNEX akan menambahkan "RYDNEX voice" sebagai nomor terakhir yang dipanggil.
4. Di jalan, pakai fungsi **redial** di intercom. Di banyak intercom caranya ketuk dua kali tombol telepon; cek manual intercom-mu. Alih-alih menelepon, RYDNEX langsung mendengarkan.

Kalau mau redial kembali normal, matikan **Intercom redial starts voice**. Intercom akan menelepon nomor terakhir yang asli lagi.

## 9. Dock dan menu aplikasi

- **Buka menu aplikasi:** tekan tombol kotak-kotak di kiri bawah. Di bagian atas ada **Back**, **Trips**, **Find phone**, dan **Settings**.
- **Tambah aplikasi ke dock:** di menu aplikasi, tekan lama aplikasinya → **Add to dock**. Dock muat sampai 6 aplikasi.
- **Atur dock:** tekan lama ikon di dock untuk **Replace**, **Move left**, **Move right**, **Remove**, **Add shortcut**, atau **Reset to default**.

## 10. Trips

### Riwayat perjalanan

RYDNEX mencatat perjalanan secara otomatis:
- Perjalanan dimulai saat kecepatan di atas 10 km/jam dan selesai setelah berhenti 5 menit.
- Perjalanan di bawah 300 m tidak disimpan.

Buka Trips dengan mengetuk kartu kecepatan, atau dari menu. Setiap perjalanan menampilkan jam, jarak, durasi, kecepatan rata-rata, dan kecepatan tertinggi. Di bagian atas ada total untuk hari ini, 7 hari terakhir, bulan ini, dan semua waktu. Tekan lama sebuah perjalanan untuk menghapusnya.

### Perjalanan di ponsel

Di RYDNEX LINK, ketuk **Perjalanan di RYDNEX ›** di bawah Perjalanan. Anda melihat total minggu ini, bulan ini, dan sepanjang waktu, lalu perjalanan terbaru. Ketuk sebuah perjalanan untuk mengunduhnya lewat Bluetooth, lalu lihat rutenya di peta, enam angka (jarak, waktu bergerak, kecepatan rata-rata dan tertinggi, tanjakan, kemiringan maks) dan grafik kecepatan atau ketinggian. **Simpan GPX** menulisnya ke Downloads/RYDNEX dan **Bagikan** mengirimnya ke aplikasi apa pun. Perjalanan yang sudah diunduh bertanda **Di HP** dan bisa dibuka tanpa koneksi.

Perjalanan yang direkam sebelum 2.7 hanya menyimpan rute kasar, dan ditandai begitu. Perjalanan baru menyimpan jalur lengkap.

### Cari motor

Saat kontak dimatikan, RYDNEX mengirim lokasi parkir ke ponsel. RYDNEX LINK menampilkannya di kartu **Motor** dengan **Jalan ke motor**, yang membuka petunjuk jalan kaki di aplikasi peta. Ketuk **Catatan** untuk menambah catatan dan foto (misalnya lantai atau pilar); keduanya tetap di ponsel dan dihapus saat Anda parkir lagi. Kalau GPS hilang sebelum motor berhenti, kartu memberi tahu bahwa pin hanya menunjukkan tempat sinyal terakhir, kemungkinan di dalam gedung. Matikan lewat **Ingat tempat parkir saya** di Fitur.

### Trip planner

Rencanakan perjalanan dengan beberapa stop, simpan, lalu mulai kapan saja. Buka menu → **Trip planner** (atau geser ke tab **Trips** di floating left panel **`Saved | Trips`** di atas peta penuh). Kamu juga bisa menekan **`+ Plan`** di preview tempat mana pun di peta untuk langsung merencanakan rute ke titik tersebut.

- **Trip baru:** tekan **+ New trip**, pilih tujuan, lalu tambah stop lewat pencarian, ketuk peta, atau dari tempat tersimpan. Geser **≡** untuk mengubah urutan stop. Tekan **Save trip**.
- **Jalankan trip:** ketuk tombol merah di sebuah trip. Ketuk trip-nya untuk melihat rutenya dulu, lalu **Ride**.
- **Ubah atau hapus:** ketuk sebuah trip, lalu tombol pensil atau tempat sampah.

### Maintenance & fuel log

Buka **Menu → Maintenance** untuk memantau perawatan motor:
- **Ganti oli:** catat penggantian oli dengan pengingat berbasis jarak atau hari; indikator check-engine tampil di status bar saat servis jatuh tempo.
- **Konsumsi BBM:** tekan **Log Refuel** untuk mencatat pengisian BBM dan memantau konsumsi dalam `km/L` atau `L/100 km`.
- **Catatan servis:** simpan catatan servis, penggantian part, dan perbaikan di daftar riwayat.

### Import file GPX

RYDNEX bisa membuka rute dan track GPX dari aplikasi seperti Kurviger, Calimoto, dan Google My Maps, sampai 5 MB.

1. Salin file `.gpx` ke HP head unit, misalnya ke **Downloads**.
2. Di **Trip planner**, tekan **Import GPX** lalu pilih filenya.
3. Cek tripnya: nama, panjang, stop, dan garis di peta. Tekan ikon pensil untuk mengganti nama.
4. Tekan **Save trip**, atau **Ride now** untuk langsung berangkat.

Perlu diketahui:
- Track tanpa stop diberi **titik via** senyap kira-kira tiap 15 km, supaya rute mengikuti jalan di track. Titik via tampil sebagai titik biru kecil di peta dan tidak pernah diumumkan.
- Kalau trip dimulai jauh dari posisimu, **Join route** membawamu ke titik terdekat di trip, bukan ke titik awalnya.
- Hanya rute atau track pertama di file yang dipakai.

### Jenis stop

Setiap stop menampilkan kegunaannya: **Fuel** (bensin), **Food** (makan), **Coffee** (kopi), **Stay** (menginap), **Sight** (wisata), **Parking**, **Repair** (bengkel), atau **Toilet**. RYDNEX menentukan jenisnya sendiri:
- dari file GPX, kalau aplikasi perencananya menandai stop itu (misalnya "Gas Station" atau "Scenic Area");
- kalau tidak, dari peta: stop di atau dekat SPBU jadi Fuel, restoran jadi Food, dan seterusnya;
- stop yang dipilih dari pencarian mengikuti jenis tempat yang dipilih.

Ikon jenis tampil di daftar stop dan daftar trip, dan sebagai pin stop di peta. Stop tanpa jenis tetap bernomor. Saat navigasi, kartu belokan menampilkan stop berikutnya, misalnya **Next stop: SPBU Setiabudi · 2.1 km**.

### Kirim trip dari HP

Di RYDNEX LINK, tekan **Send GPX to RYDNEX**, pilih filenya, cek pratinjau peta, lalu tekan **Send to …** dengan nama motormu. Kalau ada beberapa head unit, pilih dulu motor tujuannya. Kalau motor mati, trip menunggu dan terkirim saat RYDNEX terhubung.

Di head unit, trip disimpan sebagai trip baru dengan tanda **New**, dan banner menawarkan **Open** sekarang atau **Later**.

## 11. Settings

Buka dari menu aplikasi → **Settings**.

<img src="screenshots/settings.jpg" width="600" alt="Settings"/>

Halaman-halamannya ada di kiri:
- **Setup:** langkah yang masih dibutuhkan, dan fitur opsional yang bisa dinyalakan atau dimatikan.
- **Phone link:** HP yang sedang dipakai dengan **Find phone**, **Rename**, dan **Forget**, semua HP yang pernah di-pairing, dan **+ Pair a phone**. Lihat bagian 7.
- **Voice:** suara panduan (download, pakai, **Test**, kecepatan, dan nama jalan) serta voice input: tombol perintah suara, model Whisper, dan tombol intercom.
- **Ride:** kini khusus fitur berbasis root — otomatis ikut kunci kontak (**Follow the ignition**) dan **Hide system pop-ups** — serta otomatis disembunyikan pada build non-root, karena **Trips** dan **Maintenance** sudah berada langsung di Bento **Menu**. **Hide system pop-ups** menyembunyikan pop-up notifikasi Android di atas peta; RYDNEX tetap menampilkannya lewat banner sendiri. Suara dan panel notifikasi tidak berubah.
- **Display:** **Theme**: **Auto** mengikuti sensor cahaya; bisa juga dipaksa **Light** atau **Dark**. **Falling petals** menambahkan kelopak bunga di atas splash milikmu. **Splash**: ketuk gambar Light atau Dark untuk memilih foto sendiri, misalnya foto motormu; **Preview** untuk mencoba dan **Use default** untuk kembali ke bawaan.
- **Maps:** peta dunia (selalu dibutuhkan) dan Indonesia per pulau. Tekan **Download** di sebelah pulau, tombol update merah kalau ada update, atau ikon tempat sampah untuk menghapus. Ketuk pulau untuk memilih bagian tertentu saja. **Light map** mematikan gedung 3D, dan **Auto update** meng-update peta lewat Wi-Fi saat tidak riding.
- **Storage:** ringkasan penggunaan ruang tersegmentasi untuk **Maps**, **Voices**, **Trips & logs**, **Temp cache**, dan **Backup**, dengan tombol **Clear cache**, **Clear log**, dan **Clear backup**.
- **About:** versi app, **Check again** untuk cek update, dan status perangkat: baterai, suhu, memori, dan penyimpanan. Kotaknya berubah kuning kalau panas atau hampir habis.

**Peringatan panas** muncul saat baterai HP head unit mencapai 43 °C atau CPU 80 °C. Tutup dengan ✕; peringatan juga hilang sendiri setelah HP dingin. Kalau sering muncul, beri peneduh atau istirahatkan HP sebentar.

## 12. Otomatis ikut kunci kontak (root)

Kalau HP head unit sudah di-root dengan Magisk, RYDNEX bisa mengikuti kunci kontak, dengan daya USB dari motor sebagai penandanya:
- **Kontak ON (charger tersambung):** layar menyala, lokasi aktif, dan mode pesawat mati.
- **Kontak OFF (charger dicabut):** layar langsung mati. Setelah 15 detik, lokasi dimatikan dan mode pesawat dinyalakan supaya hemat baterai. Bluetooth dimatikan 10 menit kemudian, jadi HP atau intercom yang tersambung masih tetap terhubung sebentar.
- **Tidak ada perangkat Bluetooth:** saat kontak ON, Bluetooth dimatikan kalau 10 menit tidak ada HP atau intercom yang tersambung. Bluetooth menyala lagi di kontak ON berikutnya.
- **Parkir lama (opsional):** nyalakan **Power off when parked** supaya HP mati setelah waktu di **Off after** (12 sampai 96 jam, default 48). Default-nya mati, karena kebanyakan HP tidak menyala sendiri saat listrik kembali.

Untuk memakainya, nyalakan **Settings → Ride → Follow the ignition** dan beri izin superuser untuk RYDNEX di Magisk. Supaya toast "granted superuser" dari Magisk tidak muncul terus, buka Magisk → Superuser → RYDNEX dan matikan notifikasinya.

## 13. Update

Buka **Settings → About → Check again**. RYDNEX akan mengunduh rilis terbaru dari GitHub, mengeceknya, lalu memasangnya:
- Dengan root, update terpasang tanpa konfirmasi dan RYDNEX restart sendiri.
- Tanpa root, Android akan minta konfirmasi.

Saat tersambung Wi-Fi, RYDNEX juga mengecek setiap beberapa jam dan menampilkan banner kalau ada versi baru. Peta, suara, tempat tersimpan, dan foto splash tetap aman.

RYDNEX gratis. Download hanya dari [Releases](https://github.com/edgarjuvianno/moto-nav/releases) di repo ini. Kalau kamu membayar untuk app ini, berarti kamu tertipu.

## 14. Mengatasi masalah

| Masalah | Coba ini |
| --- | --- |
| Tidak ada suara panduan arah | Download suara di **Settings → Voice** lalu tekan **Use**. Cek volume media dan pastikan intercom tersambung. |
| Muncul "Download a voice input model in Settings" | Download Whisper Base English di **Settings → Voice**. |
| Perintah suara salah dengar | Bicara dalam bahasa Inggris dengan kalimat pendek, setelah layar mendengarkan muncul. Pakai tempat tersimpan untuk nama lokal. |
| GPS terus "searching" | Pastikan lokasi aktif dan HP bisa "melihat" langit. Fix pertama setelah lama mati bisa butuh satu menit. |
| Notifications bertuliskan "Pair your phone in Settings → Phone link", atau kartu cuaca tidak muncul | Cek **Settings → Setup → Phone link**, lalu ikuti [bagian 7](#7-menghubungkan-hp-utama-rydnex-link). Di HP utama, buka RYDNEX LINK dan selesaikan daftar Setup-nya. |
| Panel musik kosong | Di **Settings → Setup**, nyalakan **Music controls** lalu izinkan RYDNEX. |
| Tombol menu aplikasi tidak bisa ditekan | Terkunci saat riding. Berhenti dulu. |
| Ignition automation tidak ada di Settings | HP belum root, atau Magisk menolak RYDNEX. |
| Cek update bilang "No published release found" | Belum ada rilis di GitHub saat ini. Coba lagi nanti. |

Menemukan bug atau punya ide? [Buka issue](https://github.com/edgarjuvianno/moto-nav/issues).
