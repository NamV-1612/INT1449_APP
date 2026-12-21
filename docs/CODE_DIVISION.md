# PHÂN CHIA THƯ MỤC & CÔNG VIỆC CODE (`CODE_DIVISION`) — NHÓM 3 THÀNH VIÊN

> **Đội hình & Phân công Chính thức:**
> - **Minh (TV1):** Khung App (`MainActivity`), Hệ thống Theme/Font/Motion (`SoundiffViewInflater`, `SoundiffFonts`, `StudioMotion`, `StudioToast`, `WaveBottomSheetHelper`), **Tab 1 (`ui/device/` + `HeadphoneRepository`)**, đồng hành phần **Ngữ cảnh `AI & Preset` (`AiPromptContext` + UI `dialog_ai_preset`)** và **Báo cáo Word + Slide**.
> - **Nam (TV2):** Lõi âm thanh **`audio/` (`DspSessionEffects`, `AudioEngine` Session 0, `EqForegroundService`, `ContextProfileResolver`, `EqStateHolder`)**, **Tab 2 (`ui/eq/`)** và **Đo gu A/B 10 bước (`ui/soundtest/`)**.
> - **Long (TV3):** **Tab 3 Kho lưu & Cloud (`ui/presets/`)** và lõi **`AI & Preset` (`PresetCatalog.kt` + `AiEqAdvisor.kt` + `GeminiEqClient.kt` + `GeminiRemoteConfig.kt` + logic `AiPresetDialog.kt`)**.
>
> **Nguyên tắc bắt buộc (INT1449):**
> 1. Cả 3 thành viên **tự viết cả Giao diện (`.xml`) và Logic (`.kt`)** đúng module được phân công, dùng **ViewBinding** để tự sửa được trong **30 giây** khi bảo vệ.
> 2. **Tách lớp độc lập phần âm thanh (`audio/`) theo Hướng 1 (`audioSessionId = 0`):** Các màn hình UI chỉ đọc/ghi qua `EqStateHolder` và gọi `AudioEngine`, không can thiệp chi tiết Session ID bên dưới.

---

## 1. Giải thích Chi tiết Cấu trúc Thư mục Thực tế (`com.soundiff.app`)

