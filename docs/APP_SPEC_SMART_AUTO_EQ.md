# BẢN MÔ TẢ CHI TIẾT ỨNG DỤNG & LUỒNG HOẠT ĐỘNG (`APP_SPEC`)

**Tên ứng dụng:** **SOUNDIFF** (*Smart Auto-EQ*) — Ứng dụng Tối ưu Âm thanh Cá nhân hóa cho Tai nghe  
**Môn học:** Phát triển Ứng dụng cho các Thiết bị Di động (INT1449)  
**Nền tảng:** Android Native (Kotlin, XML + ViewBinding, `compileSdk 34`, `minSdk 26`, `targetSdk 34` — API 26–27 dùng `Equalizer`, API 28+ dùng `DynamicsProcessing`)  
**Giao diện mẫu & Chuẩn hóa:** [UI_DESIGN_SPEC.md](UI_DESIGN_SPEC.md) · [soundiff-interactive.html](../ui-mockup/soundiff-interactive.html) · [soundiff-figma-board.html](../ui-mockup/soundiff-figma-board.html)

---

## 1. Phạm vi Sản phẩm (In-Scope / Out-of-Scope)

| Trong phạm vi (In-Scope — Đã triển khai) | Ngoài phạm vi (Out-of-Scope) |
| :--- | :--- |
| Mở app dùng ngay, **không bắt buộc Đăng nhập / Đăng ký** (chạy ngầm Firebase Anonymous Auth lấy `ownerUid`) | Không làm màn hình Login/Register/OTP, không làm mạng xã hội feed/comment |
| Kho **6.033 mẫu tai nghe AutoEq** (`10-band FixedBandEQ` kèm sẵn `nightBands` / `streetBands` / `fpsBands`) đọc nền từ `assets/autoeq_headphones.json` | Không thu thập/crawl live từ web ngoài trong lúc chạy app |
| Tìm kiếm (debounce), lọc theo loại (`Nhét tai`, `TWS`, `Chụp tai`) + sắp xếp `Mặc định / A–Z / Z–A`, hiển thị 3 ảnh studio tách nền sẵn Light/Dark (`hp_iem`, `hp_tws`, `hp_overear`) kèm hiệu ứng quét màu từ dưới lên (`HeroRevealImageView`), lưu tai nghe mặc định (`SharedPreferences`) | Không tự động đo tai nghe bằng micro, không chọn ảnh thủ công từ thư viện |
| **4 Chế độ Profile Nghe:** *Tùy chỉnh (dùng thông số từ Tab 2), Ban đêm, Ngoài phố, FPS* | Không dùng cảm biến GPS/Camera để tự đoán ngữ cảnh |
| Trình phát **nhạc mẫu `res/raw/` (6 track WAV mẫu)** + thanh tua (Seekbar) + **Chọn nhạc MP3/M4A/FLAC/WAV từ máy** giải mã PCM thuần qua `LocalPcmPlayer` (`MediaExtractor` + `MediaCodec` + `AudioTrack`) tránh lỗi Audio Offload max volume | Không tích hợp API nghe nhạc trực tuyến của Spotify/Zing MP3 |
| Bảng EQ 2 chế độ hiển thị: **Cơ bản (3 cần ngang)** và **Nâng cao (5 fader dọc `60 / 230 / 910 / 3.6k / 14k Hz` + `BassBoost` + `Virtualizer`)** | Không mở rộng 10–31 band ở giao diện hiện tại (giữ kiến trúc 5-band gọn nhẹ) |
| Công tắc **Âm gốc (`ORIGINAL`) ↔ `AUTO-EQ`** + **Visualizer** (xin quyền `RECORD_AUDIO` an toàn) + **Pipeline `EqForegroundService` luôn sống (`Session 0` + `AudioPlaybackCallback` + `OPEN_AUDIO_EFFECT_CONTROL_SESSION`) + Thanh thông báo chỉnh nhanh 4 môi trường** | Không yêu cầu root máy |
| **Trắc nghiệm Đo gu A/B 10 bước (`-12..+12 dB`)** (*Sub-Bass → Mid-Bass → Warmth → Vocal → Clarity → Sibilance → Air → Soundstage → V-Shape → Tilt*) | — |
| **Trợ lý AI chỉnh EQ** (`GeminiEqClient` dùng `gemini-helium` + chuỗi fallback JSON có cấu trúc & bộ từ khóa Offline dự phòng, kèm 4 chip gợi ý ngữ cảnh VI/EN) | Không tự huấn luyện model Deep Learning riêng |
| Lưu Preset gom thành **Folder theo từng tai nghe**, **nhớ & khôi phục preset đang áp dụng (`applied_preset_id`)**, dùng **1 mã đồng bộ duy nhất `SND-XXXXXXXX`** tính tất định theo `ANDROID_ID` và tự kết nối ngầm Cloud, **nhập/gộp bộ preset từ `Sync Code` hoặc `Share Code` 6 ký tự** qua Firestore mà không ghi đè mã cá nhân | Không làm thanh toán hay quảng cáo |

