# Taut Hadis — Perpustakaan Al-Quran, Al-Hadis & TautHadisAi versi Kotlin

**Mencari Sinar Nur Ilahi · Agama Dirujuk Kitab**

Aplikasi web progresif (PWA) & luar talian (**Offline-First**) yang menghimpunkan **110+ kitab muktabar merentas 10 modul** bersama pembantu pintar **TautHadisAi** (berkuasa DeepSeek API, pangkalan data JSON IndexedDB luar talian, serta carian rentas seluruh modul).

---

## Ciri-Ciri Utama

### 1. Modul Utama: TautHadisAi (4 Mod Terkini)
- **Laju** *(lalai)*: Menghantar soalan terus ke model **`deepseek-chat`** melalui pelayan `/api/chat` untuk jawapan pantas secara *real-time streaming* (SSE).
- **Kami Jawab**: Merujuk pangkalan data **JSON IndexedDB** tempatan terlebih dahulu sebelum diproses oleh **`deepseek-chat`** supaya jawapan lebih mendalam, tersusun, serta diringkaskan/dipetik dengan tepat jika poin panjang.
- **Cari Semua** *(menggantikan mod Turath Jawab yang telah dimansuhkan)*: Apabila dipilih, ia keluar daripada modul TautHadisAi dan membuka terus modul **Carian Hadis** merentas keseluruhan kitab dan rujukan.
- **Offline**: Merujuk **JSON IndexedDB** tempatan secara automatik apabila berada di luar talian atau jika pengesahan API DeepSeek gagal. Jawapan memaparkan penanda luar talian serta nota panduan berwarna maroon tebal (`[Mod Luar Talian — Simpanan Tempatan (IndexedDB)]` dan `"Jawapan adalah secara luar talian dan ralat menjawab. Gunakan butang Cari Semua jika perlu"`), dijana menggunakan 14 komponen enjin luar talian:
  - *DATA INGESTION & STRUCTURING ENGINE*, *Proactive*, *Typo Tolerance*, *Daily Chat*, *Empathy*, *Deep Reasoning*, *Vector Search Query Formulator*, *Contextual Follow-Up Expander*, *Multilingual Synonym Generator*, *Query Intent & Entity Extractor*, *Source Synthesizer*, *Pre-Retrieval Validation*, *Retrieval-Augmented Generation + Fine-Tuning*, dan *Sequential Fallback*.

### 2. Interaksi Perbualan & Sejarah Sesi (`session_id`)
- **Tindakan pada Perbualan (Menu Utama)**:
  - **Salin (Copy)** di bawah sebelah kiri setiap soalan dan jawapan, memaparkan ikon ✅ selama **2 saat** selepas berjaya disalin.
  - **Sunting (Edit)** di sebelah kanan butang salin pada bahagian **soalan pengguna** untuk mengubah suai dan menghantar semula soalan.
  - **Kongsi (Share)** di sebelah kanan butang salin pada bahagian **jawapan** untuk berkongsi ke **WhatsApp**, **X.com**, dan **Threads** *(perkongsian ke Facebook telah dimansuhkan)*.
- **Pengurusan Sesi**:
  - Setiap klik butang **Soalan Baru** menjana `session_id` baharu (UUID) dengan simpanan memori pada pelayan dan `localStorage` (simpanan automatik 30 hari).
  - Menyokong pemilihan berbilang kotak tanda (*checkbox*) dengan butang **Padam**, menu tiga titik menegak (**Tukar Nama**), **Kunci API DeepSeek**, serta **Kitar Semula** (simpanan 90 hari dengan pilihan **Pulihkan**; fungsi leret padam serta butang padam kekal/kosongkan semua telah dimansuhkan).

### 3. Tetapan — Urus Pangkalan Data & Statistik Langsung
- Tab pangkalan data pada modul **Tetapan** dinamakan **Urus Pangkalan Data** (merangkumi **110 kitab muktabar** merentas **10 modul**: Kitab Hadis 19, Al-Quran 1, Perawi/Rijal 9, Tafsir Al-Quran 5, Asbab Al-Nuzul 7, Tauhid 14, Mazhab Fiqah 34, Darjat Hadis 9, Sirah Nabawiyyah 7, dan Hadis Da'if & Maudu' 5).
- **Statistik Langsung (*Live*)** pada sepanduk atas semua modul (kecuali Menu Utama): memaparkan jumlah keseluruhan **Kitab Muktabar** merentas semua modul secara langsung (bukan 18 kitab statik), jumlah **Hadis Bersanad** (`174,924+` mengikut manifest dan tambahan pengguna), serta jumlah **Rijal Al-Hadith** (`11,040+`).
- **Keterbacaan Dipertingkat**: Teks kandungan kecil di semua modul (kecuali Menu Utama) dibesarkan **+2px**, manakala tajuk/subtajuk berkaitan dilaraskan **+1px** secara pintar bagi mengekalkan hierarki visual.
- Semakan automatik ketika aplikasi dibuka: jika **Fail Di-Cache Luar Talian** kurang daripada **60 kitab**, dialog wajib **Data Kitab Offline** dipaparkan (butang **Teruskan**) bagi memuat turun data kitab ke IndexedDB untuk akses luar talian penuh.

### 4. Sokongan PWA Lengkap & Pelancaran Luar Talian (Offline APK / WebApp)
Konfigurasi `public/manifest.json` dan `public/sw.js` menyokong sepenuhnya:
- **Pelancaran Luar Talian Sepenuhnya (`Offline Launch`)**: App shell (`/` dan `index.html`), aset tema, Service Worker (`sw.js`), dan storan JSON IndexedDB membolehkan PWA / WebApp APK dibuka serta berfungsi tanpa sambungan internet.
- **`screenshots`**, **`icons`** (`192x192`, `512x512`, `maskable`), dan **`apple-touch-icon.png`**.
- **`display_override`** termasuk mod **`tabbed`** (`tab_strip`), `window-controls-overlay`, dan `standalone`.
- **`scope_extensions`** (`https://app.turath.io`, `https://files.turath.io`).
- **`related_applications`**, **`iarc_rating_id`**, **`edge_side_panel`**, dan **`launch_handler`** (`focus-existing`).
- **`file_handlers`** (`.json`, `.jsonl`, `.txt`), **`protocol_handlers`** (`web+tauthadis://`, `web+hadis://`), **`share_target`**, dan **`note_taking`**.
- **`widgets`** (Kad Adaptif *Hadis & Rujukan Harian Taut Hadis*).
- **Background Sync API** (`sync`), **Periodic Background Sync** (`periodicsync`), dan **Web Push Notifications API** (`push` & `notificationclick`).

---

## Pemasangan & Konfigurasi Pelayan

### Pemasangan Pakej
```bash
npm install
```

### Pembolehubah Persekitaran (`.env`)
Rujuk `.env.example` — simpan semua kunci rahsia di bahagian pelayan sahaja:
```env
DEEPSEEK_API_KEY=your_deepseek_api_key_here
PORT=3000
```

### Jalankan Aplikasi
```bash
# Mod pembangunan (Express + Vite + API TautHadisAi pada port 3000)
npm run dev

# Bina untuk produksi & jalankan pelayan (Cloud Run / Node.js)
npm run build
npm start
```
