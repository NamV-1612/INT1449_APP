# TỔNG HỢP Ý CHÍNH LÀM BÁO CÁO ĐỒ ÁN — SOUNDIFF (`SMART AUTO-EQ`)

> Tài liệu khung cập nhật đồng bộ với mã nguồn & bản dựng cuối cùng (`SOUNDIFF-debug.apk`, Graphify **1.304 nodes / 3.190 edges**), sẵn sàng triển khai thành **Báo cáo Word 8 mục**, **Slide thuyết trình** và **Kịch bản ôn bảo vệ theo từng thành viên** môn *Phát triển Ứng dụng cho các Thiết bị Di động — INT1449*.

---

## 1. Thông tin Dự án & Đội hình (3 Thành viên)
- **Tên ứng dụng:** **SOUNDIFF** (*Smart Auto-EQ*) — Android Native (`com.soundiff.app`), Kotlin + XML + ViewBinding (`minSdk 26`, `compileSdk 34`, `targetSdk 34`).
- **Mục tiêu cốt lõi:** Giúp người dùng tai nghe phổ thông tối ưu chất âm chuẩn AutoEq tức thì, tự thích ứng 4 môi trường nghe (kể cả trên thanh thông báo), tự do đo gu cá nhân hóa, nhờ AI tinh chỉnh theo mô tả tự nhiên và lưu/đồng bộ đa thiết bị không cần tạo tài khoản.
- **Phân công thực tế (chi tiết tại [CODE_DIVISION.md](CODE_DIVISION.md)):**
  - **Minh (`TV1`):** Khung App (`MainActivity` + IME/Blur/Toast 1.5s/`STREAM_MUSIC`/`POST_NOTIFICATIONS`), Hệ thống Soft Stone Studio & Adaptive Launcher Icon (`@mipmap/ic_launcher`, `SoundiffViewInflater` khóa `Space Grotesk`), Tab 1 Thiết bị (`6.033` tai nghe AutoEq, `HeroRevealImageView`, `FinderDragContainers`, tiêu đề `autoSize` `32sp`), `AiPromptContext`, Chủ trì Báo cáo & Slide.
  - **Nam (`TV2`):** Lõi DSP (`DspSessionEffects` `0.0 dB` trung tính + `Limiter -0.5 dB`, `LocalPcmPlayer` giải mã PCM tránh Offload max volume, `AudioEngine` thống nhất, `EqForegroundService` luôn sống kèm `AudioPlaybackCallback` & **Notification chỉnh nhanh 4 môi trường**, `ContextProfileResolver`), Tab 2 Bộ chỉnh EQ (`EqCurveView`, `VerticalFaderSeekBar`), Đo gu A/B 10 bước (`SoundTestActivity` + `SoundTestAudioPlayer` + `SoundTestCalculator`).
  - **Long (`TV3`):** Tab 3 Kho lưu & Đồng bộ Cloud (`PresetsFragment`, `PresetVaultViewModel`, `PresetStore`, `CloudPresetRepository` trên Firebase Firestore + Anonymous Auth), Lõi AI (`PresetCatalog`, `GeminiRemoteConfig`, `GeminiEqClient`, `AiEqAdvisor`, `AiPresetDialog`).

---

## 2. Khung 8 Mục Báo cáo Word (Các Ý Chính Cần Viết)

### Mục 1 — Đặt vấn đề & Mục tiêu đề tài
- Tai nghe giá rẻ thường có đỉnh chói hoặc thiếu cân bằng; các app EQ mặc định trên Android khó dùng với người phổ thông (nhiều thông số dB/Hz) và không có dữ liệu đặc tuyến theo từng model tai nghe.
- Giải pháp SOUNDIFF: Kết hợp kho **6.033 mẫu AutoEq** + **4 chế độ ngữ cảnh** + **Đo gu A/B 10 bước không cần hiểu kỹ thuật** + **Gemini AI** + **Đồng bộ Cloud không cần đăng nhập**.

