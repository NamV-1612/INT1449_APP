# SOUNDIFF — Smart Auto-EQ (Android)

Ứng dụng Android tối ưu âm thanh cá nhân hóa cho tai nghe phổ thông/giá rẻ dựa trên dữ liệu chuẩn từ [AutoEq](https://autoeq.app/), hỗ trợ đo gu nghe cá nhân, chế độ ngữ cảnh, trợ lý AI chỉnh EQ và đồng bộ cấu hình qua Firebase Cloud Firestore.

> **Đồ án môn:** Phát triển Ứng dụng cho các Thiết bị Di động (**INT1449**) — Học viện Công nghệ Bưu chính Viễn thông (PTIT).

---

## Tính năng chính

1. **Kho 6.033 mẫu tai nghe AutoEq & Chế độ Ngữ cảnh (Tab 1):**
   - Tìm kiếm, lọc theo loại (`In-ear`, `TWS`, `Chụp tai`), sắp xếp A–Z / Z–A trên nền đọc JSON bất đồng bộ từ `assets/autoeq_headphones.json`, lưu tai nghe mặc định, ảnh studio PNG tách nền Light/Dark kèm hiệu ứng `HeroRevealImageView` và ngăn kéo kéo thả 1:1 (`FinderDragContainers`).
   - Chuyển nhanh 4 chế độ Profile nghe 1 chạm: *Tùy chỉnh (nạp thẳng đường cong AutoEq của tai nghe lên thanh trượt Tab 2), Ban đêm, Ngoài phố, FPS* (tính theo graph gốc từng tai nghe).
2. **Bộ xử lý EQ, Nhạc mẫu, Notification 4 môi trường & Trợ lý AI (Tab 2):**
   - Trình phát nhạc mẫu nội bộ WAV (`res/raw/`) + chọn file nhạc MP3/M4A/FLAC/WAV từ máy giải mã PCM thuần qua **`LocalPcmPlayer`** (`MediaExtractor` + `MediaCodec` + `AudioTrack` tránh Audio Offload max volume), kèm cột sóng nhạc `Visualizer` và cảnh báo loa ngoài.
   - 2 chế độ hiển thị đồng bộ: **Cơ bản (3 cần cân chiều cao)** và **Nâng cao (5 thanh fader dọc `VerticalFaderSeekBar` + BassBoost + Virtualizer)** + lớp blur khóa thông số khi đang ở Profile tự động.
   - Lõi `DynamicsProcessing` (API 28+) có **`computeInputGainDb`** (`-4.0 dB` Ban đêm, `0.0 dB` trung tính cho `Tùy chỉnh / Ngoài phố / FPS`) kèm **Limiter (`-0.5 dB`, `ratio 4:1`)** giữ nguyên dải động EQ và phím âm lượng chuẩn `STREAM_MUSIC`.
   - **Global Mini-Player Pill** dùng chung cả 3 tab + **`PlayerDrawerBottomSheet`** (`Wave Cap 34dp`) chọn nhạc mẫu / file nhạc máy.
   - **Thanh thông báo chỉnh nhanh 4 môi trường (`EqForegroundService`):** Luôn giữ sống khi EQ bật (tránh xung đột với `MediaPlayer`), bắt `Session 0`, `AudioPlaybackCallback`, `OPEN_AUDIO_EFFECT_CONTROL_SESSION`, và đặt 4 nút `Tùy chỉnh / Ban đêm / Ngoài phố / FPS` ngay trên thanh thông báo.
   - **Trắc nghiệm Đo gu A/B 10 bước phổ rộng (`-12..+12 dB`):** chạy trên `SoundTestAudioPlayer` độc lập (tự bypass Session 0 tránh chồng EQ kép) rồi ghi đè sạch kết quả vào Tab 2.
   - **AI & Preset:** Dải Preset có sẵn kiểu Wavelet cuộn ngang, 4 chip gợi ý theo ngữ cảnh VI/EN (`AiPromptContext`), gọi **Gemini API (`gemini-helium`, fallback `gemini-4-helium` / `flash-lite` + Offline)** trả về JSON có cấu trúc kèm bảng so sánh 5 dải ngang khớp 100% dấu `+/-` với lời giải thích.
3. **Kho Preset Cá nhân & Đồng bộ Cloud (Tab 3):**
   - Mở app dùng ngay không cần đăng nhập (dùng ngầm Firebase Anonymous Auth `ownerUid` để bảo vệ quyền xóa).
   - Tự động sinh **1 mã đồng bộ duy nhất chuẩn `SND-XXXXXXXX`** tất định theo `ANDROID_ID` của máy ngay khi khởi động và âm thầm kết nối Cloud khi có mạng; nếu người dùng xóa sạch dữ liệu máy, vẫn giữ nguyên mã `SND-XXXXXXXX` theo máy và đọc lại preset cũ (read-only) hoặc đổi sang mã tùy chỉnh mới.
   - Lưu/sửa/xóa preset cá nhân trên máy (`SharedPreferences`), đồng bộ real-time đa thiết bị và chia sẻ nhanh cho bạn bè qua **Mã 6 ký tự (`Share Code`)**.

---

## Công nghệ sử dụng

- **Ngôn ngữ & UI:** Kotlin, Android SDK, XML + ViewBinding, Material Components.
- **Xử lý âm thanh:** `MediaPlayer`, `LocalPcmPlayer` (`MediaExtractor` + `MediaCodec` + `AudioTrack`), `DynamicsProcessing` (API 28+) / `Equalizer` (API 26–27), `BassBoost`, `Virtualizer`, `Visualizer`, `AudioManager` (`AudioPlaybackCallback`).
- **Cloud & Auth:** Firebase Cloud Firestore, Firebase Anonymous Authentication.
- **AI Advisor:** Gemini API (Structured JSON) + Rule-based Keyword Fallback offline.
- **Dữ liệu tham chiếu:** [jaakkopasanen/AutoEq](https://github.com/jaakkopasanen/AutoEq) (`10-band FixedBandEQ`).

---

## Cấu trúc thư mục hiện tại (`smart-auto-eq`)

```text
smart-auto-eq/
├── README.md
├── CONTRIBUTING.md
├── firebase.json
├── firestore.rules
├── .gitignore
├── data/
│   └── autoeq_headphones.json              # Dữ liệu chuẩn 6.033 mẫu tai nghe trích từ AutoEq
├── docs/
│   ├── README.md                           # Mục lục điều hướng toàn bộ tài liệu & báo cáo
│   ├── APP_SPEC_SMART_AUTO_EQ.md           # Đặc tả chi tiết UI/UX & 8 màn hình
│   ├── CODE_DIVISION.md                    # Giải thích cây thư mục & phân chia đều 3 thành viên
│   ├── UI_DESIGN_SPEC.md                   # Đặc tả chuẩn hóa Soft Stone Studio & trạng thái đồng bộ code
│   ├── DEMO_VS_ANDROID_AUDIT.md            # Rà soát đối chiếu demo HTML vs code Android
│   ├── TONG_HOP_BAO_CAO_SOUNDIFF.md        # Tổng hợp khung 8 mục báo cáo đồ án & ôn bảo vệ
│   ├── KICH_BAN_CODE_THEO_LUOT.md          # Kịch bản phát triển code theo từng lượt commit
│   ├── GHI_CHU_KIEN_THUC_UI_MINH.md        # Sổ tay kiến thức & bảo vệ của Minh (TV1)
│   ├── GHI_CHU_KIEN_THUC_AUDIO_NAM.md      # Sổ tay kiến thức & bảo vệ của Nam (TV2)
│   ├── GHI_CHU_KIEN_THUC_CLOUD_AI_LONG.md  # Sổ tay kiến thức & bảo vệ của Long (TV3)
│   └── gemini.md                           # Roadmap nâng cấp tương lai (10–31 band, APO, TileService)
├── scripts/
│   ├── sync_autoeq_catalog.py              # Đồng bộ dữ liệu 6.033 mẫu từ AutoEq + 3 profile ngữ cảnh
│   └── fetch_headphone_photos.py           # Công cụ tải/xử lý ảnh tham khảo tai nghe
├── tests/
│   └── firebase/                           # Bộ kiểm thử bảo mật Firestore Rules (Node.js)
├── ui-mockup/
│   ├── assets/                             # Ảnh tham khảo cho HTML mockup
│   ├── soundiff-interactive.html           # Mockup tương tác (VI/EN, Light/Dark, Web Audio)
│   └── soundiff-figma-board.html           # Bảng tổng hợp màn hình
└── android/
    ├── local.properties.example            # Mẫu cấu hình sdk.dir & GEMINI_API_KEY cho thành viên mới
    └── app/src/main/java/com/soundiff/app/
        ├── MainActivity.kt                 # [Minh] ViewPager2, Floating Island Nav (navActivePill), Global Mini-Player & Blur
        ├── data/                           # [Chung] Models, HeadphoneRepository & AiPromptContext [Minh], PresetCatalog [Long]
        ├── audio/                          # [Nam] EqStateHolder, AudioEngine, LocalPcmPlayer, DspSessionEffects, ContextProfileResolver, EqForegroundService
        └── ui/
            ├── common/                     # [Minh] TopoBgView, MiniWaveView, SoundiffViewInflater, SoundiffFonts, StudioToast, WaveBottomSheetHelper, PlayerDrawerBottomSheet
            ├── device/                     # [Minh] Tab 1: DeviceFragment, FinderDragContainers, HeroRevealImageView & HeadphoneAdapter
            ├── eq/                         # [Nam] Tab 2: EqFragment, EqCurveView & VerticalFaderSeekBar
            ├── soundtest/                  # [Nam] Đo gu A/B 10 bước: SoundTestActivity, SoundTestAudioPlayer, SoundTestCalculator
            └── presets/                    # [Long & Minh] Tab 3 & AI: PresetsFragment, CloudPresetRepository, AiPresetDialog, AiEqAdvisor, GeminiEqClient, GeminiRemoteConfig
```

---

## Hướng dẫn thiết lập & chạy Project (Dành cho thành viên nhóm)

1. **Clone repository:**
   ```bash
   git clone https://github.com/NamV-1612/SOUNDIFF-INT1449.git
   cd SOUNDIFF-INT1449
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
  - [Mục lục toàn bộ tài liệu (docs/README.md)](docs/README.md)
  - [Tổng hợp khung báo cáo đồ án (TONG_HOP_BAO_CAO_SOUNDIFF.md)](docs/TONG_HOP_BAO_CAO_SOUNDIFF.md)
  - [Đặc tả giao diện chuẩn hóa (UI_DESIGN_SPEC.md)](docs/UI_DESIGN_SPEC.md)
  - [Đặc tả ứng dụng (APP_SPEC_SMART_AUTO_EQ.md)](docs/APP_SPEC_SMART_AUTO_EQ.md)
  - [Phân chia công việc code (CODE_DIVISION.md)](docs/CODE_DIVISION.md)
  - [Quy trình làm việc nhóm (CONTRIBUTING.md)](CONTRIBUTING.md)
- **Thành viên Nhóm (3 người):**
  - **Minh (TV1)** — Khung App, Tab 1 (`ui/device/`, `HeadphoneRepository`), Ngữ cảnh & UI `AI & Preset` (`AiPromptContext`, nâng cấp `AiPresetDialog`) & Báo cáo/Slide
  - **Nam (TV2)** — Lõi Audio (`audio/` Session 0), Tab 2 (`ui/eq/`) & Đo gu A/B (`ui/soundtest/`)
  - **Long (TV3)** — Tab 3 Cloud (`ui/presets/`) & Lõi `AI & Preset` (`PresetCatalog`, `AiEqAdvisor`, `GeminiEqClient`)