```text
smart-auto-eq/
├── README.md
├── CONTRIBUTING.md
├── firebase.json
├── firestore.rules
├── data/
│   └── autoeq_headphones.json                # Nguồn chuẩn 6.033 mẫu tai nghe AutoEq gốc & 3 profile bối cảnh
├── docs/
│   ├── README.md                             # Mục lục điều hướng toàn bộ tài liệu trong docs/
│   ├── APP_SPEC_SMART_AUTO_EQ.md             # Đặc tả UI/UX & 8 trạng thái màn hình (đồng bộ bản hoàn thiện)
│   ├── CODE_DIVISION.md                      # File này — cấu trúc thư mục & phân công Minh/Nam/Long
│   ├── UI_DESIGN_SPEC.md                     # Đặc tả chuẩn hóa Soft Stone Studio
│   ├── DEMO_VS_ANDROID_AUDIT.md              # Đối chiếu chi tiết demo HTML vs code Android
│   ├── TONG_HOP_BAO_CAO_SOUNDIFF.md          # Tổng hợp 8 mục báo cáo Word & chiến lược ôn bảo vệ
│   ├── KICH_BAN_CODE_THEO_LUOT.md            # Kịch bản phát triển theo từng lượt commit
│   ├── GHI_CHU_KIEN_THUC_UI_MINH.md          # Sổ tay bảo vệ Minh (TV1)
│   ├── GHI_CHU_KIEN_THUC_AUDIO_NAM.md        # Sổ tay bảo vệ Nam (TV2)
│   ├── GHI_CHU_KIEN_THUC_CLOUD_AI_LONG.md    # Sổ tay bảo vệ Long (TV3)
│   └── gemini.md                             # Roadmap nâng cấp tương lai
├── scripts/
│   ├── sync_autoeq_catalog.py                # Script đồng bộ danh mục AutoEq 6.033 mẫu
│   └── fetch_headphone_photos.py             # Script hỗ trợ lấy ảnh mẫu
├── tests/
│   └── firebase/                             # Bộ kiểm thử bảo mật Firestore Rules (Node.js)
├── ui-mockup/
│   ├── assets/                               # Ảnh mẫu dùng trong HTML prototype
│   ├── soundiff-interactive.html             # Prototype chạy thử (VI/EN, Light/Dark, Web Audio)
│   └── soundiff-figma-board.html             # Bảng thiết kế tổng hợp màn hình
└── android/
    ├── local.properties.example              # Mẫu cấu hình sdk.dir & GEMINI_API_KEY
    └── app/src/main/
    ├── AndroidManifest.xml                   # [Nam] Quyền (RECORD_AUDIO, MODIFY_AUDIO_SETTINGS, INTERNET, FOREGROUND_SERVICE*, POST_NOTIFICATIONS) + Adaptive Icon + EqForegroundService
    ├── assets/
    │   └── autoeq_headphones.json            # [Minh] Bản sao offline 6.033 mẫu đọc trực tiếp khi mất mạng
    ├── res/
    │   ├── raw/                              # [Nam] 6 file WAV mẫu (sample_demo_beat, sample_step1_bass .. sample_step5_vshape)
    │   ├── font/                             # [Minh] Font offline: space_grotesk_*.ttf, inter_*.ttf, jetbrains_mono_*.ttf + XML
    │   ├── mipmap-anydpi-v26/                # [Minh] Adaptive Launcher Icon (@mipmap/ic_launcher & ic_launcher_round) hỗ trợ cả monochrome
    │   ├── drawable/ & drawable-night/       # [Minh] Icon launcher (foreground/background/monochrome), 3 ảnh studio PNG tách nền, Gradient Studio, wave cap, seekbar
    │   ├── values/ & values-night/           # [Minh & Long] colors.xml (kèm token Tab 3 & Notification), themes.xml, styles_typography.xml (`Brand` 20sp, `HeroTitle` 32sp)
    │   ├── values/ & values-en/              # [Minh chủ trì, 3 bạn bổ sung] strings.xml song ngữ VI / EN
    │   └── layout/
    │       ├── activity_main.xml             # [Minh] TopoBgView + TopBar + ViewPager2 + Overlay Blur + Global Mini-Player + Floating Island Nav + StudioToast
    │       ├── notification_context_bar.xml  # [Nam] Custom RemoteViews thông báo chỉnh nhanh 4 môi trường + nút Tắt EQ
    │       ├── fragment_device.xml           # [Minh] Tab 1 Hero (`autoSize` 32sp) + công tắc EQ + 4 Profile + FinderPeek/Sheet + speaker warn nổi
    │       ├── item_headphone.xml            # [Minh] Item tai nghe trong danh sách tìm kiếm 6.033 mẫu
    │       ├── bottom_sheet_player_drawer.xml # [Minh] Ngăn kéo trình phát dùng chung 3 tab (Wave Cap 34dp, chọn nhạc mẫu & nhạc máy)
    │       ├── item_player_track.xml         # [Minh] Hàng bài nhạc mẫu trong Player Drawer
    │       ├── dialog_wave_confirm.xml       # [Minh] Mẫu xác nhận Wave Bottom Sheet dùng chung
    │       ├── fragment_eq.xml               # [Nam] Tab 2 Công tắc EQ + Cơ bản (3 thẻ cân chiều cao) / Nâng cao (5 fader dọc) + lớp blur khóa Profile
    │       ├── activity_sound_test.xml       # [Nam] Màn hình Đo gu A/B 10 bước (2 thẻ A/B căn giữa dọc, -12..+12 dB)
    │       ├── dialog_ai_preset.xml          # [Long dựng, Minh nâng cấp UI] Wave Sheet AI & Preset + bảng so sánh 5 dải ngang
    │       ├── item_ai_preset.xml            # [Long & Minh] Card preset nền cuộn ngang gọn trong popup AI & Preset
    │       ├── fragment_presets.xml          # [Long] Tab 3 Sync Code (đầu trang gọn) + Ô tải/gộp + Folder Preset + nút Lưu tông nâu/cam nâu
    │       ├── item_preset_folder.xml        # [Long] Header Folder tai nghe + MiniWaveView
    │       ├── item_preset.xml               # [Long] Thẻ Preset trong folder (badge 3 dải + Cloud/Local + MiniWaveView)
    │       ├── dialog_save_sync.xml          # [Long] Wave Sheet Lưu & đồng bộ Cloud
    │       ├── dialog_share_code.xml         # [Long] Wave Sheet hiển thị & sao chép Share Code 6 ký tự (1 CTA duy nhất)
    │       └── dialog_sync_code.xml          # [Long] Wave Sheet Đổi mã đồng bộ Sync Code
    └── java/com/soundiff/app/
        ├── MainActivity.kt                   # [Minh] ViewPager2, KEY_SELECTED_TAB, navActivePill, Global Mini-Player, StudioToast (1.5s), STREAM_MUSIC, POST_NOTIFICATIONS & RenderEffect blur
        ├── data/                             # [Giao ước chung]
        │   ├── Models.kt                     # HeadphoneProfile (kèm nightBands/streetBands/fpsBands), ListeningContext, EqPreset
        │   ├── HeadphoneRepository.kt        # [Minh] Đọc nền JSON 6.033 tai nghe, lọc/sắp xếp A–Z, map 3 drawable Light/Dark theo loại
        │   ├── AiPromptContext.kt            # [Minh] Đóng gói ngữ cảnh tai nghe + môi trường + 5 dải dB & 4 chip gợi ý VI/EN
        │   └── PresetCatalog.kt              # [Long] Bộ 8 Preset có sẵn kiểu Wavelet (Mặc định 0dB, Bass Mạnh, Rõ Giọng, V-Shape, Acoustic...)
        ├── audio/                            # [Nam — Tách riêng hoàn toàn khỏi UI]
        │   ├── EqStateHolder.kt              # [Chung] StateFlow trung tâm giữ trạng thái bật/tắt, Profile, 3/5-band, withSelectedHeadphone, withAutoNegativeEq
        │   ├── DspSessionEffects.kt          # [Nam] DynamicsProcessing (API 28+, `0 dB` trung tính / `-4 dB` Ban đêm + Limiter `-0.5 dB / 4:1`) / Equalizer + BassBoost + Virtualizer
        │   ├── ContextProfileResolver.kt     # [Nam] Giải mã 5 dải riêng theo graph tai nghe cho Ban đêm / Ngoài phố / FPS
        │   ├── LocalPcmPlayer.kt             # [Nam] Giải mã PCM (`MediaExtractor` + `MediaCodec` + `AudioTrack`) cho nhạc máy tránh Audio Offload max volume
        │   ├── AudioEngine.kt                # [Nam] Quản lý thống nhất MediaPlayer WAV + LocalPcmPlayer + Session 0 & session app ngoài + AudioPlaybackCallback
        │   └── EqForegroundService.kt        # [Nam] ForegroundService luôn sống giữ Session 0, AudioPlaybackCallback & thanh thông báo chỉnh nhanh 4 môi trường
        └── ui/
            ├── common/                       # [Minh] Thành phần UI dùng chung toàn app
            │   ├── TopoBgView.kt             # Nền 10 lớp sóng sin chuyển động ngang 18s/chu kỳ
            │   ├── MiniWaveView.kt           # Biểu tượng sóng âm động cho thẻ & thư mục đang dùng
            │   ├── SoundiffFonts.kt          # Ép font tĩnh Space Grotesk đồng nhất cho mọi View & Canvas, tắt faux-bold
            │   ├── SoundiffViewInflater.kt   # LayoutInflater tùy biến chặn ROM OEM ghi đè font hệ thống (gồm cả MaterialButton)
            │   ├── StudioMotion.kt           # Đường cong EASE_OUT / SPRING và hiệu ứng nhấn thu phóng nút
            │   ├── StudioToast.kt            # Thông báo pill nổi top-center (`1.5s`) phong cách Studio thay Android Toast
            │   ├── WaveBottomSheetHelper.kt  # Bọc mọi modal thành Wave Bottom Sheet 34dp gắn lên globalModalHost
            │   └── PlayerDrawerBottomSheet.kt # Ngăn kéo chọn nhạc mẫu WAV / file nhạc máy PCM
            ├── device/
            │   ├── DeviceFragment.kt         # [Minh] Tab 1: Hero `autoSize` 32sp, 4 Profile, kéo mở/thu gọn 1:1 Finder Sheet, giữ vị trí khi đổi loa ngoài
            │   ├── FinderDragContainers.kt   # [Minh] `FinderPeekLayout` & `FinderSheetLayout` bắt cử chỉ kéo 1:1 và re-anchor khi cuộn tới đỉnh RecyclerView
            │   ├── HeroRevealImageView.kt    # [Minh] Custom ImageView chạy hiệu ứng đen trắng mờ → tô màu từ dưới lên khi đổi tai nghe
            │   └── HeadphoneAdapter.kt       # [Minh] Adapter danh sách 6.033 mẫu tai nghe (Diff / notify tối ưu)
            ├── eq/
            │   ├── EqFragment.kt             # [Nam] Tab 2: Công tắc EQ, blur khóa cả vùng EQ khi dùng Profile tự động, Cơ bản/Nâng cao
            │   ├── EqCurveView.kt            # [Nam] Custom View vẽ đường cong EQ Cubic Bezier mượt + chuyển trạng thái 200ms
            │   └── VerticalFaderSeekBar.kt   # [Nam] Fader dọc vẽ & chạm 1:1 cho 5 dải Nâng cao
            ├── soundtest/
            │   ├── SoundTestActivity.kt      # [Nam] Đo gu A/B 10 bước (-12..+12 dB) bypass Session 0, ghi đè sạch vào EqStateHolder
            │   ├── SoundTestAudioPlayer.kt   # [Nam] Trình phát độc lập cho màn hình Đo gu A/B
            │   └── SoundTestCalculator.kt    # [Nam] Bộ tính & chuẩn hóa đường cong 3/5-band cho Đo gu A/B
            └── presets/
                ├── PresetsFragment.kt        # [Long] Tab 3: Folder theo tai nghe, icon sóng động trái, tự ẩn bàn phím tránh đè blur
                ├── PresetFoldersAdapter.kt   # [Long] Adapter DiffUtil hiển thị thư mục & preset
                ├── PresetVaultViewModel.kt   # [Long] ViewModel quản lý kho preset, nhớ appliedId, tự kết nối ngầm & xem lại read-only sau Clear Data
                ├── PresetStore.kt            # [Long] Lưu/đọc preset, mã SND- máy, custom sync code & applied_preset_id (SharedPreferences)
                ├── PresetCodec.kt            # [Long] Mã hóa / giải mã dữ liệu preset
                ├── SavedPreset.kt            # [Long] Model preset đã lưu & matches() dung sai float 0.05f
                ├── CloudCodes.kt             # [Long] Sinh mã đồng bộ duy nhất `SND-XXXXXXXX` theo ANDROID_ID (`forDevice`) & mã Share 6 ký tự
                ├── CloudPresetRepository.kt  # [Long] Đồng bộ Firestore (Anonymous Auth ownerUid, openVault, customizeOwnCode, downloadVaultPresets, Share Code)
                ├── AiPresetDialog.kt         # [Long & Minh] Wave Sheet AI & Preset: thẻ ngang, bảng 5 dải Trước→Sau ngang, chip gợi ý động
                ├── AiEqAdvisor.kt            # [Long] Bộ phân tích từ khóa Offline (có mod phần cứng) & điều phối Gemini (kèm baselineGainsDb)
                ├── GeminiEqClient.kt         # [Long] Gọi Gemini REST API (gemini-helium + thinkingLevel="minimal", fallback gemini-4-helium / flash-lite)
                └── GeminiRemoteConfig.kt     # [Long] Đọc và cache GEMINI_API_KEY từ Cloud Firestore (appConfig/ai)
```