---

## 2. Quy chuẩn Giao diện (Design System — Soft Stone Studio)

- **Kích thước Frame tham chiếu:** `360 x 800 px`, khóa hướng màn hình dọc (`portrait`).
- **Ngôn ngữ thiết kế:** **Soft Stone Studio** kết hợp **Hero Showcase + Asymmetric Wave Finder Sheet (Tab 1)** và **Thẻ nổi viền mảnh `1dp` không bóng cắt cạnh (Tab 2 & Tab 3)**:
  - Nhãn **`SOUNDIFF`** (`20sp`) đi kèm hộp **icon sóng âm (`ic_brand_wave`)**, cùng **Adaptive Launcher Icon tối giản (`@mipmap/ic_launcher`)** đồng bộ hệ thống, đặt trên nền Gradient Studio (`#F8F6F2 → #E8E4DB` Light / `#24262E → #0F1015` Dark) phủ **10 lớp đường sóng sin (`TopoBgView`, `18s/chu kỳ`)**.
  - **Ràng buộc Font 100% thống nhất theo app (`SoundiffViewInflater` + `SoundiffFonts`):** Toàn bộ chữ, tiêu đề, nút, nhãn và số `dB` đều dùng họ **`Space Grotesk`** nhúng offline (`space_grotesk_medium.ttf`, `space_grotesk_semibold.ttf`, `space_grotesk_bold.ttf`), tự chặn ROM OEM (MIUI/HyperOS, ColorOS, OneUI) ghi đè font hệ thống và tắt tô đậm giả (`isFakeBoldText = false`).
  - **Wave Cap `34dp` & Host Modal thống nhất:** Finder Sheet Tab 1 (`bg_wave_cap.xml`) và mọi modal qua `WaveBottomSheetHelper` (`bg_wave_cap_card.xml`) đều gắn trực tiếp trong tầng overlay của `MainActivity` (`globalSheetHost` / `globalModalHost`), bật **`RenderEffect.createBlurEffect(18f, 18f, CLAMP)`** (API 31+, dim fallback `< 31`) cho `mainContentShell`, và **tự đẩy riêng các modal ngắn có ô nhập (`DialogSaveSync`, `DialogSyncCode`) lên trên bàn phím** trong khi giữ cố định nền chính và `AI & Preset`.
  - **Thông báo nổi kiểu HTML (`StudioToast`):** Thay `Toast` mặc định của hệ thống bằng pill nổi căn giữa đỉnh màn hình (`studioToastView` ở `MainActivity`, tự ẩn sau **`1.5s`**).
  - **Đảo điều hướng & Chuyển Tab mượt:** `BottomNav` dạng kính mờ (`54dp`, `navActivePill` trượt bằng `StudioMotion.SPRING`), lưu/khôi phục `KEY_SELECTED_TAB` tránh lệch icon Tab 1 khi đổi Theme ở Tab 2/3, chuyển tab `ViewPager2` bằng hiệu ứng **Cross-Dissolve + Micro-Lift** (`0.25 → 1.0`, nhích `10dp`, scale `0.985 → 1.0`, `210ms`), và khóa phím cứng vào `AudioManager.STREAM_MUSIC`.
