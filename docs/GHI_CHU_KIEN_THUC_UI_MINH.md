# Sổ Tay Kiến Thức Giao Diện, Kiến Trúc Khung & Tab 1 — Minh (TV1)

Tài liệu này tóm tắt **toàn bộ kiến thức kỹ thuật phía sau phần code của Minh** (`MainActivity.kt`, `ui/common/`, `ui/device/`, `HeadphoneRepository.kt`, `AiPromptContext.kt`, hệ thống Theme/Font/Song ngữ/Adaptive Logo) bằng ngôn ngữ dễ hiểu để đọc thông suốt và trả lời tự tin 30 giây khi bảo vệ.

---

## 1. Bức tranh toàn cảnh: Vai trò "bộ khung & trải nghiệm gốc" của Minh

Nếu Nam lo lõi DSP (`audio/`) và Long lo Cloud + AI (`presets/`), thì Minh chịu trách nhiệm cho **toàn bộ bộ khung điều hướng, bản sắc thị giác Soft Stone Studio, Adaptive Logo và Tab 1 Thiết bị**:

1. **Khung vỏ toàn app (`MainActivity`):** Chứa nền sóng động `TopoBgView`, thanh trên (`TopBar`: Logo, nút vuông `VI/EN`, nút vuông Sáng/Tối), `ViewPager2` 3 tab, tầng Overlay mờ nền (`globalOverlayDim` + `globalSheetHost` + `globalModalHost`), cụm `BottomDock` (`GlobalMiniPlayer` + Đảo điều hướng trượt `navActivePill`) và thông báo nổi `StudioToast` (`1.5s`).
2. **Hệ thống Theme, Font, Adaptive Logo & Song ngữ:** Khóa cứng 100% chữ & số về bộ font `Space Grotesk` nhúng offline (`SoundiffViewInflater` + `SoundiffFonts`), thiết kế Adaptive Icon `@mipmap/ic_launcher` tối giản đúng vibe studio, hỗ trợ chuyển Sáng/Tối (không lệch icon trên Đảo đáy) và Tiếng Việt/English tức thì.
3. **Tab 1 — Thiết bị (`DeviceFragment`, `FinderDragContainers`, `HeadphoneRepository`, `HeroRevealImageView`):** Nạp bất đồng bộ **6.033 mẫu tai nghe AutoEq**, tên tai nghe nổi bật `32sp` tự căn dòng/co chữ, lọc/sắp xếp mượt, 3 ảnh studio tách nền Light/Dark kèm hiệu ứng tô màu từ dưới lên, 4 môi trường nghe và ngăn kéo `Wave Finder Sheet` vuốt 1:1 hai chiều.

---

## 2. Giải thích chi tiết từng phần Minh phụ trách

### A. Khung [MainActivity.kt](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/java/com/soundiff/app/MainActivity.kt) & [activity_main.xml](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/res/layout/activity_main.xml)
- **Phân tầng Overlay & Blur chuẩn Android 12+ (API 31+):**
  - Toàn bộ TopBar và `ViewPager2` nằm trong `mainContentShell`. Khi mở `Wave Finder Sheet` (Tab 1) hoặc bất kỳ modal nào qua `WaveBottomSheetHelper`, `syncBackdropBlur()` gắn `RenderEffect.createBlurEffect(18f, 18f, Shader.TileMode.CLAMP)` trực tiếp lên `mainContentShell` (Android `< 12` tự hạ về scrim tối dịu).
- **Xử lý bàn phím (IME) thông minh (`setupModalImeClearance`):**
  - `WindowCompat.setDecorFitsSystemWindows(window, false)` kèm `WindowInsetsCompat`: nền chính, Đảo đáy và popup dài (`AI & Preset`) **đứng yên cho bàn phím đè lên** không bị đẩy vỡ khung. Riêng modal ngắn có ô nhập (`Đổi mã đồng bộ`, `Lưu cấu hình`) tự dịch lên vừa mép trên bàn phím.
  - Trước khi mở và lúc đóng modal đều gọi `clearShellFocusAndHideIme()` để không bao giờ kẹt bàn phím hay kẹt màn blur.
