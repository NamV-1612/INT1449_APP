# PHÂN CHIA THƯ MỤC & CÔNG VIỆC CODE (`CODE_DIVISION`) — NHÓM 3 THÀNH VIÊN

> **Đội hình & Phân công Chính thức:**
> - **Minh (TV1):** Khung App (`MainActivity`), Theme Light/Dark, Song ngữ VI/EN, **Tab 1 (`ui/device/` + `HeadphoneRepository`)**, đồng hành phần **Ngữ cảnh & UI Tương tác `AI & Preset` (`AiPromptContext` + nâng cấp `dialog_ai_preset`/`AiPresetDialog`)** và **Báo cáo Word 8 mục + Slide**.
> - **Nam (TV2):** Lõi âm thanh **`audio/` (Hướng 1 `audioSessionId = 0` + `EqForegroundService`)**, **Tab 2 (`ui/eq/`)** và **Đo gu A/B 5 bước (`ui/soundtest/SoundTestActivity`)**.
> - **Long (TV3):** **Tab 3 Kho lưu & Cloud (`ui/presets/`)** và lõi **`AI & Preset` (`PresetCatalog.kt` + `AiEqAdvisor.kt` + `GeminiEqClient.kt`)**.
>
> **Nguyên tắc bắt buộc (INT1449):**
> 1. Cả 3 thành viên **tự viết cả Giao diện (`.xml`) và Logic (`.kt`)** đúng module được phân công, dùng **ViewBinding** để tự sửa được trong **30 giây** khi bảo vệ.
> 2. **Tách lớp độc lập phần âm thanh (`audio/`) theo Hướng 1 (`audioSessionId = 0`):** Các màn hình UI chỉ đọc/ghi qua `EqStateHolder` và gọi `AudioEngine`, không can thiệp chi tiết Session ID bên dưới.

---

## 1. Giải thích Chi tiết Cấu trúc Thư mục Thực tế (`com.soundiff.app`)

