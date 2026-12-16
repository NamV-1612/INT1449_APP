# PHÂN CHIA THƯ MỤC & CÔNG VIỆC CODE (`CODE_DIVISION`) — NHÓM 3 THÀNH VIÊN

> **Đội hình & Phân công Chính thức:**
> - **Minh (TV1):** Khung App (`MainActivity`), Theme Light/Dark, Song ngữ VI/EN, **Tab 1 (`ui/device/` + `HeadphoneRepository`)**, đồng hành phần **Ngữ cảnh & Tag Mod phần cứng `AI & Preset` (`AiPromptContext` + `dialog_ai_preset`)** và **Báo cáo Word 8 mục + Slide**.
> - **Nam (TV2):** Lõi âm thanh **`audio/` (`DspSessionEffects`, `AudioEngine` Session 0, `EqForegroundService`, `ContextProfileResolver`)**, **Tab 2 (`ui/eq/`)** và **Đo gu A/B 10 bước (`ui/soundtest/`)**.
> - **Long (TV3):** **Tab 3 Kho lưu & Cloud (`ui/presets/`)** và lõi **`AI & Preset` (`PresetCatalog.kt` + `AiEqAdvisor.kt` + `GeminiEqClient.kt` + `GeminiRemoteConfig.kt` + logic `AiPresetDialog.kt`)**.
>
> **Nguyên tắc bắt buộc (INT1449):**
> 1. Cả 3 thành viên **tự viết cả Giao diện (`.xml`) và Logic (`.kt`)** đúng module được phân công, dùng **ViewBinding** để tự sửa được trong **30 giây** khi bảo vệ.
> 2. **Tách lớp độc lập phần âm thanh (`audio/`) theo Hướng 1 (`audioSessionId = 0`):** Các màn hình UI chỉ đọc/ghi qua `EqStateHolder` và gọi `AudioEngine`, không can thiệp chi tiết Session ID bên dưới.

---

## 1. Giải thích Chi tiết Cấu trúc Thư mục Thực tế (`com.soundiff.app`)