---

## 2. Giao ước Dữ liệu & Kiến trúc Hướng 1 (`audioSessionId = 0`)

1. **`data/Models.kt` & `audio/EqStateHolder.kt`:** Là cầu nối duy nhất giữa 3 thành viên. Mọi thao tác từ Tab 1 (`Minh`), Tab 2 / Đo gu A/B (`Nam`), hoặc Tab 3 / `AI & Preset` (`Long`) đều cập nhật vào `EqStateHolder` rồi truyền xuống `AudioEngine` / `DspSessionEffects`.
2. **Cách chạy Hướng 1 (`Session 0`) chuẩn & đồng bộ `MediaPlayer`/`LocalPcmPlayer` trong `audio/` (`Nam` phụ trách):**
   - Trong `DspSessionEffects.attach()`, app ưu tiên **`DynamicsProcessing` (API 28+, Post-EQ 5 dải + `0.0 dB` trung tính / `-4.0 dB` Ban đêm + Limiter `-0.5 dB / ratio 4:1`)** và tự dự phòng **`Equalizer` (API 26–27 hoặc máy chặn `DynamicsProcessing`)** cùng `BassBoost` và `Virtualizer`.
   - Khi phát nhạc ngay trong app: nhạc mẫu `.wav` (`MediaPlayer`) và nhạc chọn từ máy (`LocalPcmPlayer` giải mã qua `MediaExtractor` + `MediaCodec` + `AudioTrack` ra PCM trên `MixerThread` tránh Compressed Offload max volume) đều gắn hiệu ứng trực tiếp trên `audioSessionId` + `Visualizer` (nếu có quyền `RECORD_AUDIO`).
   - Khi bật EQ: `EqForegroundService` luôn giữ sống (tránh race condition `onDestroy()` phá EQ của `MediaPlayer`), giữ **`audioSessionId = 0`** với `priority = 1000`, bắt `OPEN_AUDIO_EFFECT_CONTROL_SESSION`, lắng nghe `AudioManager.AudioPlaybackCallback` và hiển thị thanh thông báo chỉnh nhanh 4 môi trường (`notification_context_bar.xml`).