```text
smart-auto-eq/
├── data/
│   └── autoeq_headphones.json                # Nguồn chuẩn 34 tai nghe AutoEq gốc
├── docs/
│   ├── APP_SPEC_SMART_AUTO_EQ.md             # Đặc tả UI/UX & 8 trạng thái màn hình
│   └── CODE_DIVISION.md                      # File này — giải thích cây thư mục & chia việc Minh/Nam/Long
├── ui-mockup/
│   ├── soundiff-interactive.html             # Prototype chạy thử (VI/EN, Light/Dark, Web Audio)
│   └── soundiff-figma-board.html             # Bảng thiết kế tổng hợp màn hình
└── android/app/src/main/
    ├── AndroidManifest.xml                   # [Nam] Quyền (RECORD_AUDIO, MODIFY_AUDIO_SETTINGS, INTERNET, FOREGROUND_SERVICE*) + Service Session 0
    ├── assets/
    │   └── autoeq_headphones.json            # [Minh] Bản sao offline đọc trực tiếp khi mất mạng
    ├── res/
    │   ├── raw/                              # [Nam] 3–4 file .mp3 nhạc mẫu (EDM, Vocal, Acoustic)
    │   ├── drawable/                         # [Minh] Gradient Studio, pill/card bo góc + ảnh tai nghe tách nền PNG/JPG
    │   ├── values/ & values-night/           # [Minh] colors.xml, themes.xml (Light Cream & Dark Copper-Bronze)
    │   ├── values/ & values-en/              # [Minh chủ trì, 3 bạn bổ sung] strings.xml song ngữ VI / EN
    │   └── layout/
    │       ├── activity_main.xml             # [Minh] ViewPager2 + BottomNavigation 3 Tab (Đảo đáy)
    │       ├── fragment_device.xml           # [Minh] Tab 1 Hero + công tắc EQ + 4 Profile + Wave Finder Sheet
    │       ├── item_headphone.xml            # [Minh] Item tai nghe trong Drawer tìm kiếm 34 mẫu
    │       ├── fragment_eq.xml               # [Nam] Tab 2 Công tắc EQ + Cơ bản/Nâng cao + Ngăn kéo Trình phát
    │       ├── activity_sound_test.xml       # [Nam] Màn hình Đo gu A/B 5 bước (1/5..5/5, thẻ A/B, -1/+1 dB)
    │       ├── dialog_ai_preset.xml          # [Long dựng Lượt 3.1, Minh nâng cấp UI Lượt 3.2] Popup AI & Preset (ô nhập + chip + danh sách Wavelet + preview Trước->Sau)
    │       ├── fragment_presets.xml          # [Long] Tab 3 Sync Code + Folder Preset + Share Code
    │       ├── item_preset_folder.xml        # [Long] Header Folder tai nghe + card Preset có icon sóng bên trái
    │       └── dialog_save_sync.xml          # [Long] Popup Lưu & Tạo mã chia sẻ 6 ký tự
    └── java/com/soundiff/app/
        ├── MainActivity.kt                   # [Minh] Điều hướng 3 Tab & giữ trạng thái ViewPager2
        ├── data/                             # [Giao ước chung]
        │   ├── Models.kt                     # HeadphoneProfile, ListeningContext (CUSTOM/NIGHT/STREET/FPS), EqPreset
        │   ├── HeadphoneRepository.kt        # [Minh] Đọc/lọc/sắp xếp A–Z 34 tai nghe từ Firestore hoặc assets JSON
        │   ├── AiPromptContext.kt            # [Minh] Đóng gói ngữ cảnh tai nghe + môi trường + 5 dải dB & 4 chip gợi ý VI/EN cho AI & Preset
        │   └── PresetCatalog.kt              # [Long] Bộ 8 Preset có sẵn kiểu Wavelet (Flat, Bass, Vocal, V-Shape, Acoustic...)
        ├── audio/                            # [Nam — Tách riêng hoàn toàn khỏi UI]
        │   ├── EqStateHolder.kt              # [Chung] StateFlow trung tâm giữ trạng thái bật/tắt, Profile, 3/5-band, Preset
        │   ├── AudioEngine.kt                # [Nam] MediaPlayer + DynamicsProcessing (API 28+) / Equalizer (API 26–27) + BassBoost + Virtualizer + Visualizer + attachGlobalSession(enable)
        │   └── EqForegroundService.kt        # [Nam] ForegroundService giữ audioSessionId = 0 chạy bền khi mở Spotify/YouTube
        └── ui/
            ├── device/
            │   └── DeviceFragment.kt         # [Minh] Tab 1: Chọn tai nghe, PNG hero, 4 Profile, Công tắc EQ ↔ ORIGINAL
            ├── eq/
            │   ├── EqFragment.kt             # [Nam] Tab 2: Công tắc EQ, Cơ bản (3 cần căn giữa) / Nâng cao (5 cột), Trình phát + Session 0
            │   └── EqCurveView.kt            # [Nam] Custom View vẽ đường cong EQ mượt real-time
            ├── soundtest/
            │   └── SoundTestActivity.kt      # [Nam] Đo gu A/B 5 bước gắn thẳng AudioEngine -> cộng offset vào EqStateHolder
            └── presets/
                ├── PresetsFragment.kt        # [Long] Tab 3: Folder theo tai nghe, icon sóng trái, SharedPreferences + Firestore Sync
                ├── AiPresetDialog.kt         # [Long dựng Lượt 3.1, Minh nâng cấp UI Lượt 3.2] Dialog AI & Preset gắn AiPromptContext & bảng so sánh dB
                ├── AiEqAdvisor.kt            # [Long] Bộ phân tích từ khóa Offline (3.1) & điều phối Gemini + fallback (3.2)
                └── GeminiEqClient.kt         # [Long, Lượt 3.2] Gọi Gemini REST API (Structured JSON) đọc GEMINI_API_KEY từ local.properties
```

---