### Mục 2 — Khảo sát & Công nghệ sử dụng
- **Nền tảng:** Kotlin, Android SDK (`ViewPager2`, `RecyclerView` + `DiffUtil`, Custom Views `Canvas`, `RemoteViews`).
- **Âm thanh (Android AudioFX & Media):** `DynamicsProcessing` (API 28+, Post-EQ 5 dải + `Limiter -0.5 dB / 4:1`, giữ `0 dB` trung tính hoặc `-4 dB` Ban đêm), fallback `Equalizer` (API 26–27), `BassBoost`, `Virtualizer`, `Visualizer` (`RECORD_AUDIO`), `LocalPcmPlayer` (`MediaExtractor` + `MediaCodec` + `AudioTrack` `MODE_STREAM` PCM tránh Audio Offload max volume), `EqForegroundService` (`Session 0` + `OPEN_AUDIO_EFFECT_CONTROL_SESSION` + `AudioPlaybackCallback`).
- **Cloud & AI:** Firebase Anonymous Authentication (`ownerUid`), Cloud Firestore (`syncCode`, `shareCode`, `appConfig/ai`), Gemini REST API (`gemini-helium` với `thinkingLevel = "minimal"` + Structured JSON Schema & Offline Fallback).
- **Lưu trữ cục bộ:** `SharedPreferences` + `Gson`, dữ liệu offline `assets/autoeq_headphones.json`.

### Mục 3 — Phân tích Yêu cầu & Kiến trúc Hệ thống
- Kiến trúc phân lớp tách bạch UI — State — Audio DSP:
  - **Single Source of Truth State:** `EqStateHolder` (`StateFlow<EqUiState>`) kết nối 2 chiều giữa Tab 1, Tab 2, Đo gu A/B, AI & Preset, Tab 3, `Notification` và `AudioEngine`.
  - **Pipeline Audio thống nhất:** `EqForegroundService` luôn giữ sống khi EQ bật (tránh race condition `onDestroy()` hủy nhầm hiệu ứng của `MediaPlayer`), tách rạch ròi `internalPlayingSessionId` và `externalSessionId`, và xử lý nhạc chọn từ máy qua `LocalPcmPlayer` trên `MixerThread` như nhạc WAV mẫu.
  - **Tách riêng Player Đo gu A/B:** `SoundTestAudioPlayer` tự bypass `Session 0` của `AudioEngine` để tránh EQ chồng kép khi làm trắc nghiệm.
  - **Chống xung đột nguồn âm, phím cứng & loa ngoài:** Khóa `volumeControlStream = STREAM_MUSIC`, bắt `ACTION_AUDIO_BECOMING_NOISY` và kiểm tra `AudioDeviceInfo` cảnh báo loa ngoài.

### Mục 4 — Thiết kế Giao diện & Trải nghiệm Người dùng (Soft Stone Studio)
- Phong cách **Soft Stone Studio** đồng bộ giữa HTML Mockup và Android XML:
  - **Adaptive Launcher Icon tối giản (`@mipmap/ic_launcher`):** Biểu tượng 5 thanh sóng âm đồng ấm trên nền slate tối, hỗ trợ `monochrome` cho Material You (API 33+).
  - Nền gradient ấm (`#F8F6F2 → #E8E4DB` Light / `#24262E → #0F1015` Dark) kèm sóng địa hình chuyển động **`TopoBgView`**.
  - **Khóa 100% chữ & số sang font `Space Grotesk`** qua `SoundiffViewInflater` + `SoundiffFonts` (khắc phục lỗi ROM OEM tự đổi font và lỗi faux-bold).
  - **Đảo điều hướng nổi (`Floating Island Nav`)** đồng bộ state khi đổi theme/ngôn ngữ (sửa triệt để lỗi lệch icon Tab 1), **Global Mini-Player**, chuyển tab kiểu **Cross-Dissolve + Micro-Lift (`210ms`)**, **Wave Bottom Sheet `34dp`** kèm `RenderEffect` blur nền (API 31+), **`StudioToast` `1.5s`**, và **hành xử IME thông minh** (chỉ đẩy modal ngắn có ô nhập, giữ cố định nền chính).
  - Hỗ trợ **Dark / Light Mode** (tông nâu ấm / cam nâu) và **Song ngữ Việt – Anh** đổi trực tiếp runtime (`AppCompatDelegate`).