---

## 3. Phân công Chi tiết theo Thế mạnh từng Thành viên

### Thành viên 1 — **Minh (`TV1`)** | Nhánh `feat/ui-minh`
- **Code phụ trách:**
  - `MainActivity.kt`, `activity_main.xml`, Adaptive Icon (`mipmap-anydpi-v26/`, `ic_launcher_*`), Theme Sáng/Tối (`colors.xml`, `values-night/colors.xml`), Song ngữ VI/EN (`strings.xml`, `values-en/strings.xml`), **`SoundiffViewInflater` + `SoundiffFonts`** (khóa font `Space Grotesk`), **`StudioMotion` + `StudioToast` (`1.5s`)**, **`WaveBottomSheetHelper`** (`globalModalHost` + blur + dịch IME modal ngắn), `KEY_SELECTED_TAB` & **`Cross-Dissolve + Micro-Lift`** chuyển tab.
  - `data/HeadphoneRepository.kt`: Nạp nền 6.033 mẫu tai nghe từ `assets/autoeq_headphones.json`, lọc theo phân loại (`Tất cả`, `Nhét tai`, `TWS`, `Chụp tai`) & sắp xếp `A–Z / Z–A`, ánh xạ 3 ảnh studio PNG tách nền Light/Dark.
  - `data/AiPromptContext.kt` & nâng cấp UI `AI & Preset`: Đóng gói ngữ cảnh tai nghe/môi trường + 5-band dB + 4 chip gợi ý thích ứng VI/EN.
  - `ui/device/DeviceFragment.kt`, `FinderDragContainers.kt`, `HeroRevealImageView.kt`, `HeadphoneAdapter.kt`, `fragment_device.xml`: Hero showcase (`32sp` `autoSize`), `HeroRevealImageView` quét màu từ dưới lên, `FinderPeekLayout`/`FinderSheetLayout` kéo mở/thu gọn `1:1` từ mọi vùng & re-anchor đỉnh danh sách, giữ tọa độ ảnh & switch khi cắm/rút tai nghe.
