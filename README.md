# Phi Management — APK Offline (Android)

Aplikasi kasir yang jalan sepenuhnya di HP/tablet: server Flask asli ikut di dalam APK
(Chaquopy), data tersimpan di penyimpanan internal perangkat. Tidak butuh PC atau internet.

## Memindahkan data ke HP / PC lain
Menu **Pengaturan -> Backup Lengkap (ZIP)** membuat satu file berisi semua data
(menu, bahan, resep, foto, transaksi, stok, pengeluaran, jurnal, QRIS). PIN tidak ikut.
Setelah tersimpan di folder Download, tekan **Bagikan** untuk mengirim ke HP lain.
Di perangkat tujuan: **Pengaturan -> Restore dari ZIP** (mengganti seluruh data di perangkat itu).
Export JSON / Excel yang sudah ada tetap berfungsi.

> Data ada di perangkat: kalau aplikasi di-uninstall atau HP hilang, data ikut hilang.
> Lakukan Backup Lengkap secara rutin.

## Membuat APK (GitHub Actions)
1. Upload isi folder ini ke repo (timpa file lama), termasuk `.github`.
2. Tab **Actions** -> **Build APK** -> tunggu hijau (build pertama ±5-10 menit).
3. Unduh artifact **PhiManagement-APK** -> `app-debug.apk`.

## Catatan
- Android 10+ (minSdk 29). APK ±40-60 MB karena membawa Python.
- Menu Tailscale/akses jarak jauh di Pengaturan tidak berlaku di versi ini.
- Cetak struk lewat dialog cetak Android (bisa "Simpan sebagai PDF").
- Tanda tangan debug: untuk dipakai sendiri, bukan Play Store.
