# SOUNDIFF — Smart Auto-EQ (Android)

Ứng dụng Android tối ưu âm thanh cá nhân hóa cho tai nghe phổ thông/giá rẻ dựa trên dữ liệu chuẩn từ [AutoEq](https://autoeq.app/), hỗ trợ đo gu nghe cá nhân, chế độ ngữ cảnh, trợ lý AI chỉnh EQ và đồng bộ cấu hình qua Firebase Cloud Firestore.

> **Đồ án môn:** Phát triển Ứng dụng cho các Thiết bị Di động (**INT1449**) — Học viện Công nghệ Bưu chính Viễn thông (PTIT).

---

## Tính năng chính

1. **Kho 6.033 mẫu tai nghe AutoEq & Chế độ Ngữ cảnh (Tab 1):**
   - Tìm kiếm, lọc theo loại (`In-ear`, `TWS`, `Chụp tai`), sắp xếp A–Z / Z–A trên nền đọc JSON bất đồng bộ từ `assets/autoeq_headphones.json`, lưu tai nghe mặc định & ảnh tùy chỉnh trên máy.
   - Chuyển nhanh 4 chế độ Profile nghe 1 chạm: *Tùy chỉnh (nạp thẳng đường cong AutoEq của tai nghe lên thanh trượt Tab 2), Ban đêm, Ngoài phố, FPS* (tính theo graph gốc từng tai nghe).
2. **Bộ xử lý EQ, Nhạc mẫu & Trợ lý AI (Tab 2):**
   - Trình phát nhạc mẫu nội bộ (`res/raw/`) + chọn file MP3/FLAC từ điện thoại, kèm cột sóng nhạc `Visualizer` và cảnh báo khi đang phát bằng loa ngoài.
   - 2 chế độ hiển thị đồng bộ: **Cơ bản (3 cần Bass – Mid – Treble)** và **Nâng cao (5 dải tần + BassBoost + Virtualizer)** + nút **Auto Negative EQ (0 dB)** chuẩn hóa chống clipping.
   - Lõi `DynamicsProcessing` (API 28+) có **Auto Makeup Gain** (`setInputGainAllChannelsTo`) bù headroom để bật/tắt EQ giữ âm lượng cân bằng kèm **Limiter (`-0.1 dB`, `ratio 10:1`)** chống vỡ tiếng.
   - Nút so sánh tức thì **Gốc (Original) ↔ Nâng cấp (Enhanced)**.
   - **Trắc nghiệm Đo gu A/B 10 bước phổ rộng (`-12..+12 dB`):** chạy trên `SoundTestAudioPlayer` độc lập (tự bypass Session 0 tránh chồng EQ kép) rồi ghi đè sạch kết quả vào Tab 2.
   - **AI & Preset:** Danh sách dọc Preset có sẵn kiểu Wavelet kết hợp **Tag tình trạng phần cứng** (*Nguyên bản Zin / Mất lưới lọc / Eartips Foam*), phân tích yêu cầu tiếng Việt/EN qua **Gemini API (`gemini-4-hydrogen`, fallback `gemini-3.5-flash-lite` + Offline)** với bảng so sánh Trước → Sau đồng nhất mốc nền.
   - **Áp dụng ứng dụng ngoài (Hướng 1 — `Session 0`):** Chạy `AudioEngine` với `audioSessionId = 0` trong `EqForegroundService` để tinh chỉnh nhạc từ Spotify/YouTube.
3. **Kho Preset Cá nhân & Đồng bộ Cloud (Tab 3):**
   - Mở app dùng ngay không cần đăng nhập (dùng ngầm Firebase Anonymous Auth `ownerUid` để bảo vệ quyền xóa).
   - Lưu/sửa/xóa preset cá nhân trên máy (`SharedPreferences`).
   - Đồng bộ real-time đa thiết bị qua **Mã đồng bộ (`Sync Code`)** và chia sẻ nhanh cho bạn bè qua **Mã 6 ký tự (`Share Code`)**.

---

## Công nghệ sử dụng

- **Ngôn ngữ & UI:** Kotlin, Android SDK, XML + ViewBinding, Material Components.
- **Xử lý âm thanh:** `MediaPlayer`, `DynamicsProcessing` (API 28+) / `Equalizer` (API 26–27), `BassBoost`, `Virtualizer`, `Visualizer`, `AudioManager`.
- **Cloud & Auth:** Firebase Cloud Firestore, Firebase Anonymous Authentication.
- **AI Advisor:** Gemini API (Structured JSON) + Rule-based Keyword Fallback offline.
- **Dữ liệu tham chiếu:** [jaakkopasanen/AutoEq](https://github.com/jaakkopasanen/AutoEq) (`10-band FixedBandEQ`).

---

## Cấu trúc thư mục hiện tại (`smart-auto-eq`)

```text
smart-auto-eq/
├── README.md
├── CONTRIBUTING.md
├── .gitignore
├── data/
│   └── autoeq_headphones.json              # Dữ liệu chuẩn hơn 6.000 mẫu tai nghe (6.033 mẫu) trích từ AutoEq
├── docs/
│   ├── APP_SPEC_SMART_AUTO_EQ.md           # Đặc tả chi tiết UI/UX & 8 màn hình
│   └── CODE_DIVISION.md                    # Giải thích cây thư mục & phân chia đều 3 thành viên
├── ui-mockup/
│   ├── soundiff-interactive.html           # Mockup tương tác (VI/EN, Light/Dark, Web Audio)
│   └── soundiff-figma-board.html           # Bảng tổng hợp màn hình
└── android/app/src/main/java/com/soundiff/app/
    ├── MainActivity.kt                     # [Minh] Điều hướng BottomNav / ViewPager2 3 Tab
    ├── data/                               # [Chung] Models, HeadphoneRepository & AiPromptContext [Minh], PresetCatalog [Long]
    ├── audio/                              # [Nam] EqStateHolder, AudioEngine, DspSessionEffects, ContextProfileResolver, EqForegroundService
    └── ui/
        ├── device/                         # [Minh] Tab 1: DeviceFragment & HeadphoneAdapter
        ├── eq/                             # [Nam] Tab 2: EqFragment & EqCurveView
        ├── soundtest/                      # [Nam] Đo gu A/B 10 bước: SoundTestActivity, SoundTestAudioPlayer, SoundTestCalculator
        └── presets/                        # [Long & Minh] Tab 3 & AI: PresetsFragment, AiPresetDialog, AiEqAdvisor, GeminiEqClient, GeminiRemoteConfig
```

---

## Hướng dẫn thiết lập & chạy Project (Dành cho thành viên nhóm)

1. **Clone repository:**
   ```bash
   git clone <URL_REPO_CUA_NHOM>
   cd smart-auto-eq
   ```
2. **Cấu hình Firebase (Bắt buộc):**
   - Tạo project trên [Firebase Console](https://console.firebase.google.com/), bật **Cloud Firestore** và **Anonymous Authentication**.
   - Tải file `google-services.json` và đặt vào thư mục `app/google-services.json` *(file này được `.gitignore` loại trừ, không đẩy lên Git công khai)*.
   - Copy `data/autoeq_headphones.json` vào `app/src/main/assets/autoeq_headphones.json`.
3. **Cấu hình API Key cho Trợ lý AI (Lấy động qua Firestore `appConfig/ai` hoặc `local.properties`):**
   - Cách chuẩn để chia sẻ APK: lưu document `appConfig/ai` (`geminiApiKey`, `enabled = true`) trên Cloud Firestore kèm Rule chỉ cho `request.auth != null` đọc.
   - Hoặc để chạy cục bộ nhanh, mở `local.properties` ở thư mục gốc `android/` và thêm:
     ```properties
     GEMINI_API_KEY=your_gemini_api_key_here
     ```
   - Không dán trực tiếp API Key vào file `.kt` hoặc `strings.xml`.
4. **Build & Chạy trên điện thoại Android thật:**
   - Bật **USB Debugging** trên điện thoại, cắm cáp USB truyền dữ liệu và nhấn **Run (`Shift + F10`)** trong Android Studio.
   - Đeo tai nghe (khuyến nghị tắt *Dolby Atmos* / *Mi Sound Enhancer* của máy để cảm nhận chính xác hiệu ứng Auto-EQ).

---

## Tài liệu tham khảo & Thành viên thực hiện

- **Tài liệu nhóm:**
  - [Đặc tả ứng dụng (APP_SPEC_SMART_AUTO_EQ.md)](docs/APP_SPEC_SMART_AUTO_EQ.md)
  - [Phân chia công việc code (CODE_DIVISION.md)](docs/CODE_DIVISION.md)
  - [Quy trình làm việc nhóm (CONTRIBUTING.md)](CONTRIBUTING.md)
- **Thành viên Nhóm (3 người):**
  - **Minh (TV1)** — Khung App, Tab 1 (`ui/device/`, `HeadphoneRepository`), Ngữ cảnh & UI `AI & Preset` (`AiPromptContext`, nâng cấp `AiPresetDialog`) & Báo cáo/Slide
  - **Nam (TV2)** — Lõi Audio (`audio/` Session 0), Tab 2 (`ui/eq/`) & Đo gu A/B (`ui/soundtest/`)
  - **Long (TV3)** — Tab 3 Cloud (`ui/presets/`) & Lõi `AI & Preset` (`PresetCatalog`, `AiEqAdvisor`, `GeminiEqClient`)