- **Tài liệu & Báo cáo:** Chủ trì **Báo cáo Word**, tổng hợp ảnh chụp máy thật và **Slide thuyết trình bảo vệ**.
- **Bảo vệ 30s:** `SoundiffViewInflater` khóa font tránh ROM OEM, `FinderDragContainers` + `HeroRevealImageView` kéo thả & quét màu `1:1`, `MainActivity` xử lý blur + `KEY_SELECTED_TAB` + IME modal ngắn.

### Thành viên 2 — **Nam (`TV2`)** | Nhánh `feat/audio-nam`
- **Lõi âm thanh (`audio/`):**
  - `DspSessionEffects.kt`, `LocalPcmPlayer.kt`, `AudioEngine.kt`, `EqForegroundService.kt`, `ContextProfileResolver.kt`: `MediaPlayer` phát nhạc WAV mẫu `res/raw/` + **`LocalPcmPlayer`** giải mã PCM (`MediaExtractor` + `MediaCodec` + `AudioTrack`) cho nhạc chọn từ máy tránh lỗi Offload max volume, `DynamicsProcessing` (`0.0 dB` trung tính / `-4.0 dB` Ban đêm + Limiter `-0.5 dB / ratio 4:1`) / `Equalizer` + `BassBoost` + `Virtualizer` + `Visualizer`, khóa phím cứng `STREAM_MUSIC`, chống phát ầm loa ngoài (`ACTION_AUDIO_BECOMING_NOISY`), `EqForegroundService` luôn sống (`Session 0` + `AudioPlaybackCallback` + thanh thông báo chỉnh nhanh 4 môi trường `notification_context_bar.xml`).