## 2. Giao ước Dữ liệu & Kiến trúc Hướng 1 (`audioSessionId = 0`)

1. **`data/Models.kt` & `audio/EqStateHolder.kt`:** Là cầu nối duy nhất giữa 3 thành viên. Mọi thao tác từ Tab 1 (`Minh`), Tab 2 / A-B (`Nam`), hoặc Tab 3 / `AI & Preset` (`Long`) đều cập nhật vào `EqStateHolder` rồi gọi `audioEngine.applyCurrentState()`.
2. **Cách chạy Hướng 1 (`Session 0`) chuẩn trong `audio/` (`Nam` phụ trách):**
   - Trong `attachEffects()`, `AudioEngine` tự chọn bộ xử lý theo phiên bản Android: **Android 9+ (API 28+) dùng `DynamicsProcessing` (5 dải Post-EQ + Limiter chống méo)**, còn **Android 8 (API 26–27) — hoặc máy chặn `DynamicsProcessing` — tự giữ/dự phòng `Equalizer`** cùng `BassBoost` và `Virtualizer`. Các màn hình UI của Minh và Long giữ nguyên 100%.
   - Khi phát nhạc ngay trong app: `AudioEngine` gắn hiệu ứng trên `mediaPlayer.audioSessionId` + `Visualizer` (nếu có quyền `RECORD_AUDIO`) — đảm bảo 100% thiết bị chạy ổn khi demo bảo vệ.
   - Khi người dùng gạt bật **"Áp dụng cho ứng dụng ngoài"**: `EqFragment` tự tạm dừng nhạc mẫu nội bộ và khởi chạy **`EqForegroundService`** -> gọi `audioEngine.attachGlobalSession(true)` để gắn `DynamicsProcessing`/`Equalizer` lên `audioSessionId = 0`, đồng thời lắng nghe `OPEN_AUDIO_EFFECT_CONTROL_SESSION` để bắt trực tiếp `sessionId` riêng của Spotify / SoundCloud / Zing MP3, hiển thị Notification *"SOUNDIFF đang tinh chỉnh âm thanh nền"* để Android không kill.

---

## 3. Phân công Chi tiết theo Thế mạnh từng Thành viên

### Thành viên 1 — **Minh (`TV1`)** | Nhánh `feat/ui-minh`
- **Code phụ trách:**
  - `MainActivity.kt`, `activity_main.xml`, Theme Sáng/Tối (`colors.xml`, `values-night/colors.xml`), Song ngữ VI/EN (`strings.xml`, `values-en/strings.xml`, `AppCompatDelegate`), tài nguyên bo góc & ảnh PNG.
  - `data/HeadphoneRepository.kt`: Nạp 34 mẫu tai nghe từ Firestore `headphones` (fallback `assets/autoeq_headphones.json`), lọc theo phân loại (`Tất cả`, `Nhét tai`, `TWS`, `Chụp tai`) & sắp xếp `A–Z / Z–A`.
  - `data/AiPromptContext.kt` & đồng hành `AI & Preset` (`Lượt 3.1–3.2`): Đóng gói ngữ cảnh tai nghe/môi trường/5-band dB + 4 chip gợi ý thích ứng VI/EN (`tab1_ai_*`); sang Lượt 3.2 nâng cấp giao diện `dialog_ai_preset.xml` & `AiPresetDialog.kt` (trạng thái hỏi Gemini, badge `Gemini AI`/`Offline`, so sánh dB Trước -> Sau).
  - `ui/device/DeviceFragment.kt` + `fragment_device.xml`: Công tắc `AUTO-EQ ↔ ORIGINAL`, khóa xám 4 Profile khi tắt, Wave BottomSheet tìm 34 mẫu, lưu tai nghe vào `SharedPreferences`.
- **Tài liệu & Báo cáo:** Chủ trì **Báo cáo Word 8 mục**, tổng hợp ảnh chụp máy thật từ cả nhóm và **Slide thuyết trình bảo vệ**.
- **Bảo vệ 30s:** `ViewPager2` 3 tab, chuyển ngôn ngữ `VI/EN` runtime, `HeadphoneRepository` lọc/sắp xếp A–Z và lưu `SharedPreferences`.

