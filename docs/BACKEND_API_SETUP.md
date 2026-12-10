# AI Video Studio v2.1 — Backend Proxy & API Setup Guide

AI Video Studio v2.1 menggunakan arsitektur **Online-Only** tanpa fallback/simulasi offline dan tanpa menyimpan secret API key pihak ketiga (Runway, Kling, ElevenLabs, Google AI Studio server key) di dalam APK.

## 1. Pembagian Jalur AI

1. **Firebase AI Logic (Client SDK + Firebase App Check)**
   - **AI Director / Storyboard**: `gemini-4-hydrogen` (fallback server transient: `gemini-3.5-flash-lite`)
   - **AI Image Generator**: `gemini-nano-banana-2.1` (mode `STANDARD` / `HIGH`)
   - **AI Voice (Gemini TTS)**: `gemini-3.8-flash-tts` / `gemini-3.8-flash-lite-tts`
2. **Authenticated Backend Proxy (OkHttp + `Authorization: Bearer <Firebase_ID_Token>`)**
   - **AI Video Generator**: `gemini_omni_veo` (Gemini Omni Flash / Veo GA), `runway_gen4_turbo` (Runway Gen-4 Turbo), `kling_v3_video` (Kling v3)
   - **AI Music Generator**: `lyria_35_music` (`lyria-3.5` / `lyria-3-clip-preview`)
   - **AI Sound Effects**: `elevenlabs_sfx_v3` (`eleven_text_to_sound_v3`)
   - **AI Voice (ElevenLabs)**: `elevenlabs_tts_v4` (`eleven_v4` / `eleven_v4_turbo`)

---

## 2. Environment Variables Backend (`.env`)

Simpan semua secret key **hanya di server backend** (Cloud Run, Node.js/Fastify, Python/FastAPI, atau Firebase Functions v2):

```env
PORT=8080
FIREBASE_PROJECT_ID=your-firebase-project-id
GOOGLE_GENAI_API_KEY=your-google-ai-studio-or-vertex-key
RUNWAYML_API_SECRET=your-runway-api-secret
KLING_ACCESS_KEY=your-kling-access-key
KLING_SECRET_KEY=your-kling-secret-key
ELEVENLABS_API_KEY=your-elevenlabs-api-key
MEDIA_PUBLIC_BASE_URL=https://api.yourdomain.com/media
```

---

## 3. Kontrak Endpoint Backend Proxy

Semua endpoint `/v1/*` **wajib** memverifikasi header:
- `Authorization: Bearer <Firebase_ID_Token>` (diverifikasi dengan Firebase Admin SDK `verifyIdToken()`).
- Jika tidak valid/kedaluwarsa -> kembalikan HTTP `401`.
- Jika kuota/rate limit tercapai -> kembalikan HTTP `429`.

### A. Health Check
- `GET /health`
- Response `200 OK`:
```json
{ "status": "ok", "version": "2.1" }
```

### B. Video Generation (Async Job)
- `POST /v1/video/generate`
- Request JSON:
```json
{
  "providerId": "gemini_omni_veo",
  "prompt": "Aerial drone shot over Jakarta skyline at golden hour",
  "aspectRatio": "16:9",
  "durationSeconds": 6,
  "quality": "HIGH",
  "referenceImageBase64": null
}
```
- Response `202 Accepted` (atau `200 OK` jika langsung selesai):
```json
{
  "jobId": "job_vid_98123",
  "status": "QUEUED",
  "progress": 0.05,
  "message": "Video generation queued"
}
```

### C. Polling Job Status & Pembatalan
- `GET /v1/jobs/{jobId}`
- Response `200 OK`:
```json
{
  "jobId": "job_vid_98123",
  "status": "COMPLETED",
  "progress": 1.0,
  "message": "Completed",
  "outputUrl": "https://api.yourdomain.com/media/job_vid_98123.mp4",
  "outputMimeType": "video/mp4",
  "durationMs": 6000
}
```
  - Nilai `status` yang didukung: `QUEUED`, `PROCESSING`, `RUNNING`, `IN_PROGRESS`, `COMPLETED`, `SUCCEEDED`, `DONE`, `FAILED`, `ERROR`, `CANCELLED`, `CANCELED`.
