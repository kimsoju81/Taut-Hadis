# Taut Hadis — Perpustakaan Al-Quran, Al-Hadis & TautHadisAi

**Mencari Sinar Nur Ilahi · Agama Dirujuk Kitab**

Aplikasi web progresif (PWA) & luar talian (**Offline-First**) yang menghimpunkan **109 kitab muktabar merentas 10 modul** bersama pembantu pintar **TautHadisAi** (berkuasa DeepSeek API, carian Turath.io, dan enjin RAG JSON IndexedDB luar talian).

---

## Ciri-Ciri Utama

### 1. Modul Utama: TautHadisAi (5 Mod Pintar)
- **Laju** *(lalai)*: Menghantar soalan terus ke model **`deepseek-chat`** melalui pelayan `/api/chat` untuk jawapan pantas secara *real-time streaming* (SSE).
- **AI Jawab**: Menghantar soalan terus ke model **`deepseek-reasoner` (R1)** untuk penaakulan mendalam dan tersusun mengikut sandaran dalil.
- **Kami Jawab**: Merujuk pangkalan data **JSON IndexedDB** tempatan terlebih dahulu sebelum diproses oleh **`deepseek-reasoner` (R1)** supaya jawapan lebih mendalam, tersusun, serta diringkaskan/dipetik dengan tepat jika poin panjang.
- **Turath Jawab**: Melakukan carian ke **`https://app.turath.io/book/`** (`api.turath.io/search`) dan menghantar teks rujukan terus ke **`deepseek-reasoner` (R1)** untuk jawapan ilmiah bersumberkan kitab Turath.
- **Taut Hadis Offline**: Merujuk **JSON IndexedDB** tempatan secara automatik apabila berada di luar talian atau jika pengesahan API DeepSeek gagal. Jawapan dijana secara ringkas, terus kepada poin jawapan, tersusun, dan menyatakan **Mod Offline** secara jelas menggunakan 14 komponen enjin luar talian:
  - *DATA INGESTION & STRUCTURING ENGINE*, *Proactive*, *Typo Tolerance*, *Daily Chat*, *Empathy*, *Deep Reasoning*, *Vector Search Query Formulator*, *Contextual Follow-Up Expander*, *Multilingual Synonym Generator*, *Query Intent & Entity Extractor*, *Source Synthesizer*, *Pre-Retrieval Validation*, *Retrieval-Augmented Generation + Fine-Tuning*, dan *Sequential Fallback*.

### 2. Sejarah Perbualan & Sesi (`session_id`)
- Setiap klik butang **Soalan Baru** menjana `session_id` baharu (UUID).
- Memori perbualan disimpan mengikut `session_id` pada pelayan dan `localStorage` (simpanan automatik 30 hari).
- Menyokong **Swipe to Delete**, pemilihan berbilang kotak tanda (*checkbox*) dengan butang **Padam** bersebelahan butang `X`, **Ujian Regresi (15)**, dan **Sandaran Data** (eksport JSON).

### 3. Pengurus Pangkalan Data Keseluruhan (109 Kitab · 10 Modul)
- Merangkumi Kitab Hadis (19), Al-Quran (1), Perawi/Rijal (9), Tafsir Al-Quran (5), Asbab Al-Nuzul (7), Tauhid (14), Mazhab Fiqah (33), Darjat Hadis (9), Sirah Nabawiyyah (7), dan Hadis Da'if & Maudu' (5).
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
GEMINI_API_KEY=optional_gemini_api_key
PORT=3000
```

### Jalankan Aplikasi
```bash
# Mod pembangunan (Express + Vite + API TautHadisAi pada port 3000)
npm run dev

# Bina untuk produksi & jalankan pelayan
npm run build
npm start
```
