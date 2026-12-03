# Sneaky

Browser Android eksperimental berorientasi privasi. Fitur awalnya adalah **Session Shield**: untuk halaman yang dimuat ketika Shield aktif, WebView menyuntikkan keadaan fullscreen dan visibility yang stabil sehingga situs tidak diberi sinyal bahwa pengguna berpindah aplikasi. Saat situs meminta fullscreen, browser mempertahankan immersive mode ketika kembali ke aplikasi.

Tombol **Jaga sesi** menjalankan foreground service yang terlihat melalui notifikasi dan meminta pengecualian optimasi baterai. Saat berpindah aplikasi, activity dengan sengaja tidak memanggil `WebView.onPause()` atau `pauseTimers()`, sehingga halaman dan riwayat navigasi yang sama dipertahankan selama proses WebView masih hidup. State navigasi juga disimpan untuk pemulihan activity.

Shield menstabilkan `visibilityState`, `hidden`, `hasFocus`, event focus/blur/page lifecycle, fullscreen API, dan metrik viewport yang umum dipakai untuk menyimpulkan adanya overlay atau perpindahan aplikasi. Ini hanya berlaku pada JavaScript halaman yang dimuat setelah Shield aktif.

## Batasan privasi yang jujur

Ini bukan anonimitas mutlak dan bukan jaminan halaman *tidak pernah* dimuat ulang. Situs masih dapat mengenali login, IP, karakteristik jaringan/perangkat, koneksi terputus, atau jeda timer. Android juga dapat menghentikan proses atau renderer ketika kehabisan memori, dibatasi vendor perangkat, atau pengguna menghentikannya. Mode ini juga dapat membuat situs yang bergantung pada event lifecycle berperilaku berbeda. Shield dipasang di document-start pada WebView modern; pada WebView lama ada fallback saat halaman mulai dimuat, sehingga perlindungannya lebih lemah.

Tidak ada izin overlay (`SYSTEM_ALERT_WINDOW`): aplikasi tidak menggambar di atas aplikasi lain dan tidak mencoba meniru UI sistem.

## Build

Buka folder ini dengan Android Studio dan jalankan konfigurasi `app`. Diperlukan Android SDK API 35 dan JDK 17+.