### Mục 5 — Triển khai các Chức năng Cốt lõi theo 3 Tab, Màn phụ & Notification
1. **Tab 1 — Thiết bị (`DeviceFragment`):**
   - Nạp nền bất đồng bộ `6.033` mẫu AutoEq, tìm kiếm debounce, lọc `IEM / TWS / Chụp tai`, sắp xếp `Mặc định / A–Z / Z–A`.
   - Tiêu đề tên tai nghe nổi bật **`32sp`** tự xuống dòng/co chữ (`20–32sp`, tối đa 2 dòng), badge cảnh báo loa ngoài nổi trên đỉnh hero không làm nhảy ảnh, trạng thái chưa kết nối gọn `CHƯA KẾT NỐI`.
   - 3 ảnh studio PNG tách nền riêng cho Light/Dark + hiệu ứng quét màu từ dưới lên (`HeroRevealImageView`).
   - 4 Profile ngữ cảnh (`Tùy chỉnh`, `Ban đêm`, `Ngoài phố`, `FPS`).
   - Ngăn kéo `Wave Finder Sheet` (`FinderPeekLayout` + `FinderSheetLayout`) kéo thả 1:1 từ mọi vùng, tự re-anchor khi cuộn `RecyclerView` tới đỉnh và thu gọn khít thanh peek.
2. **Tab 2 — Âm thanh (`EqFragment`, `SoundTestActivity` & `EqForegroundService`):**
   - Đồ thị đáp tuyến mượt **`EqCurveView`** (Cubic Bezier 5 điểm, morph `200ms`).
   - Chế độ **Cơ bản (3 cần cân chiều cao)** ↔ **Nâng cao (5 `VerticalFaderSeekBar` cảm ứng dọc 1:1 + BassBoost + Virtualizer)**.
   - Tự làm mờ blur toàn vùng EQ (`RenderEffect` API 31+) khi đang khóa theo Profile môi trường + 1 chạm về `Tùy chỉnh`.
   - **Notification 4 môi trường (`notification_context_bar`):** Chuyển nhanh `Tùy chỉnh / Ban đêm / Ngoài phố / FPS` hoặc `Tắt EQ` trực tiếp từ thanh thông báo, đồng bộ tức thì với Tab 1 & Tab 2.
   - **Đo gu A/B 10 bước:** Quét toàn dải từ Sub-Bass đến Tilt (`-12..+12 dB`), ghi đè sạch vào `EqStateHolder`.
   - **AI & Preset (`AiPresetDialog`):** Chọn 8 Preset Wavelet trượt ngang, 4 chip gợi ý theo ngữ cảnh VI/EN (`AiPromptContext`), câu chờ thân thiện *"Đang suy nghĩ cấu hình theo yêu cầu…"*, gọi Gemini `gemini-helium` trả về JSON so sánh 5 dải ngang khớp 100% dấu `+/-` với lời giải thích, tự Fallback Offline.
3. **Tab 3 — Kho lưu & Đồng bộ (`PresetsFragment`):**
   - Quy chuẩn **1 mã đồng bộ duy nhất `SND-XXXXXXXX`** tính tất định từ `ANDROID_ID` (SHA-256) ngay khi mở app, tự âm thầm kết nối Cloud khi có mạng (`connectSilently()`) mà không khóa thao tác UI; nếu người dùng xóa sạch dữ liệu máy, vẫn giữ nguyên mã `SND-XXXXXXXX` theo máy và đọc lại preset cũ dưới dạng read-only (hoặc đổi sang mã tùy chỉnh mới).
   - Header Sync tối giản (đã loại bỏ chữ thừa *"Mã đồng bộ không cần tài khoản"* và ẩn dòng status dài khi đã kết nối ổn định).
   - Gom Preset vào Folder theo tai nghe, nổi bật bằng Gradient Đồng/Cam nâu & sóng động `MiniWaveView`.
   - Nhớ bền preset đang áp dụng (`applied_preset_id`) qua chuyển tab & khởi động lại.
   - Chia sẻ `Share Code` 6 ký tự, tải/gộp từ `Sync Code` hoặc `Share Code` không ghi đè mã cá nhân; phân quyền xóa theo `ownerUid`.

