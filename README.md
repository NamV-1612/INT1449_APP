# SOUNDIFF — Smart Auto-EQ (Android)

Ứng dụng Android tối ưu âm thanh cá nhân hóa cho tai nghe phổ thông/giá rẻ dựa trên dữ liệu chuẩn từ [AutoEq](https://autoeq.app/), hỗ trợ đo gu nghe cá nhân, chế độ ngữ cảnh, trợ lý AI chỉnh EQ và đồng bộ cấu hình qua Firebase Cloud Firestore.

> **Đồ án môn:** Phát triển Ứng dụng cho các Thiết bị Di động (**INT1449**) — Học viện Công nghệ Bưu chính Viễn thông (PTIT).

---

## Tính năng chính

1. **Kho 34 mẫu tai nghe AutoEq & Chế độ Ngữ cảnh (Tab 1):**
   - Tìm kiếm, lọc theo loại (`In-ear`, `TWS`, `Chụp tai`), lưu tai nghe mặc định trên máy.
   - Dự phòng offline hoàn toàn từ `assets/autoeq_headphones.json` khi mất mạng.
   - Chuyển nhanh 4 chế độ Profile nghe 1 chạm: *Tùy chỉnh (lấy từ Tab 2), Ban đêm, Ngoài phố, FPS*.
2. **Bộ xử lý EQ, Nhạc mẫu & Trợ lý AI (Tab 2):**
   - Trình phát nhạc mẫu nội bộ (`res/raw/`) + chọn file MP3/FLAC từ điện thoại, kèm cột sóng nhạc `Visualizer` và cảnh báo khi đang phát bằng loa ngoài.
   - 2 chế độ hiển thị: **Cơ bản (3 cần Bass – Mid – Treble)** và **Nâng cao (5–10 dải tần + BassBoost + Virtualizer)**.
   - Nút so sánh tức thì **Gốc (Original) ↔ Nâng cấp (Enhanced)**.
   - **Trắc nghiệm Đo gu A/B 5 bước** (*Sub-Bass 60Hz -> Vocal 910Hz -> Treble 3.6kHz -> Không gian 14kHz -> V-Shape*, tùy chỉnh nhanh `-1.0 / +1.0 dB`).
   - **AI & Preset:** Danh sách dọc Preset có sẵn kiểu Wavelet kết hợp phân tích yêu cầu tiếng Việt (Gemini API + bộ từ khóa đa chiều offline tự chọn Preset nền phù hợp).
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
│   └── autoeq_headphones.json              # Dữ liệu 34 mẫu tai nghe trích từ AutoEq
├── docs/
│   ├── APP_SPEC_SMART_AUTO_EQ.md           # Đặc tả chi tiết UI/UX & 8 màn hình
│   └── CODE_DIVISION.md                    # Giải thích cây thư mục & phân chia đều 3 thành viên
├── ui-mockup/
│   ├── soundiff-interactive.html           # Mockup tương tác (VI/EN, Light/Dark, Web Audio)
│   └── soundiff-figma-board.html           # Bảng tổng hợp màn hình
└── android/app/src/main/java/com/soundiff/app/
    ├── MainActivity.kt                     # [Minh] Điều hướng BottomNav / ViewPager2 3 Tab
    ├── data/                               # [Chung] Models, HeadphoneRepository & AiPromptContext [Minh], PresetCatalog [Long]
    ├── audio/                              # [Nam] EqStateHolder, AudioEngine (Session 0), EqForegroundService
    └── ui/
        ├── device/                         # [Minh] Tab 1: DeviceFragment
        ├── eq/                             # [Nam] Tab 2: EqFragment & EqCurveView
        ├── soundtest/                      # [Nam] Đo gu A/B 5 bước: SoundTestActivity
        └── presets/                        # [Long & Minh] Tab 3 & AI & Preset: PresetsFragment, AiPresetDialog, AiEqAdvisor, GeminiEqClient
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
3. **Cấu hình API Key cho Trợ lý AI (Tùy chọn nếu bật AI online):**
   - Mở file `local.properties` ở thư mục gốc Android project và thêm:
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