- **Tab 2 & Đo A/B (`ui/eq/` + `ui/soundtest/`):**
  - `EqFragment.kt`, `EqCurveView.kt`, `VerticalFaderSeekBar.kt`, `fragment_eq.xml`: Công tắc `AUTO-EQ ↔ ORIGINAL` đồng bộ Tab 1, **làm mờ blur toàn vùng `tab2_eq_body` (`RenderEffect` API 31+)** khi bật Profile tự động kèm thẻ chuyển nhanh về `Tùy chỉnh`, Cơ bản (3 thẻ cân chiều cao) ↔ Nâng cao (5 fader dọc `1:1` + `BassBoost` + `Virtualizer`), đồ thị Bezier chuyển mượt `200ms`.
  - `SoundTestActivity.kt` + `SoundTestAudioPlayer.kt` + `SoundTestCalculator.kt` + `activity_sound_test.xml`: Trắc nghiệm Đo gu A/B 10 bước (`-12..+12 dB`) bypass Session 0, `volumeControlStream = STREAM_MUSIC`, ghi đè sạch kết quả vào `EqStateHolder`.
- **Bảo vệ 30s:** Vì sao MP3 import dùng `LocalPcmPlayer` thay vì Compressed Offload, giữ `EqForegroundService` luôn sống kèm `AudioPlaybackCallback` & Notification 4 môi trường (`RemoteViews` + `PendingIntent`), `DynamicsProcessing` + Limiter `-0.5 dB`, `EqCurveView` Bezier & `SoundTestCalculator`.

### Thành viên 3 — **Long (`TV3`)** | Nhánh `feat/cloud-long`
- **Tab 3 (`ui/presets/`):**
  - `PresetsFragment.kt`, `PresetFoldersAdapter.kt`, `PresetVaultViewModel.kt`, `PresetStore.kt`, `SavedPreset.kt`, `CloudPresetRepository.kt`, `fragment_presets.xml`: Gom Preset thành **Folder theo tai nghe** với sắc nâu/cam nâu & sóng động `MiniWaveView`, **nhớ bền `applied_preset_id`**, **tải/gộp từ Sync Code & Share Code không ghi đè mã cá nhân**, đồng bộ real-time Cloud Firestore (`ownerUid`), tự ẩn bàn phím tránh kẹt blur khi mở Đổi mã Sync.
- **Đan xen Tab 2 (`AI & Preset` — phối hợp cùng Minh):**
  - `data/PresetCatalog.kt` + `AiEqAdvisor.kt` + `GeminiEqClient.kt` + `GeminiRemoteConfig.kt` + `AiPresetDialog.kt`: Bộ 8 Preset Wavelet, gọi Gemini REST API (`gemini-helium` với `thinkingLevel = "minimal"` + chuỗi fallback JSON Schema, đọc key từ Firestore `appConfig/ai` fallback `BuildConfig`), bảng Trước → Sau 5 dải ngang đối chiếu đúng `baselineGainsDb` & Fallback từ khóa Offline.
- **Bảo vệ 30s:** `addSnapshotListener()` + `downloadVaultPresets()`, lưu `applied_preset_id` với dung sai float `0.05f`, `GeminiRemoteConfig` đọc `appConfig/ai`, Structured Output của `GeminiEqClient` (`gemini-helium`) và đồng nhất `baselineGainsDb`.