### Mục 6 — Quy trình Phát triển Nhóm, Quản lý Mã nguồn & Hợp thức hóa AI Agent
- **Lộ trình tăng dần:** Khung tối giản → XML thô & nút ma → Lõi chức năng → Tích hợp & Đo gu A/B / Gemini AI / DSP → Kiểm thử máy thật, sửa bug thực tế (`Offload max volume`, `Swipe Sheet 1:1`, `Theme nav icon`, `Notification 4 môi trường`).
- **Cách trình bày vai trò AI Agent (Copilot/Assistant) hợp lý & minh bạch trong Báo cáo:**
  - Định vị AI Agent là **công cụ hỗ trợ kỹ thuật (Development Assistant)** dưới quy trình **Human-in-the-Loop** (người làm chủ toàn bộ yêu cầu, kiến trúc, kiểm thử máy thật & nghiệm thu), **không viết thay mù quáng**:
    1. **Nhóm tự thiết kế:** Đặt đặc tả `APP_SPEC`, chia module `CODE_DIVISION` cho 3 thành viên, thiết kế `EqStateHolder`, luồng DSP, schema Firestore & JSON Schema.
    2. **Phát hiện vấn đề từ máy thật:** Nhóm tự cài APK kiểm thử thực tế để tìm ra lỗi ROM hãng ghi đè font, lỗi MP3 import bị Compressed Audio Offload chạy max volume, lỗi kẹt bàn phím/blur ở Tab 3, lỗi lệch icon Đảo đáy khi đổi theme...
    3. **Dùng AI Agent + Công cụ kỹ thuật:** Kết hợp **Graphify Knowledge Graph (`1.304` nodes / `3.190` edges)** và **Interactive HTML Mockup** để kiểm tra tác động liên module, hỗ trợ tái cấu trúc code sạch (tách `LocalPcmPlayer`, `FinderDragContainers`, `SoundiffViewInflater`) và sinh bộ unit test tự động (`68` test cases) kiểm chứng trước mỗi bản build.

### Mục 7 — Kiểm thử & Đánh giá Kết quả
- **Kiểm thử tự động (JVM Unit Test):** **13 suites / 68 test cases pass (0 failures, 0 errors, 0 skipped)** (`DspSessionEffectsTest`, `EqStateSyncTest`, `HeadphoneCatalogTest`, `SoundTestCalculatorTest`, `AiEqAdvisorTest`, `GeminiEqClientTest`, `AiPresetDialogTest`, `CloudPresetTest`, `PresetCodecTest`, `DeviceUiContractsTest`, `Tab2UiContractsTest`, `Tab3UiContractsTest`, ...).
- **Kiểm thử máy thật (`SOUNDIFF-debug.apk`):**
  - Đổi theme Dark/Light ở mọi tab không lệch icon Đảo đáy; VI/EN runtime; font `Space Grotesk` chuẩn trên ROM OEM.
  - Nghe thử WAV mẫu & MP3/M4A import (`LocalPcmPlayer`) khớp phím volume `STREAM_MUSIC`, không nổ max volume; notification chỉnh nhanh 4 môi trường đồng bộ tức thì; cắm/rút tai nghe (`ACTION_AUDIO_BECOMING_NOISY`).
  - Online Gemini (`gemini-helium`) vs Offline Fallback; Sync/Share Firestore, tự kết nối ngầm `SND-XXXXXXXX` theo `ANDROID_ID` và khôi phục read-only sau Clear Data.

### Mục 8 — Kết luận & Hướng phát triển
- **Kết quả đạt được:** Hoàn thiện bản build `SOUNDIFF-debug.apk` (~18.45 MB) chạy ổn định đầy đủ luồng chính Offline, Audio DSP, Notification chỉnh nhanh & Cloud/AI.
- **Hướng phát triển tương lai** (theo [gemini.md](gemini.md)): Nâng Pre-EQ lên 10–31 band ISO 1/3 octave, Import/Export Equalizer APO (`GraphicEQ`), thêm Quick Settings `TileService` trên thanh thông báo Android và tùy chọn hiện điều khiển 4 môi trường trên màn hình khóa (`VISIBILITY_PUBLIC`).

---

## 3. Chiến lược Ôn tập & Nắm chắc Phần từng Người trước khi Bảo vệ