- **Bảng màu & Sắc độ Nâu / Đồng trầm (Light & Dark):**
  - **Light Mode:** Nền kem đá ấm `#F8F6F2 → #E8E4DB`, thẻ `#FFFFFF`, chữ `#34322F`, điểm nhấn Đồng Bronze `#A77962`; Tab 3 nhấn bổ sung tông nâu đất `#956750` (`studio_tab3_warm_accent`) + nền kính nâu nhạt `#18A77962`.
  - **Dark Mode:** Nền than slate `#24262E → #0F1015`, thẻ `#1F222A`, chữ `#F4F2ED`, điểm nhấn Matte Copper-Bronze `#B8866C`; Tab 3 dùng sắc đồng nâu trầm đi cùng theme (`#C49277`, nền `#22B8866C`, viền `#4DB8866C`, gradient `#9C6E58 → #7C5442`) dịu mắt, không bị cam gắt.
- **Đa ngôn ngữ (Tiếng Việt / English):** Top Bar bên phải có 2 nút vuông bo góc `36×36dp` (`12dp` radius) đồng nhất kích thước cho **Đổi ngôn ngữ `VI/EN`** (`AppCompatDelegate.setApplicationLocales`) và **Đổi Theme Sáng/Tối**.

---

## 3. Đặc tả Chi tiết 8 Trạng thái Màn hình & Luồng Hoạt động

### Màn hình 1 & 2 — Tab 1: Hero Tai nghe Chính + Ngăn kéo Tìm 6.033 Tai nghe (`fragment_device.xml`)
1. **Tầng Hero Showcase (cố định tọa độ):**
   - Header trái hiển thị chấm trạng thái + dòng `ĐÃ KẾT NỐI · AUTO-EQ` (hoặc `CHƯA KẾT NỐI` / `ORIGINAL`), tên tai nghe nổi bật (`32sp` `Space Grotesk` Bold, `maxLines="2"`, `autoSize` `20–32sp`); bên phải là **công tắc Master EQ** đồng bộ Tab 2 & `EqForegroundService`.
   - Khi đang phát ra loa ngoài, badge **`tab1_speaker_warn` viền mảnh `1dp` nổi thoáng phía trên vùng trung tâm ảnh (`tab1_photo_section`)** thay vì chèn vào header, nhờ vậy ảnh tai nghe và công tắc EQ giữ nguyên vị trí không bị xô lệch khi cắm/rút tai nghe.
   - Trung tâm là ảnh PNG tách nền trong suốt theo loại tai nghe và chế độ Sáng/Tối (`hp_iem`, `hp_tws`, `hp_overear`) nổi trên 2 vòng sóng đồng tâm; khi đổi tai nghe, **`HeroRevealImageView`** chạy hiệu ứng **nền đen trắng mờ rồi tô màu gốc dần từ dưới lên (`560ms`)**.
   - Bên dưới là cụm **4 nút Môi trường nghe** (*Tùy chỉnh, Ban đêm, Ngoài phố, FPS*) viền `1dp` gọn gàng kèm phản hồi nảy nhẹ khi chuyển đổi; khi tắt EQ sẽ mờ & khóa thao tác.
2. **Tầng Wave Finder Sheet (vuốt & thu gọn đồng bộ 1:1):**
   - Thu gọn thành thanh `tab1_drawer_peek` (*Tìm & đổi tai nghe khác (6.033 mẫu)*) ngay phía trên Global Mini-Player.
   - Dùng **`FinderPeekLayout` + `FinderSheetLayout` (`FinderDragContainers`)** xử lý chạm/kéo trực tiếp: vuốt lên từ mọi điểm trên `tab1_drawer_peek` để mở `1:1`, và kéo xuống từ wave cap, header, thanh tìm kiếm, hàng lọc hoặc khi `RecyclerView` cuộn lên chạm đỉnh (re-anchor mượt không nhảy khung hình) để thu gọn khớp pixel về thanh peek ban đầu (`computeExactPeekShiftPx`), đồng thời mờ/hiện dần `globalMiniPlayer` theo tay kéo.
   - Vùng danh sách `tab1_list_container` tự căn `bottomMargin` theo chiều cao `bottomNav` thực tế (`observeDockHeight`) để không bao giờ bị đảo điều hướng che/đè khi cuộn.