```text
smart-auto-eq/
├── data/
│   └── autoeq_headphones.json                # Nguồn chuẩn 6.033 mẫu tai nghe AutoEq gốc & 3 profile bối cảnh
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
    │       ├── item_headphone.xml            # [Minh] Item tai nghe trong danh sách tìm kiếm 6.033 mẫu
    │       ├── fragment_eq.xml               # [Nam] Tab 2 Công tắc EQ + Cơ bản/Nâng cao + Auto Negative EQ + Ngăn kéo Trình phát
    │       ├── activity_sound_test.xml       # [Nam] Màn hình Đo gu A/B 10 bước (1/10..10/10, thẻ A/B, -12..+12 dB)
    │       ├── dialog_ai_preset.xml          # [Long dựng 3.1, Minh nâng cấp UI & Tag Mod] Popup AI & Preset (ô nhập + chip gợi ý + chip mod phần cứng + danh sách + bảng Trước->Sau)
    │       ├── fragment_presets.xml          # [Long] Tab 3 Sync Code + Folder Preset + Share Code
    │       ├── item_preset_folder.xml        # [Long] Header Folder tai nghe + card Preset có icon sóng bên trái
    │       └── dialog_save_sync.xml          # [Long] Popup Lưu & Tạo mã chia sẻ 6 ký tự
    └── java/com/soundiff/app/
        ├── MainActivity.kt                   # [Minh] Điều hướng 3 Tab & giữ trạng thái ViewPager2
        ├── data/                             # [Giao ước chung]
        │   ├── Models.kt                     # HeadphoneProfile (kèm nightBands/streetBands/fpsBands), ListeningContext, EqPreset
        │   ├── HeadphoneRepository.kt        # [Minh] Đọc nền JSON, lọc/sắp xếp A–Z 6.033 tai nghe từ assets/autoeq_headphones.json
        │   ├── AiPromptContext.kt            # [Minh] Đóng gói ngữ cảnh tai nghe + môi trường + HardwareModTag + 5 dải dB & 4 chip gợi ý VI/EN
        │   └── PresetCatalog.kt              # [Long] Bộ 8 Preset có sẵn kiểu Wavelet (Flat, Bass, Vocal, V-Shape, Acoustic...)
        ├── audio/                            # [Nam — Tách riêng hoàn toàn khỏi UI]
        │   ├── EqStateHolder.kt              # [Chung] StateFlow trung tâm giữ trạng thái bật/tắt, Profile, 3/5-band, Auto Negative EQ
        │   ├── DspSessionEffects.kt          # [Nam] DynamicsProcessing (API 28+, Auto Makeup Gain + Limiter -0.1dB/10:1) / Equalizer (API 26–27) + BassBoost + Virtualizer
        │   ├── ContextProfileResolver.kt     # [Nam] Giải mã 5 dải riêng theo graph tai nghe cho Ban đêm / Ngoài phố / FPS
        │   ├── AudioEngine.kt                # [Nam] MediaPlayer + DspSessionEffects + Visualizer + attachGlobalSession + setAbTestBypass
        │   └── EqForegroundService.kt        # [Nam] ForegroundService giữ audioSessionId = 0 chạy bền khi mở Spotify/YouTube
        └── ui/
            ├── device/
            │   └── DeviceFragment.kt         # [Minh] Tab 1: Chọn tai nghe (nạp dải chuẩn vào EqStateHolder), ảnh tùy chỉnh, 4 Profile, Công tắc EQ ↔ ORIGINAL
            ├── eq/
            │   ├── EqFragment.kt             # [Nam] Tab 2: Công tắc EQ, khóa Profile tự động + nút Mở Tùy chỉnh, Cơ bản/Nâng cao, Auto Negative EQ, Trình phát + Session 0
            │   └── EqCurveView.kt            # [Nam] Custom View vẽ đường cong EQ mượt real-time
            ├── soundtest/
            │   ├── SoundTestActivity.kt      # [Nam] Đo gu A/B 10 bước (-12..+12 dB) bypass Session 0, ghi đè sạch vào EqStateHolder
            │   ├── SoundTestAudioPlayer.kt   # [Nam] Trình phát độc lập cho màn hình Đo gu A/B
            │   └── SoundTestCalculator.kt    # [Nam] Bộ tính & chuẩn hóa đường cong 3/5-band cho Đo gu A/B
            └── presets/
                ├── PresetsFragment.kt        # [Long] Tab 3: Folder theo tai nghe, icon sóng động trái, SharedPreferences + Firestore Sync
                ├── AiPresetDialog.kt         # [Long & Minh] Dialog AI & Preset: chip ngữ cảnh, chip mod phần cứng, bảng so sánh Trước->Sau khớp mốc nền
                ├── AiEqAdvisor.kt            # [Long] Bộ phân tích từ khóa Offline (có mod phần cứng) & điều phối Gemini (kèm baselineGainsDb)
                ├── GeminiEqClient.kt         # [Long] Gọi Gemini REST API (gemini-4-hydrogen fallback gemini-3.5-flash-lite, Structured JSON)
                └── GeminiRemoteConfig.kt     # [Long] Đọc và cache GEMINI_API_KEY từ Cloud Firestore (appConfig/ai)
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
  - `data/HeadphoneRepository.kt`: Nạp 6.033 mẫu tai nghe từ `assets/autoeq_headphones.json` trên nền IO, lọc theo phân loại (`Tất cả`, `Nhét tai`, `TWS`, `Chụp tai`) & sắp xếp `A–Z / Z–A`.
  - `data/AiPromptContext.kt` & đồng hành `AI & Preset`: Đóng gói ngữ cảnh tai nghe/môi trường/tình trạng mod phần cứng (`HardwareModTag`) + 5-band dB + 4 chip gợi ý thích ứng VI/EN (`tab1_ai_*`); nâng cấp `dialog_ai_preset.xml` thêm 3 chip tình trạng phần cứng.
  - `ui/device/DeviceFragment.kt` + `fragment_device.xml`: Công tắc `AUTO-EQ ↔ ORIGINAL`, khóa xám 4 Profile khi tắt, nạp thẳng đường cong tai nghe vào thanh trượt Tab 2 khi chọn (`withSelectedHeadphone`), tìm kiếm 6.033 mẫu, lưu tai nghe vào `SharedPreferences`.
- **Tài liệu & Báo cáo:** Chủ trì **Báo cáo Word 8 mục**, tổng hợp ảnh chụp máy thật từ cả nhóm và **Slide thuyết trình bảo vệ**.
- **Bảo vệ 30s:** `ViewPager2` 3 tab, chuyển ngôn ngữ `VI/EN` runtime, `HeadphoneRepository` lọc/sắp xếp A–Z bất đồng bộ và lưu `SharedPreferences`.

### Thành viên 2 — **Nam (`TV2`)** | Nhánh `feat/audio-nam`
- **Lõi âm thanh (`audio/`):**
  - `DspSessionEffects.kt`, `AudioEngine.kt`, `EqForegroundService.kt`, `ContextProfileResolver.kt` + `AndroidManifest.xml`: `MediaPlayer` phát nhạc mẫu `res/raw/` + chọn MP3 từ máy (`GetContent("audio/*")`), `DynamicsProcessing` (API 28+, Auto Makeup Gain + Limiter `-0.1 dB / ratio 10`) / `Equalizer` (API 26–27) + `BassBoost` + `Virtualizer` + `Visualizer` (xin quyền `RECORD_AUDIO`), phát hiện loa ngoài/rút tai nghe (`ACTION_AUDIO_BECOMING_NOISY`), và **Global `Session 0` + bắt Session app ngoài trong `EqForegroundService`**.
- **Tab 2 & Đo A/B (`ui/eq/` + `ui/soundtest/`):**
  - `EqFragment.kt`, `EqCurveView.kt`, `fragment_eq.xml`: Công tắc `AUTO-EQ ↔ ORIGINAL` đồng bộ Tab 1 (mờ & khóa khi tắt), tách rạch ròi `Tùy chỉnh` (hiển thị & phát thẳng thông số tai nghe) với 3 Profile Auto (hiển thị banner + nút `Mở Tùy chỉnh`), Cơ bản (3 cần) ↔ Nâng cao (5 cần + BassBoost + Virtualizer) + nút **Auto Negative EQ (0 dB)**, Trình phát + Session 0.
  - `SoundTestActivity.kt` + `SoundTestAudioPlayer.kt` + `SoundTestCalculator.kt` + `activity_sound_test.xml`: Trắc nghiệm Đo gu A/B 10 bước (`-12..+12 dB`) phát trên player độc lập (tự bypass Session 0), ghi đè sạch kết quả vào `EqStateHolder`.
- **Bảo vệ 30s:** Cơ chế `Session 0` trong `EqForegroundService`, Auto Makeup Gain + Limiter chống clipping, `withAutoNegativeEq()`, tách Profile Auto trong `EqStateHolder` và thuật toán ghi đè 10 bước trong `SoundTestCalculator`.

### Thành viên 3 — **Long (`TV3`)** | Nhánh `feat/cloud-long`
- **Tab 3 (`ui/presets/`):**
  - `PresetsFragment.kt`, `fragment_presets.xml`, `item_preset_folder.xml`, `dialog_save_sync.xml`: Gom Preset thành **Folder theo tai nghe** (xổ/thu gọn, icon sóng động bên trái cả preset lẫn thư mục), áp dụng giữ nguyên Tab 3, lưu JSON trong `SharedPreferences`, đồng bộ real-time qua **Firebase Cloud Firestore** (`Sync Code` khôi phục toàn bộ thiết bị & `Share Code` 6 ký tự ngẫu nhiên), bảo vệ xóa bằng Anonymous Auth `ownerUid`.
- **Đan xen Tab 2 (`AI & Preset` — phối hợp cùng Minh):**
  - `data/PresetCatalog.kt` + `ui/presets/AiEqAdvisor.kt` + `ui/presets/GeminiEqClient.kt` + `ui/presets/GeminiRemoteConfig.kt` + `ui/presets/AiPresetDialog.kt`: Bộ 8 Preset Wavelet (*Mặc định 0dB, Bass Mạnh, Rõ Giọng, V-Shape, Acoustic, Êm Tai, Sáng Chi Tiết, FPS Gaming*), gọi Gemini REST API (`gemini-4-hydrogen` fallback `gemini-3.5-flash-lite`, đọc `GEMINI_API_KEY` từ Firestore `appConfig/ai` hoặc `local.properties`), bảng Trước -> Sau đồng nhất mốc nền `baselineGainsDb`, nối chip mod phần cứng `AiPromptContext`, và Fallback từ khóa Offline tự động.
- **Bảo vệ 30s:** `addSnapshotListener()` theo `syncCode`, cơ chế `ownerUid`, `GeminiRemoteConfig` đọc `appConfig/ai`, đồng nhất mốc `baselineGainsDb` trong `AiEqAdvisor`/`AiPresetDialog` và fallback `gemini-3.5-flash-lite` + Offline.