- `POST /v1/jobs/{jobId}/cancel`
- Response `200 OK`:
```json
{ "jobId": "job_vid_98123", "status": "CANCELLED" }
```

### D. Music Generation (Lyria 3.5)
- `POST /v1/music/generate`
- Request JSON:
```json
{
  "providerId": "lyria_35_music",
  "prompt": "Epic Indonesian orchestral soundtrack with gamelan accents",
  "mood": "Epic",
  "durationSeconds": 30
}
```
- Response `200 OK` (atau `202 Accepted` dengan `jobId` untuk polling `/v1/jobs/{jobId}`):
```json
{
  "jobId": "job_mus_441",
  "status": "COMPLETED",
  "outputUrl": "https://api.yourdomain.com/media/job_mus_441.mp3",
  "outputMimeType": "audio/mpeg",
  "durationMs": 30000
}
```

### E. Sound Effects (ElevenLabs SFX v3)
- `POST /v1/sfx/generate`
- Request JSON:
```json
{
  "providerId": "elevenlabs_sfx_v3",
  "prompt": "Cinematic deep bass whoosh transition",
  "durationSeconds": 3.0
}
```
- Response `200 OK` (atau `202 Accepted` dengan `jobId`):
```json
{
  "jobId": "job_sfx_209",
  "status": "COMPLETED",
  "outputUrl": "https://api.yourdomain.com/media/job_sfx_209.mp3",
  "outputMimeType": "audio/mpeg",
  "durationMs": 3000
}
```

### F. Voice TTS (ElevenLabs v4)
- `POST /v1/tts/elevenlabs`
- Request JSON:
```json
{
  "providerId": "elevenlabs_tts_v4",
  "text": "Selamat datang di AI Video Studio versi dua titik satu.",
  "languageCode": "id",
  "voiceGender": "female",
  "speakingRate": 1.0
}
```
- Response `200 OK` (atau `202 Accepted` dengan `jobId`):
```json
{
  "jobId": "job_tts_771",
  "status": "COMPLETED",
  "outputUrl": "https://api.yourdomain.com/media/job_tts_771.mp3",
  "outputMimeType": "audio/mpeg",
  "durationMs": 4200
}
```

---

## 4. Konfigurasi di Aplikasi Android

1. Tempatkan `google-services.json` asli dari Firebase Console ke folder `app/google-services.json`.
2. Aktifkan **Firebase AI Logic** dan **Firebase App Check (Play Integrity)** di Firebase Console.
3. Aktifkan **Firebase Authentication** (minimal Anonymous Sign-In atau Google Sign-In) agar klien Android selalu memiliki ID token valid untuk header `Authorization`.
4. Buka aplikasi -> **Settings** -> isi **Backend Proxy URL** (contoh: `https://api.yourdomain.com`) -> tekan **Simpan URL Proxy** -> tekan **Test Koneksi**.

---

## 5. Integrasi Voicebox (Self-Hosted / LAN / Cloud Server)

Aplikasi kini terhubung ke **Voicebox** (`VoiceboxClient`) untuk voice cloning zero-shot, Voice Design, dan 9 engine TTS (`qwen`, `kokoro`, `chatterbox`, `chatterbox_turbo`, `omnivoice`, `luxtts`, dll.).

1. Jalankan server Voicebox di PC/GPU Server Anda (mis. via aplikasi desktop Voicebox, `docker compose up`, atau `uvicorn backend.main:app --host 0.0.0.0 --port 17493`).
2. Pastikan perangkat Android berada di jaringan yang dapat menjangkau server tersebut (atau gunakan HTTPS reverse proxy).
3. Buka **Voicebox** di layar utama aplikasi (atau **Settings** -> **Voicebox Server URL**), masukkan URL server (contoh: `http://192.168.1.10:17493`), lalu tekan **Simpan URL** dan **Hubungkan & Muat**.
4. Endpoint Voicebox yang digunakan aplikasi:
   - `GET /health`
   - `GET /profiles`, `POST /profiles`, `DELETE /profiles/{profile_id}`
   - `POST /profiles/{profile_id}/samples` (multipart audio + `reference_text`)
   - `POST /generate` & `GET /audio/{generation_id}`