### Màn hình 3 & 3b — Tab 2: Bộ xử lý EQ Trực quan Cơ bản & Nâng cao (`fragment_eq.xml`)
1. **Header & 2 Nút Công cụ:** Header đồng bộ trạng thái & công tắc EQ Master; bên dưới là nút **`Đo gu A/B`** và **`AI & Preset`** viền `1dp` sắc nét.
2. **Card EQ Trung tâm (`tab2_eq_card`):**
   - **Đồ thị `EqCurveView`:** Vẽ đường cong Bezier 5 điểm mượt (`200ms` morph animation khi đổi chế độ/preset), đường tham chiếu `0 dB` nét đứt, nhịp thở nhẹ theo `Visualizer`.
   - **Readout & Pill `Cơ bản | Nâng cao` (`28dp`):** Hiển thị chỉ số `dB` lớn (`Space Grotesk` `34sp` `tnum`) và pill chuyển chế độ dẹt gọn không bị cắt chữ.
   - **Chế độ Cơ bản:** 3 thẻ thanh trượt ngang (`Âm trầm 60–250Hz`, `Âm trung 500Hz–2k`, `Âm cao 4–8kHz`) đặt trong khung `minHeight="272dp"` cân bằng chiều cao với chế độ Nâng cao.
   - **Chế độ Nâng cao:** 5 thanh **`VerticalFaderSeekBar` (`60 / 230 / 910 / 3.6k / 14k Hz`)** vẽ & cảm ứng dọc `1:1` + thanh **`Tăng âm trầm` (`Bass Boost`)** & **`Âm thanh vòm` (`Virtualizer`)**. *(Nút `Chống rè` `tab2_btn_auto_neg` đã được ẩn `gone` khỏi giao diện theo quyết định chốt UX.)*
   - **Lớp khóa Môi trường tự động:** Khi bật `Ban đêm / Ngoài phố / FPS`, toàn bộ cụm `tab2_eq_body` (từ đồ thị đến các dải thanh trượt) được làm mờ blur (`RenderEffect` `16f` trên API 31+) phía sau thẻ thông báo cho phép bấm chuyển nhanh về `Tùy chỉnh`.

### Màn hình 4 — Trắc nghiệm Đo gu A/B 10 bước (`activity_sound_test.xml`)
- Thanh tiến độ 10 bước (`1/10 → 10/10`: *Sub-Bass, Mid-Bass, Warmth, Vocal, Clarity, Sibilance, Air, Soundstage, V-Shape, Tilt*), trình phát độc lập **`SoundTestAudioPlayer`** (tự bypass `Session 0` khi mở màn hình để tránh EQ kép), 2 thẻ **A / B** căn giữa dọc, tinh chỉnh **`-12.0 .. +12.0 dB`** theo bước `±1.0 dB`, áp dụng xong ghi đè sạch vào `EqStateHolder`.

### Màn hình 5 — Popup `AI & Preset` (`dialog_ai_preset.xml`)
- Hiển thị gọn trực quan trên Wave Modal Bottom Sheet:
  - Ngữ cảnh hiện tại (`tai nghe · môi trường`) + ô nhập mô tả + nút Gửi (`clearFocus` & giữ cố định không đẩy nền).
  - **4 chip gợi ý động (`AiPromptContext`)** theo loại tai nghe và môi trường nghe (VI/EN).
  - Dải **Preset nền cuộn ngang gọn** (`item_ai_preset.xml`) + thẻ **Preset phù hợp** kèm badge `Gemini AI` / `Offline` + **bảng so sánh 5 dải ngang (`60 / 230 / 910 / 3.6k / 14k`)** đối chiếu đúng mốc `baselineGainsDb` (khớp dấu `+/-` với lời giải thích).
  - **Gemini API:** Chạy `gemini-helium` (`thinkingLevel = "minimal"`) → `gemini-4-helium` → `gemini-flash-lite-latest` → `gemini-3.5-flash-lite` với JSON Schema chuẩn, đọc key từ Firestore `appConfig/ai` (fallback `BuildConfig`) và tự Fallback từ khóa Offline khi mất mạng.