### Thành viên 2 — **Nam (`TV2`)** | Nhánh `feat/audio-nam`
- **Lõi âm thanh (`audio/`):**
  - `AudioEngine.kt` & `EqForegroundService.kt` + `AndroidManifest.xml`: `MediaPlayer` phát 3–4 bài `res/raw/` + chọn MP3 từ máy (`GetContent("audio/*")`), `DynamicsProcessing` (API 28+) / `Equalizer` (API 26–27) + `BassBoost` + `Virtualizer` + `Visualizer` (xin quyền `RECORD_AUDIO`), phát hiện loa ngoài/rút tai nghe (`ACTION_AUDIO_BECOMING_NOISY`), và **Global `Session 0` + bắt Session app ngoài trong `EqForegroundService`**.
- **Tab 2 & Đo A/B (`ui/eq/` + `ui/soundtest/`):**
  - `EqFragment.kt`, `EqCurveView.kt`, `fragment_eq.xml`: Công tắc `AUTO-EQ ↔ ORIGINAL` đồng bộ Tab 1 (mờ & khóa khi tắt), Cơ bản (3 cần căn giữa) ↔ Nâng cao (5 cột dọc + BassBoost + Virtualizer), Ngăn kéo Trình phát + Seekbar + Công tắc Session 0.
  - `SoundTestActivity.kt` + `activity_sound_test.xml`: Trắc nghiệm Đo gu A/B 5 bước (`1/5..5/5`, thẻ chữ `A`/`B`, 1 nút Play/Pause, tinh chỉnh `-1.0/+1.0 dB` nối thẳng `AudioEngine`) -> ghi kết quả vào `EqStateHolder`.
- **Bảo vệ 30s:** Cơ chế `Session 0` trong `EqForegroundService`, đơn vị `millibel`, công thức tổng hợp 3 lớp `EqStateHolder` và thuật toán cộng dB trong `SoundTestActivity`.

### Thành viên 3 — **Long (`TV3`)** | Nhánh `feat/cloud-long`
- **Tab 3 (`ui/presets/`):**
  - `PresetsFragment.kt`, `fragment_presets.xml`, `item_preset_folder.xml`, `dialog_save_sync.xml`: Gom Preset thành **Folder theo tai nghe** (xổ/thu gọn, icon sóng động bên trái cả preset lẫn thư mục), áp dụng giữ nguyên Tab 3, lưu JSON trong `SharedPreferences`, đồng bộ real-time qua **Firebase Cloud Firestore** (`Sync Code` khôi phục toàn bộ thiết bị & `Share Code` 6 ký tự ngẫu nhiên), bảo vệ xóa bằng Anonymous Auth `ownerUid`.
- **Đan xen Tab 2 (`AI & Preset` — phối hợp cùng Minh):**
  - `data/PresetCatalog.kt` + `ui/presets/AiEqAdvisor.kt` + `ui/presets/GeminiEqClient.kt` + `ui/presets/AiPresetDialog.kt` + `dialog_ai_preset.xml`: Lượt 3.1 dựng bộ 8 Preset Wavelet (*Mặc định 0dB, Bass Mạnh, Rõ Giọng, V-Shape, Acoustic, Êm Tai, Sáng Chi Tiết, FPS Gaming*), popup danh sách dọc có thanh cuộn & bộ phân tích từ khóa Offline; Lượt 3.2 tích hợp Gemini REST API (`Coroutines Dispatchers.IO`, đọc `AiPromptContext` do Minh cung cấp) + Fallback từ khóa Offline tự động.
- **Bảo vệ 30s:** `addSnapshotListener()` theo `syncCode`, cơ chế `ownerUid`, `PresetCatalog` và luồng `AiEqAdvisor` + `GeminiEqClient` tự chọn Preset nền + fallback offline.