- **Chuyển Tab kiểu Cross-Dissolve + Micro-Lift (`setupPager` + `animateIncomingTabTransition`):**
  - Khi bấm Đảo đáy: nhảy thẳng `setCurrentItem(idx, false)`, reset transform các tab anh em (`resetSiblingTabTransforms`), rồi chạy animation **`alpha 0.25 → 1.0`, `translationY +10dp → 0dp`, `scale 0.985 → 1.0`** trong `210ms` (`StudioMotion.EASE_OUT`).
- **Sửa triệt để lỗi icon Tab 1 lệch khi đổi Theme ở Tab 2 / Tab 3:**
  - Đặt mặc định cả 3 nhãn trên Đảo bar (`navDeviceLabel`, `navEqLabel`, `navPresetsLabel`) là `visibility="gone"` trong XML, lưu & khôi phục `KEY_SELECTED_TAB` trước lượt layout đầu tiên, và dùng `post { requestLayout() }` khi `isInLayout` đang chạy để `navDeviceIcon` luôn căn giữa chuẩn 100%.
- **Volume Media & Quyền Thông báo + `StudioToast`:**
  - Gắn `volumeControlStream = AudioManager.STREAM_MUSIC` ngay trong `onCreate()`, xin quyền `POST_NOTIFICATIONS` lần đầu trên Android 13+, `StudioToast` hiển thị `1500ms` (`1.5s`), và `PlayerDrawerBottomSheet` gọn sạch chỉ giữ nhạc mẫu + chọn MP3/WAV máy.

### B. Khóa Font, Adaptive Logo & Chuyển động dùng chung ([SoundiffViewInflater.kt](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/java/com/soundiff/app/ui/common/SoundiffViewInflater.kt), [SoundiffFonts.kt](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/java/com/soundiff/app/ui/common/SoundiffFonts.kt), [StudioToast.kt](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/java/com/soundiff/app/ui/common/StudioToast.kt))
- **Tại sao từng bị lỗi font trên máy ngoài / ROM OEM?**
  - Một số ROM OEM (MIUI/HyperOS, ColorOS, OneUI) tự thay font hệ thống hoặc tô đậm giả (*faux-bold*). `SoundiffViewInflater` (`viewInflaterClass` trong `themes.xml`) chặn mọi `TextView`/`MaterialButton`/`EditText`/`Chip` lúc inflate XML để ép bộ `Space Grotesk` tĩnh trong `res/font/`, tắt `isFakeBoldText = false` và cache `Typeface` bằng `ConcurrentHashMap`.
- **Adaptive Launcher Icon tối giản ([ic_launcher.xml](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml), [ic_launcher_foreground.xml](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/res/drawable/ic_launcher_foreground.xml), [ic_launcher_background.xml](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/res/drawable/ic_launcher_background.xml), [ic_launcher_monochrome.xml](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/res/drawable/ic_launcher_monochrome.xml)):**
  - Bộ vector adaptive hỗ trợ mọi hình dáng icon (tròn, squircle, Material You đơn sắc Android 13+) với nền slate tối + quầng đồng ấm và 5 thanh sóng âm `SOUNDIFF` đồng nhất với logo đầu trang.
- **Tỉ lệ chữ TopBar & Hero ([styles_typography.xml](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/res/values/styles_typography.xml)):** Hạ `Brand` (`SOUNDIFF`) xuống `20sp` để làm nổi bật tên tai nghe `HeroTitle` lên `32sp`.

### C. Tab 1 Thiết bị, Kéo thả 1:1 & Kho 6.033 Tai nghe ([HeadphoneRepository.kt](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/java/com/soundiff/app/data/HeadphoneRepository.kt), [DeviceFragment.kt](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/java/com/soundiff/app/ui/device/DeviceFragment.kt), [FinderDragContainers.kt](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/java/com/soundiff/app/ui/device/FinderDragContainers.kt), [HeroRevealImageView.kt](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/java/com/soundiff/app/ui/device/HeroRevealImageView.kt))
- **Nạp & lọc 6.033 mẫu AutoEq không lag UI (`HeadphoneRepository`):** Đọc `assets/autoeq_headphones.json` trên `Dispatchers.IO`, cache RAM, lọc & sắp xếp trên `Dispatchers.Default` kèm debounce `180ms`.
- **Tên tai nghe tự căn dòng & cảnh báo loa ngoài:**
  - `tab1_tv_headphone_name` hỗ trợ tối đa `2` dòng kèm `autoSize` (`20sp → 32sp`) để tên ngắn to nổi bật, tên dài hiển thị gọn đủ ý.
  - `tab1_speaker_warn` nổi phía trên vùng trung tâm ảnh với viền `1dp` và khoảng thở thoáng, còn trạng thái chưa kết nối hiển thị gọn `CHƯA KẾT NỐI`.