### Màn hình 6 & 7 — Tab 3: Kho lưu & Đồng bộ Cloud (`fragment_presets.xml`) + Dialogs
- **Header Sync (`SND-XXXXXXXX`):** Dot trạng thái Cloud, mã đồng bộ duy nhất tính tất định theo `ANDROID_ID` (đã loại bỏ chữ thừa *Mã đồng bộ không cần tài khoản*, tự ẩn dòng status khi ổn định và âm thầm kết nối ngầm khi có mạng), nút **Copy**, **Đổi mã** (`dialog_sync_code.xml`), pill **Kho của tôi**. Tự ẩn bàn phím & dọn focus trước/sau khi mở modal để không bao giờ kẹt bàn phím hay đè blur.
- **Ô nhập mã & Nút `Tải về`:** Nhập **`Share Code` 6 ký tự** hoặc **`Sync Code` máy khác** để tải & gộp thêm các preset mới (`mergeImportedPresets`) vào kho cục bộ hiện có mà **không thay đổi `syncCode` của máy**.
- **Nhớ Preset đang chọn:** `PresetStore` lưu bền `applied_preset_id`, `SavedPreset.matches()` so sánh với dung sai `0.05f` (tránh lệch `-0.0f` với `+0.0f`), tự khôi phục & mở đúng folder khi quay lại Tab 3 hoặc mở lại app.
- **Lưu & Chia sẻ (`dialog_save_sync.xml`, `dialog_share_code.xml`):** Tạo preset cục bộ hoặc lên Firestore kèm mã chia sẻ 6 ký tự; `DialogShareCode` giữ duy nhất 1 CTA Copy mã gọn gàng ở đáy.

### Màn hình 8 — Player Drawer dùng chung (`PlayerDrawerBottomSheet.kt`) & Notification 4 môi trường
- Mở từ `globalMiniPlayer` trên cả 3 tab: liệt kê 6 track mẫu WAV `res/raw/` và nút chọn file nhạc máy (`LocalPcmPlayer` giải mã PCM), thiết kế gọn sạch (đã bỏ dòng trạng thái ứng dụng ngoài dư thừa).
- **`EqForegroundService` & Thanh thông báo (`notification_context_bar.xml`):** Luôn giữ sống khi EQ bật, tích hợp 4 nút **Tùy chỉnh · Ban đêm · Ngoài phố · FPS** + **Tắt EQ** đồng bộ 2 chiều ngay trên thanh thông báo hệ thống.

---

## 4. Kiến trúc Công nghệ & Kiểm thử

- **UI Layer:** Kotlin, Android SDK, XML + ViewBinding, `ViewPager2`, `RecyclerView` (`DiffUtil`), Custom Views (`TopoBgView`, `MiniWaveView`, `EqCurveView`, `VerticalFaderSeekBar`, `HeroRevealImageView`, `FinderDragContainers`), `SoundiffViewInflater` + `SoundiffFonts` (`Space Grotesk`), Adaptive Launcher Icon (`@mipmap/ic_launcher`).
- **Audio DSP Layer:** `MediaPlayer` (WAV mẫu) + `LocalPcmPlayer` (`MediaExtractor` + `MediaCodec` + `AudioTrack` PCM tránh Offload max volume cho nhạc máy) + `DspSessionEffects` (`DynamicsProcessing` 5-band Post-EQ + `0 dB` trung tính / `-4 dB` Ban đêm + Limiter `-0.5 dB / 4:1` trên API 28+, fallback `Equalizer` API 26–27) + `BassBoost` + `Virtualizer` + `Visualizer` + `EqForegroundService` (`Session 0`, `AudioPlaybackCallback` & `OPEN_AUDIO_EFFECT_CONTROL_SESSION`).
- **Cloud & Storage:** Firebase Cloud Firestore, Firebase Anonymous Auth, `SharedPreferences` + JSON (`Gson`).
- **AI Advisor:** Gemini REST API (`gemini-helium` Structured JSON) + Rule-based Keyword Fallback offline.
- **Kiểm thử tự động:** **13 suite / 68 unit tests** (`EqStateSyncTest`, `DspSessionEffectsTest`, `HeadphoneCatalogTest`, `DeviceUiContractsTest`, `Tab2UiContractsTest`, `Tab3UiContractsTest`, `SoundTestCalculatorTest`, `AiEqAdvisorTest`, `GeminiEqClientTest`, `AiPresetDialogTest`, `CloudPresetTest`, `PresetCodecTest`, ...).