1. **Nguyên tắc 3 bước "Học ngược từ Bug & Test" (hiệu quả hơn học vẹt từng dòng code):**
   - **Bước 1 — Đọc 1 trang Sổ tay riêng của mình (10 phút):** Mỗi bạn mở đúng file `GHI_CHU_KIEN_THUC_*.md` của mình để nắm sơ đồ dữ liệu và lý do thiết kế.
   - **Bước 2 — Nhớ các "Case Study sửa lỗi thực tế" (dễ ghi điểm nhất khi thầy hỏi):**
     - *Minh:* Vì sao dùng `SoundiffViewInflater` để chặn ROM Xiaomi/Oppo tự đổi font? Vì sao tách `FinderPeekLayout`/`FinderSheetLayout` để vuốt danh sách từ đỉnh `RecyclerView` không bị giật? Vì sao chuyển `navDeviceLabel` sang `GONE` mặc định + lưu `KEY_SELECTED_TAB` sửa được lệch icon khi đổi theme?
     - *Nam:* Vì sao nhạc WAV mẫu chạy ổn mà MP3 import lại max volume trên Offload, và `LocalPcmPlayer` (`MediaExtractor` + `MediaCodec` + `AudioTrack`) giải quyết thế nào? Vì sao giữ `EqForegroundService` chạy liên tục thay vì `stop()` mỗi lần bấm Play? Vì sao `RemoteViews` + `PendingIntent.getService` giúp đổi 4 môi trường từ thanh thông báo?
     - *Long:* Vì sao Firestore dùng Anonymous Auth + `ownerUid` không cho thiết bị khác xóa/ghi đè? Tại sao app dùng mã `SND-XXXXXXXX` tất định từ `ANDROID_ID`, tự kết nối ngầm và sau khi Clear Data lại giữ mã `SND-XXXXXXXX` ở chế độ xem lại read-only? Vì sao ép `responseSchema` JSON và truyền `baseline_bands` cho Gemini?
   - **Bước 3 — Bài test "Sửa nóng 30 giây" tự kiểm chứng (5 phút/người):**
     - *Minh:* Thử đổi thời gian `STUDIO_TOAST_DURATION_MS` trong `MainActivity` hoặc đổi màu điểm nhấn `studio_accent` trong `colors.xml` rồi build lại.
     - *Nam:* Thử đổi mức hạ gain Ban đêm (`-4.0f`) trong `DspSessionEffects.computeInputGainDb()` hoặc đổi ngưỡng `Limiter`.
     - *Long:* Thử thêm 1 preset mẫu vào `PresetCatalog.kt` hoặc sửa gợi ý mặc định trong `AiEqAdvisor.kt` rồi chạy lại Unit Test (`testDebugUnitTest`).

---

## 4. Checklist Ảnh Chụp Máy Thật & Tài liệu Ôn Tập

### Ảnh cần chụp cho Word & Slide:
- [ ] **Icon ngoài Home Screen** (`SOUNDIFF` Adaptive Icon 5 thanh sóng đồng).
- [ ] **Tab 1:** Light Mode & Dark Mode (Hero tai nghe `32sp` + 4 môi trường + cảnh báo loa ngoài), và ảnh mở `Wave Finder Sheet` (nền bị blur).
- [ ] **Tab 2:** Cơ bản, Nâng cao (5 fader dọc), Blur khi bật `Ban đêm`, `Player Drawer` và **thanh Notification 4 môi trường** khi kéo từ đỉnh máy xuống.
- [ ] **Đo gu A/B:** Màn hình bước 1/10 với 2 thẻ A/B và thanh dB.
- [ ] **AI & Preset:** Kết quả `Gemini AI` (bảng 5 dải ngang + chip gợi ý ngữ cảnh) và `Offline Fallback`.
- [ ] **Tab 3:** Giao diện gọn đã bỏ text thừa, Folder & Preset đang chọn (Light nâu ấm & Dark cam nâu), popup `Share Code` 6 ký tự và `Đổi mã đồng bộ`.

### Sổ tay Ôn Bảo Vệ từng Thành viên:
- **Minh (UI/Khung/Tab 1):** [GHI_CHU_KIEN_THUC_UI_MINH.md](GHI_CHU_KIEN_THUC_UI_MINH.md)
- **Nam (Audio/DSP/Tab 2/A-B/Notification):** [GHI_CHU_KIEN_THUC_AUDIO_NAM.md](GHI_CHU_KIEN_THUC_AUDIO_NAM.md)
- **Long (Cloud/Firestore/Gemini AI/Tab 3):** [GHI_CHU_KIEN_THUC_CLOUD_AI_LONG.md](GHI_CHU_KIEN_THUC_CLOUD_AI_LONG.md)