- **Ảnh tai nghe tách nền Light/Dark & Quét màu (`HeroRevealImageView`):** 3 cặp PNG trong suốt `hp_iem`, `hp_tws`, `hp_overear` cho Sáng/Tối kèm hiệu ứng lớp đen trắng mờ tô màu ngược từ dưới lên (`560ms`).
- **Kéo mở & thu gọn `Wave Finder Sheet` mượt 1:1 (`FinderPeekLayout` & `FinderSheetLayout`):**
  - Xử lý trực tiếp `onInterceptTouchEvent` + `onTouchEvent` giúp vuốt lên mở từ bất kỳ đâu trên thanh peek và vuốt xuống đóng từ bất kỳ vùng nào của sheet (wave cap, header, thanh tìm kiếm, hàng filter, hoặc khi `RecyclerView` cuộn lên chạm đỉnh — tự re-anchor điểm chạm để không nhảy khung hình).
  - `computeExactPeekShiftPx()` tính từ đáy `rootContainer` + `finderOverlayHeightPx()` nên khớp pixel ngay từ lần kéo đầu, đồng bộ mờ/hiện dần `globalMiniPlayer` trong `setFinderOverlayProgress()`.

### D. Đóng gói ngữ cảnh AI cho Minh ([AiPromptContext.kt](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/java/com/soundiff/app/data/AiPromptContext.kt))
- Tạo `AiListeningSnapshot` gom tên tai nghe, loại tai nghe, môi trường đang chọn và 5 dải dB hiện tại; sinh 4 chip gợi ý động thích ứng bằng song ngữ VI/EN.

---

## 3. Checklist tự kiểm thử nhanh phần của Minh

1. **Adaptive Logo & Top Bar:** Kiểm tra icon ngoài màn hình chính (tròn/vuông/squircle) sắc nét; vào app kiểm tra `SOUNDIFF` (`20sp`) gọn hơn tên tai nghe (`32sp`, tên dài tự xuống dòng đẹp), chuyển Theme khi đang ở Tab 2 / Tab 3 thì icon Tab 1 vẫn căn giữa chuẩn.
2. **Wave Finder Sheet & Quét màu:** Vuốt lên từ bất kỳ chỗ nào trên thanh peek → mở 1:1; cuộn danh sách xuống rồi vuốt ngược lên chạm đỉnh và kéo tiếp xuống → thu gọn êm khớp đúng thanh peek, mini-player hiện dần theo tay kéo; đổi loại tai nghe xem hiệu ứng tô màu từ dưới lên.
3. **Loa ngoài & Toast:** Rút tai nghe xem pill cảnh báo cân đối không xô ảnh; bấm nút môi trường xem `StudioToast` tự ẩn gọn sau `~1.5s`.

---

## 4. Gợi ý trả lời 30 giây khi giảng viên hỏi bảo vệ

- **"Em làm cách nào để kéo mở/đóng danh sách 6.033 tai nghe mượt mà và không xung đột cuộn với RecyclerView?"**
  → *"Dạ em tách riêng custom `FinderPeekLayout` và `FinderSheetLayout` ghi đè `onInterceptTouchEvent`/`onTouchEvent`: khi người dùng vuốt lên ở thanh peek hoặc vuốt xuống từ header/search/filter thì kéo sheet `1:1`; còn nếu chạm bên trong `RecyclerView`, container chỉ nhường cuộn cho danh sách khi `canScrollVertically(-1)` đúng và tự cập nhật lại điểm neo ngay lúc chạm đỉnh để đóng sheet không bị giật."*
- **"Làm sao giữ font `Space Grotesk` đồng bộ mọi thiết bị và tránh lỗi giao diện khi đổi Theme?"**
  → *"Em cấu hình `SoundiffViewInflater` để ép font tĩnh từ `res/font/` ngay lúc inflate XML (tắt `faux-bold`), đồng thời lưu trạng thái tab đang chọn (`KEY_SELECTED_TAB`) và cập nhật layout trước frame đầu tiên khi `Activity` recreate đổi Dark/Light."*
