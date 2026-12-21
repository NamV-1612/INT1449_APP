# SOUNDIFF — ĐẶC TẢ THIẾT KẾ CHUẨN HÓA UI/UX & ĐỒNG BỘ KỸ THUẬT (`UI_DESIGN_SPEC`)

> **Tài liệu chuẩn hóa chính thức (Single Source of Truth)** dung hòa giữa nguyên mẫu thẩm mỹ **Soft Stone Studio** ([soundiff-interactive.html](../ui-mockup/soundiff-interactive.html)) và toàn bộ kiến trúc/giao diện thực tế hiện tại của ứng dụng Android `com.soundiff.app` (`Kotlin + XML + ViewBinding`, **KHÔNG** dùng Jetpack Compose).
>
> - **Mốc đồng bộ code:** nhánh `main` commit `f93abbf` (đã gộp đủ `feat/ui-minh` `803fab4`, `feat/audio-nam` `a0c2e49`, `feat/cloud-long` `2f96121`).
> - **Mục tiêu Phần I:** Hệ thống thẩm mỹ, triết lý Surface, Color Tokens thực tế, Typography 3 lớp offline và Motion Curves phục vụ báo cáo / thuyết trình bảo vệ.
> - **Mục tiêu Phần II–IV:** Đặc tả chính xác cấu trúc View, kích thước `dp`/`sp`, Wave Cap `34dp`, Global Mini-Player dùng chung 3 tab, `PlayerDrawerBottomSheet`, 15 layout XML và luồng 8 màn hình / popup đã triển khai.
> - **Mục tiêu Phần V:** Đặc tả 3 Profile Ngữ cảnh riêng cho `6.033` tai nghe AutoEq, trạng thái **11 hạng mục đồng bộ đã hoàn tất**, và **Danh sách tồn đọng sau kiểm thử thực tế (Backlog)** để nhóm xử lý tiếp ở lượt sửa kế tiếp.

---

## PHẦN I — TỔNG QUAN HỆ THỐNG THIẾT KẾ (SOFT STONE STUDIO)

### 1.1 Triết lý thẩm mỹ & Phân tầng bề mặt (Surface Elevation Hierarchy)
SOUNDIFF được thiết kế theo phong cách **Soft Stone Studio** (tông đá ấm dịu vào ban ngày, đồng ánh kim / than đậm vào ban đêm), tách bạch 4 lớp chiều sâu rõ ràng từ sau ra trước:

1. **Lớp 0 — Studio Gradient Canvas + Nền Sóng Địa Hình Động (`TopoBgView`):**
   - Toàn bộ màn hình dùng gradient chéo `172°` (`bg_studio_gradient.xml`) dịu mắt thay vì nền trắng/đen gắt.
   - Bên trên gradient là [TopoBgView.kt](../android/app/src/main/java/com/soundiff/app/ui/common/TopoBgView.kt): **10 lớp đường sóng sin** (8 nét liền + 2 nét đứt) có `LinearGradient` mờ 2 mép (edge alpha `0.35f`), chuyển động ngang chậm liên tục (`18s/chu kỳ`, `LinearInterpolator`), không chặn thao tác chạm (`isClickable = false`, `isFocusable = false`).
2. **Lớp 1 — Open Studio Showcase & Cards (`studio_card` / `studio_card_soft`):**
   - Các phần tiêu đề chính (`Tab 1 Hero`, `Tab 3 Sync Header`, `Đo gu A/B`) đặt trực tiếp trên Canvas để giữ độ thoáng; các cụm điều khiển tập trung (`Card EQ`, `Thẻ Preset`, `Thẻ A/B`) dùng thẻ bo góc `20–22dp` kèm viền mỏng `1dp` (`studio_sheet_stroke`) và bóng mềm.
3. **Lớp 2 — Wave-Capped Bottom Sheets & Popups (`Wave Cap 34dp`):**
   - Toàn bộ bảng kéo từ dưới lên (`Kho tai nghe Tab 1`, `Player Drawer`) và popup (`AI & Preset`, `Lưu & Đồng bộ`, `Đổi mã Sync`, `Xác nhận Xóa / Chia sẻ`) đều neo đáy màn hình và đội trên đỉnh một **mũ sóng sin bất đối xứng cao `34dp`** tạo nhận diện đồng nhất.
   - **Khác biệt hiện trạng giữa 2 loại Sheet:**
     - `tab1_finder_sheet` gắn vào `globalSheetHost` của `MainActivity` nên có **Scrim + `RenderEffect.createBlurEffect(18f, 18f, CLAMP)`** (API 31+) phủ lên `mainContentShell` (trùm luôn cả `topBar`).
     - Các modal dùng `WaveBottomSheetHelper.createDialog()` (`PlayerDrawerBottomSheet`, `AiPresetDialog`, dialog Tab 3) hiện mở bằng `BottomSheetDialog` riêng với `backgroundDimAmount = 0.28`, **chưa hook `applyBackdropBlur()` của `MainActivity`** (đã ghi nhận tại Mục 5.3).
4. **Lớp 3 — Global Bottom Dock (`globalMiniPlayer` + `bottomNav`):**
   - Cụm phát nhạc thu gọn và Đảo điều hướng nổi `54dp` bo tròn hoàn toàn (`999dp`) nổi cố định phía trên đáy màn hình, dùng chung xuyên suốt cả 3 tab.

---

### 1.2 Bảng Mã Màu Chuẩn (Đối chiếu HTML Demo ↔ Android `colors.xml`)
Đối chiếu trực tiếp từ biến CSS trong [soundiff-interactive.html](../ui-mockup/soundiff-interactive.html) sang [values/colors.xml](../android/app/src/main/res/values/colors.xml) và [values-night/colors.xml](../android/app/src/main/res/values-night/colors.xml):

| Token Android (`@color/...`) | CSS Var (HTML Demo) | Light Mode (`values/colors.xml`) | Dark Mode (`values-night/colors.xml`) | Vai trò sử dụng |
|---|---|---|---|---|
| `studio_bg_top` | `--bg-grad` (0%) | `#F8F6F2` | `#24262E` | Đỉnh Gradient Canvas & Status Bar |
| `studio_bg_mid` | `--bg-grad` (56%) | `#EFECE5` | `#17191F` | Giữa Gradient Canvas |
| `studio_bg_bottom` | `--bg-grad` (100%) | `#E8E4DB` | `#0F1015` | Đáy Gradient Canvas & Navigation Bar |
| `studio_sheet_bg` | `--sheet-bg` | `#FFFFFF` | `#1A1C23` | Nền Wave Sheet Kho tai nghe Tab 1 |
| `studio_sheet_stroke` | `--sheet-stroke` | `#143A3631` (`8% #3A3631`) | `#1CFFFFFF` (`11% #FFFFFF`) | Viền card & đường kẻ đỉnh Wave Cap |
| `studio_card` | `--card` / `--card-solid` | `#FFFFFF` | `#1F222A` | Thẻ nội dung, EQ Card, nền Modal Sheet |
| `studio_card_soft` | `--card-soft` | `#F2EFE9` | `#272B35` | Ô nhập liệu, nút phụ, khung đồ thị |
| `studio_text` | `--text` | `#34322F` | `#F4F2ED` | Chữ tiêu đề & nội dung chính |
| `studio_text_muted` | `--text-muted` | `#74706A` | `#A2A5AE` | Chữ phụ, nhãn tần số, gợi ý |
| `studio_accent` | `--accent` | `#A77962` | `#B8866C` | Đồng nhấn: thumb, đường cong EQ, số dB |
| `studio_accent_dark` | (nhấn đậm) | `#8E634D` | `#9E6E57` | Viền/trạng thái nhấn đậm |
| `studio_accent_soft` | `--accent-soft` | `#24A77962` (`14%`) | `#2EB8866C` (`18%`) | Fill dưới đường cong EQ, chip/nút AI tint |
| `studio_sel_start` / `end` | `--sel-bg` (`135°`) | `#BA886F` → `#9E6E57` | `#9C6E58` → `#7C5442` | Gradient Bronze cho card đang chọn |
| `studio_sel_border` | `--sel-border` | `#8CFFF4EA` (`55%`) | `#5CE2C0A8` (`36%`) | Viền sáng quanh card đang chọn |
| `studio_sel_muted` | `--sel-muted` | `#DBFFFFFF` (`86%`) | `#E0FFFFFF` (`88%`) | Chữ phụ trên card đang chọn |
| `studio_slate` | `--btn-slate` | `#4A4E57` | `#393E4A` | Nút CTA chính (`Lưu`, `Xóa` xác nhận) |
| `studio_track` | `--track` | `#DDD9CF` | `#373B46` | Rãnh thanh trượt & thanh tiến trình chưa qua |
| `studio_hairline` | `--hairline` | `#143A3631` (`8%`) | `#1AFFFFFF` (`10%`) | Đường chia mảnh trong danh sách |
| `studio_island_bg` | `--island-bg` | `#29605B54` (`16%`) | `#B82A2C32` (`72%`) | Nền Đảo đáy nổi |
| `studio_island_border` | `--island-border` | `#143A3631` (`8%`) | `#24FFFFFF` (`14%`) | Viền mảnh quanh Đảo đáy nổi |
| `studio_island_active_pill` | `--island-active-pill` | `#A77962` | `#4DB8866C` (`30%`) | Pill trượt của tab đang chọn trên Đảo đáy |
| `studio_island_active_fg` | `--island-active-icon` | `#FFFFFF` | `#F2DEC8` | Icon & chữ trên pill tab đang chọn |
| `studio_island_muted` | `--island-muted` | `#58544E` | `#A9ADB8` | Icon tab chưa chọn trên Đảo đáy |
| `studio_pill_active_bg` | `--pill-active-bg` | `#58554F` | `#B07E64` | Pill bộ lọc / chế độ đang chọn |
| `studio_ctx_bg` / `border` | `--ctx-bg` / `--ctx-border` | `#143A3631` / `#143A3631` | `#14FFFFFF` / `#21FFFFFF` | Nền & viền ô Môi trường nghe chưa chọn |
| `studio_topo_stroke` | `--topo-stroke` | `#30423E38` (`~19%`) | `#33D6BAA0` (`~20%`) | Nét sóng `TopoBgView` (đã nâng độ rõ) |
| `studio_glow_center` | `--hero-glow` | `#2EA77962` | `#38B8866C` | Quầng sáng tâm ảnh tai nghe Hero Tab 1 |
| `studio_ring_inner` / `outer` | (Hero rings) | `#3DA77962` / `#29A77962` | `#47B8866C` / `#30B8866C` | 2 vòng sóng đồng tâm quanh ảnh Tab 1 |
| `studio_switch_off_bg` | (Switch off) | `#263A3631` | `#1CFFFFFF` | Nền công tắc EQ khi tắt |
| `studio_scrim` | `.overlay-dim` | `#26181614` (`15%`) | `#570A0B0E` (`34%`) | Màn phủ sau Finder Sheet Tab 1 |
| `studio_dot_green` / `warn` | `--ok` / `--warn` | `#4E9A68` / `#D67D4B` | `#5CB87B` / `#E58C5A` | Chấm trạng thái kết nối & cảnh báo loa ngoài |

---

### 1.3 Hệ thống Kiểu Chữ 3 Lớp Offline (Typography System)
Toàn bộ 3 họ font tĩnh `.ttf` và font-family XML đã được nhúng offline trong `android/app/src/main/res/font/`:

#### A. File font đang có trong `res/font/`
1. **`Space Grotesk`** (`space_grotesk.xml`): `space_grotesk_medium.ttf` (400/500), `space_grotesk_semibold.ttf` (600), `space_grotesk_bold.ttf` (700)
   - *Vai trò:* Nhãn thương hiệu `SOUNDIFF`, tên tai nghe Hero Tab 1, mã Sync lớn Tab 3, tiêu đề màn hình/sheet, chỉ số `dB` lớn (`tnum`).
2. **`Inter`** (`inter.xml`): `inter_regular.ttf` (400), `inter_medium.ttf` (500), `inter_semibold.ttf` (600), `inter_bold.ttf` (700)
   - *Vai trò:* Font mặc định của `Theme.Soundiff` và `Theme.Soundiff.WaveBottomSheet` (`android:fontFamily="@font/inter"`). Dùng cho nút bấm, nhãn thanh trượt, mô tả preset, lời giải thích AI, thẻ tai nghe, ô nhập liệu.
3. **`JetBrains Mono`** (`jetbrains_mono.xml`): `jetbrains_mono_medium.ttf` (500), `jetbrains_mono_semibold.ttf` (600), `jetbrains_mono_bold.ttf` (700)
   - *Vai trò:* Nhãn trạng thái, nút `VI/EN`, tên dải tần (`60Hz · 230Hz · 910Hz · 3.6kHz · 14kHz`), giá trị dB nhỏ, timestamp `00:00`, bảng so sánh `Trước / Sau / Chênh lệch`, badge `Online/Offline`.

#### B. Bảng quy chuẩn `TextAppearance.Soundiff.*` thực tế ([styles_typography.xml](../android/app/src/main/res/values/styles_typography.xml))

| Style Name | Font thực tế | Size (`sp`) | Letter Spacing | `fontFeatureSettings` | Vị trí áp dụng |
|---|---|---|---|---|---|
| `TextAppearance.Soundiff.Brand` | `@font/space_grotesk_bold` *(+ `bold` — xem Mục 5.3)* | `23sp` *(HTML: `24px`)* | `0.10` | — | Chữ `SOUNDIFF` trên Top Bar |
| `TextAppearance.Soundiff.HeroTitle` | `@font/space_grotesk_bold` | `25sp` | `-0.025` | — | Tên tai nghe chính Tab 1 |
| `TextAppearance.Soundiff.Subhead` | `@font/space_grotesk_bold` | `22sp` | `-0.02` | — | Tên tai nghe ở Tab 2, mã Sync Tab 3 |
| `TextAppearance.Soundiff.SheetTitle` | `@font/space_grotesk_bold` | `17.5sp` | `-0.02` | — | Tiêu đề Sheet Kho tai nghe, AI Preset, Player Drawer, Đo A/B |
| `TextAppearance.Soundiff.BigNumber` | `@font/space_grotesk_bold` | `30sp` | `-0.03` | `tnum` | Số dB lớn Tab 2 & Đo A/B |
| `TextAppearance.Soundiff.MonoBadge` | `@font/jetbrains_mono_bold` | `10.5sp` | `0.05` | `tnum` | Status pill, `MÔI TRƯỜNG NGHE`, `VI/EN` (`12sp`), badge drawer |
| `TextAppearance.Soundiff.MonoValue` | `@font/jetbrains_mono_bold` | `11sp` | — | `tnum` | Chip dB, cột Trước/Sau/Chênh lệch, thời gian `00:00` (`9.5sp`) |

> **Lưu ý kiểm thử về faux-bold:** Các style trong `styles_typography.xml` hiện khai báo **đồng thời** `@font/..._bold` và `<item name="android:textStyle">bold</item>`. Trên Android, việc đặt thêm `textStyle="bold"` lên file font vốn đã là Bold có thể kích hoạt tô đậm giả (*faux-bold*), làm chữ `SOUNDIFF` trông dày/hơi khác so với bản web (`Space Grotesk 700` trong HTML demo). Nên bỏ `android:textStyle="bold"` khi trỏ trực tiếp tới file `_bold.ttf` (ghi nhận tại Mục 5.3).

---

### 1.4 Hệ thống Hình khối, Đổ bóng & Chuyển động
- **Bo góc (Corner Radii):**
  - Card chính: `20–22dp`.
  - Wave Cap mọi Sheet/Modal: cao `34dp` (nối liền với thân bằng `topMargin = -1dp`).
  - Card mềm bên trong (`card-soft`), nút CTA lớn: `14–16dp`.
  - Ô tìm kiếm, ô nhập text, nút phụ vuông (`32–40dp`): `11–12dp`.
  - Pill, chip lọc, Segmented Pill, Đảo đáy nổi (`bottomNav`): `999dp`; Global Mini-Player Pill: `15dp`.
- **Đường cong chuyển động (Motion Curves) thực tế:**
  - *Sliding Active Pill (`bottomNav`):* `OvershootInterpolator(0.85f)`, `240ms`, trượt theo tọa độ thực tế `targetTab.container.left`.
  - *Nhãn Tab đang chọn:* `alpha (0 → 1)` + `scale (0.86 → 1)`, `AccelerateDecelerateInterpolator`, `200ms`.
  - *Nền sóng `TopoBgView`:* `LinearInterpolator`, chu kỳ `18_000ms` lặp vô hạn.
  - *Ảnh tai nghe Hero & vòng glow:* nổi động nhẹ và nhịp sáng (`ValueAnimator` vô hạn).
  - *Hộp logo `brandWaveBox`:* scale `1.0 → 1.08`, `550ms` khi `isPlaying = true`.

---

## PHẦN II — KHUNG CHUNG TOÀN ỨNG DỤNG (`activity_main.xml` & `MainActivity.kt`)

### 2.1 Cấu trúc phân tầng từ dưới lên (`FrameLayout` Root)
Khớp trực tiếp [activity_main.xml](../android/app/src/main/res/layout/activity_main.xml):

```text
FrameLayout (@+id/rootContainer, background=@drawable/bg_studio_gradient)
├── TopoBgView (@+id/topoBgView)                     — Lớp 10 sóng sin nền động
├── LinearLayout (@+id/mainContentShell)             — Đích nhận RenderEffect Blur khi Finder Sheet mở
│   ├── LinearLayout (@+id/topBar)                   — Logo sóng + SOUNDIFF + nút VI/EN + nút Sáng/Tối
│   └── ViewPager2 (@+id/viewPager, weight=1)        — 3 trang: DeviceFragment / EqFragment / PresetsFragment
├── View (@+id/globalOverlayDim)                     — Scrim toàn màn hình (trùm cả topBar)
├── FrameLayout (@+id/globalSheetHost)               — Host gắn tab1_finder_sheet khi mở rộng
└── LinearLayout (@+id/bottomDock, gravity=bottom)
    ├── LinearLayout (@+id/globalMiniPlayer)         — Global Mini-Player Pill dùng chung cả 3 tab
    └── FrameLayout (@+id/bottomNav, height=54dp)    — Floating Island Nav với navActivePill trượt ngang
```

> **Contract IDs giữ nguyên (`DeviceUiContractsTest`):** `topoBgView`, `topBar`, `brandWaveBox`, `tvBrand`, `btnLang`, `btnTheme`, `viewPager`, `bottomNav`, `navDeviceItem`, `navEqItem`, `navPresetsItem`.

### 2.2 Top Bar (`topBar`)
- `paddingHorizontal = 20dp`, `paddingTop = 12dp`, `paddingBottom = 8dp`.
- Trái: Hộp vuông `32×32dp` (`brandWaveBox`) chứa icon `ic_brand_wave` (`18dp`) + chữ `SOUNDIFF` (`TextAppearance.Soundiff.Brand`, `marginStart = 10dp`).
- Phải: Pill `VI / EN` (`minWidth = 42dp`, `height = 36dp`, `TextAppearance.Soundiff.MonoBadge`, `12sp`) + nút tròn Theme `36×36dp` (`ic_moon` / `ic_sun`).

### 2.3 Global Mini-Player Pill (`globalMiniPlayer` — Dùng chung cả 3 Tab)
Đã chuyển khỏi lòng `fragment_eq.xml` ra `bottomDock` của `activity_main.xml`:

- **Trên Tab 2 & Tab 3:** nền `bg_mini_player_pill`, `elevation = 4dp`, `globalMiniArtBox` & `globalMiniExpandBtn` dùng `bg_search_box`.
- **Trên Tab 1 (Sheet đóng):** tự chuyển sang nền `bg_mini_player_on_sheet`, `elevation = 0f`, box icon dùng `bg_top_circle` để hòa vào nền Peek Sheet.
- **Trên Tab 1 (Sheet danh sách mở):** tự ẩn (`View.GONE`) để nhường toàn bộ chiều cao cho danh sách 6.033 tai nghe.
- **Hàng trên:** box icon nốt nhạc `30×30dp`, tiêu đề bài đang phát (`maxLines = 1`, `ellipsize = end`), nút mở ngăn kéo `globalMiniExpandBtn` (`32×32dp`, `ic_chevron_up`), nút Play/Pause `globalMiniPlayBtn` (`32×32dp`, nền `bg_accent_square`). Chạm vào box icon / tiêu đề / chevron đều mở `PlayerDrawerBottomSheet`.
- **Hàng dưới (`globalMiniSeekRow`):** `globalMiniCurTime` (`00:00`) — `SeekBar` (`seekbar_mini_track` / `seekbar_mini_thumb`) — `globalMiniDurTime` (`00:00`), font `MonoValue 9.5sp`.
- **Đồng bộ EQ ứng dụng ngoài:** bật công tắc EQ Master ở Tab 1 hoặc Tab 2 sẽ đồng bộ quản lý `EqForegroundService` (`audioSessionId = 0`) qua `AudioEngine.syncExternalServiceWithMasterEq()` khi nhạc mẫu nội bộ đang dừng.

### 2.4 Floating Island Bottom Navigation (`bottomNav`)
- `height = 54dp`, `marginHorizontal = 20dp`, `marginBottom = 14dp`, `padding = 5dp 6dp`, nền `bg_floating_island`, `elevation = 8dp`.
- Pill nền `navActivePill` (`bg_island_active_pill`) nằm phía dưới 3 tab (`navDeviceItem`, `navEqItem`, `navPresetsItem`, mỗi tab `layout_weight = 1`).
- Không còn dùng `TransitionManager.ChangeBounds()` gây giật chữ; trượt ngang bằng `translationX` (`OvershootInterpolator(0.85f)`, `240ms`), chỉ hiển thị nhãn ở tab đang chọn kèm `alpha` + `scale` (`200ms`).

---

## PHẦN III — COMPONENT DÙNG LẠI: WAVE CAP `34dp` & BOTTOM SHEETS

### 3.1 Hình học Đầu sóng uốn lượn (`bg_wave_cap.xml` & `bg_wave_cap_card.xml`)
- Khớp chính xác `WAVE_CAP_SVG` trong [soundiff-interactive.html](../ui-mockup/soundiff-interactive.html):
  - `viewportWidth = "360"`, `viewportHeight = "34"`, đường cong sin 1 chu kỳ lệch pha (`y(0) = 12.04`, đỉnh trái `y ≈ 3.51`, đáy phải `y ≈ 29.49`).
  - Gồm 2 path: path tô nền xuống `y = 34` và path viền trên `strokeColor = @color/studio_sheet_stroke`, `strokeWidth = "1.2"`.
- 2 biến thể đã có trong `res/drawable/`:
  - `bg_wave_cap.xml`: fill `@color/studio_sheet_bg` (dùng cho **Wave Sheet Kho tai nghe Tab 1**).
  - `bg_wave_cap_card.xml`: fill `@color/studio_card` (dùng cho **toàn bộ Modal / Popup Bottom Sheet** qua `WaveBottomSheetHelper`).

### 3.2 `WaveBottomSheetHelper` ([WaveBottomSheetHelper.kt](../android/app/src/main/java/com/soundiff/app/ui/common/WaveBottomSheetHelper.kt))
- `wrapWithWaveCap()`: đặt `ImageView` cao `34dp` (`scaleType = FIT_XY`) phía trên `FrameLayout` chứa `body` (`topMargin = -1dp`, nền `@color/studio_card`).
- `createDialog(context, body, maxHeightFraction = null)`: tạo `BottomSheetDialog` với style `Theme.Soundiff.WaveBottomSheet` (`windowIsFloating = false`, `adjustResize`, `backgroundDimAmount = 0.28`), ép `STATE_EXPANDED`, `skipCollapsed = true`, nền sheet trong suốt.
- `showConfirmWaveDialog()`: thay thế `AlertDialog` xác nhận bằng Wave Bottom Sheet dùng [dialog_wave_confirm.xml](../android/app/src/main/res/layout/dialog_wave_confirm.xml) (`Hủy` + nút xác nhận `studio_slate` hoặc `studio_accent`).
- **Điểm cần bổ sung (Backlog Mục 5.3):** Hiện `WaveBottomSheetHelper` chưa gọi `applyBackdropBlur(true/false)` trên `MainActivity`, nên nền sau các modal (`AI & Preset`, `Player Drawer`, dialog Tab 3) mới chỉ tối nhẹ (`dim 0.28`), chưa blur giống Tab 1 Finder Sheet.

---

## PHẦN IV — ĐẶC TẢ CHI TIẾT 8 MÀN HÌNH & POPUP

### 4.1 Tab 1 — Tai nghe & Ngữ cảnh ([DeviceFragment.kt](../android/app/src/main/java/com/soundiff/app/ui/device/DeviceFragment.kt) / `fragment_device.xml`)

| Thành phần | Spec giao diện & Token thực tế | ID / Logic |
|---|---|---|
| **1. Header Row** | Trái: dot `7dp` + status `JetBrains Mono` (`ĐÃ KẾT NỐI · AUTO-EQ` / `ORIGINAL`), tên tai nghe `Space Grotesk Bold 25sp`. Phải: `SwitchCompat` EQ Master đồng bộ Tab 2 & dịch vụ EQ ứng dụng ngoài. | `tab1_header_row`, `tab1_status_dot`, `tab1_tv_status`, `tab1_tv_headphone_name`, `tab1_switch_eq` |
| **2. Hero Center Stage** | Co giãn `weight=1`: 2 vòng đồng tâm (`224dp` / `196dp`) + glow (`184dp`) + ảnh tai nghe `162dp` nổi động nhẹ. Pill `Đổi ảnh` ở đáy ảnh; pill `Mặc định` góc trên phải khi dùng ảnh tự chọn. | `tab1_photo_section`, `tab1_iv_photo`, `tab1_btn_pick_photo`, `tab1_btn_reset_photo` |
| **3. Môi trường nghe (4 ô)** | Nhãn `MÔI TRƯỜNG NGHE` (`JetBrains Mono`), 4 ô ngang đều nhau (`Tùy chỉnh`, `Ban đêm`, `Ngoài phố`, `FPS`, `minHeight = 58dp`). Ô chọn dùng Gradient Bronze; tắt EQ sẽ làm mờ & khóa click. | `tab1_profile_row`, `tab1_btn_profile_custom`, `tab1_btn_profile_night`, `tab1_btn_profile_street`, `tab1_btn_profile_fps` |
| **4. Collapsed Peek Sheet** | Neo đáy Tab 1 (`paddingBottom = 152dp` để chừa `globalMiniPlayer` + `bottomNav`): `bg_wave_cap` `34dp` + thanh tìm kiếm giả + nút mở `tab1_btn_open_finder`. | `tab1_drawer_peek`, `tab1_peek_search_box`, `tab1_tv_peek_hint`, `tab1_btn_open_finder` |
| **5. Expanded Finder Sheet** | Gắn vào `MainActivity.globalSheetHost` trên `globalOverlayDim` (**có Blur nền API 31+ phủ cả `topBar`**). Chứa ô Search, nút Sort (`Mặc định / A–Z / Z–A`), 4 chip lọc (`Tất cả / Nhét tai / TWS / Chụp tai`), `RecyclerView` 6.033 mẫu (`item_headphone.xml`, card đang chọn Gradient Bronze + `MiniWaveView`). **Lưu ý chiều cao (Mục 5.3):** `fragment_device.xml` hiện để `match_parent` + `layout_marginTop="48dp"` (~94% màn hình, cao hơn mục tiêu 2/3–3/4). | `tab1_finder_sheet`, `tab1_btn_close_finder`, `tab1_et_search`, `tab1_btn_sort`, `tab1_filter_row`, `tab1_rv_headphones` |

---

### 4.2 Tab 2 — Bộ Chỉnh Âm Thanh EQ ([EqFragment.kt](../android/app/src/main/java/com/soundiff/app/ui/eq/EqFragment.kt) / `fragment_eq.xml`)

| Thành phần | Spec giao diện & Trạng thái hiện tại | ID / Logic |
|---|---|---|
| **1. Studio Header + 2 Nút Công cụ** | Dot + status `JetBrains Mono`, tên tai nghe `Space Grotesk`, công tắc EQ Master đồng bộ Tab 1. Dưới Header là cặp nút `Đo gu A/B` & `AI & Preset`. | `tab2_header_row`, `tab2_switch_master_eq`, `tab2_btn_ab_test`, `tab2_btn_ai_preset` |
| **2. Thẻ EQ Trung tâm (`tab2_eq_card`)** | Monitor đồ thị `EqCurveView` (đường cong mượt 5 điểm + fill `studio_accent_soft` + đường 0dB nét đứt + font `JetBrains Mono`), readout dB lớn (`Space Grotesk` `tnum`) + Segmented Pill `Cơ bản \| Nâng cao`. | `tab2_eq_card`, `tab2_eq_body`, `tab2_curve_view`, `tab2_tv_adjusting_lbl`, `tab2_tv_big_db`, `tab2_btn_basic`, `tab2_btn_pro` |
| **3. Banner Khóa Ngữ cảnh** | Hiện khi đang bật `Ban đêm / Ngoài phố / FPS` (`eqEnabled = true`), khóa slider & cung cấp nút `Chuyển sang Tùy chỉnh`. | `tab2_context_banner`, `tab2_tv_context_banner_title`, `tab2_btn_switch_custom` |
| **4. `Auto Negative EQ (0 dB)` + Thanh trượt** | Nút chuẩn hóa hạ toàn bộ 5 dải đi `maxGain` khi `maxGain > 0` (để đỉnh cao nhất chạm `0.0 dB`, chống clipping). **Cơ bản:** 3 thanh ngang (`60–250Hz`, `500Hz–2k`, `4–8kHz`). **Nâng cao:** 5 cột `VerticalFaderSeekBar` (`match_parent` × `122dp`, vẽ dọc & cảm ứng dọc 1:1) + `Bass Boost` & `Virtualizer` (`0..100%`). *(Lưu ý ripple ngang của `VerticalFaderSeekBar` xem Mục 5.3).* | `tab2_btn_auto_neg`, `tab2_basic_group`, `tab2_pro_group`, `tab2_seek_p60..p14k`, `tab2_seek_bass_boost`, `tab2_seek_virtualizer` |
| **5. Đáy Tab 2 (`paddingBottom = 152dp`)** | **Đã gỡ** `tab2_mini_player_card` khỏi lòng Tab 2 để dùng chung `globalMiniPlayer` ở `MainActivity`. Chỉ còn banner cảnh báo loa ngoài (`tab2_tv_speaker_warning`) ngay dưới thẻ EQ. | `Tab2UiContractsTest` đã cập nhật khớp. |

---

### 4.3 Tab 3 — Kho Lưu & Đồng Bộ ([PresetsFragment.kt](../android/app/src/main/java/com/soundiff/app/ui/presets/PresetsFragment.kt) / `fragment_presets.xml`)

| Thành phần | Spec giao diện & Token | ID / Logic |
|---|---|---|
| **1. Sync Header** | Dot xanh/vàng + nhãn trạng thái `JetBrains Mono`, mã Sync lớn (`NAM-2026`, `Space Grotesk`), nút Copy, Đổi mã (`dialog_sync_code.xml`), về kho riêng, tên tai nghe hiện tại & trạng thái cloud. | `tab3_status_dot`, `tab3_tv_sync_label`, `tab3_tv_sync_code`, `tab3_btn_copy_sync`, `tab3_btn_change_sync`, `tab3_btn_own_vault`, `tab3_tv_current_headphone`, `tab3_tv_status` |
| **2. Nhập mã & Lưu mới** | Ô nhập mã 6 ký tự / mã Sync (`JetBrains Mono`) + nút `Tải về`; nút `Lưu cấu hình hiện tại` (`studio_slate`). | `tab3_edit_code`, `tab3_btn_download`, `tab3_btn_save` |
| **3. Folder & Thẻ Preset** | Nhóm theo tai nghe (`item_preset_folder.xml`), card preset (`item_preset.xml`) hiện badge 3 dải `dB`, nguồn `Cloud / Cục bộ`; thẻ & folder chứa preset đang dùng nổi Gradient Bronze + `MiniWaveView`. `paddingBottom = 152dp` chừa Global Dock. | `PresetFoldersAdapter`, `PresetVaultViewModel`, `CloudPresetRepository` (Anonymous Auth `ownerUid` + `Sync Code` thủ công — chưa có auto-restore theo `ANDROID_ID`). |

---

### 4.4 Player Drawer ([PlayerDrawerBottomSheet.kt](../android/app/src/main/java/com/soundiff/app/ui/common/PlayerDrawerBottomSheet.kt) / `bottom_sheet_player_drawer.xml`)
Mở khi chạm tên bài hoặc nút `Chevron Up` trên `globalMiniPlayer` ở bất kỳ tab nào:
- Wave Modal Bottom Sheet (`Wave Cap 34dp` fill `studio_card`).
- Header: `Trình phát & Nguồn nhạc` (`SheetTitle`) + nút `Thu gọn` (`MonoBadge`).
- Danh sách nhạc mẫu (`item_player_track.xml` bên trong `playerTrackListContainer`), đánh dấu bài đang chọn bằng `bg_accent_square` + `ic_check`.
- Nút `Chọn file nhạc MP3 / WAV từ máy` (`btnPlayerPickLocal`).
- Hàng trạng thái EQ ứng dụng ngoài (`tvPlayerExternalBadge`: `TỰ ĐỘNG BẬT` / `ĐANG CHỜ` / `ĐANG TẮT` đồng bộ theo công tắc EQ Master, không dùng công tắc tách rời thứ hai).

---

### 4.5 Popup AI & Preset ([AiPresetDialog.kt](../android/app/src/main/java/com/soundiff/app/ui/presets/AiPresetDialog.kt) / `dialog_ai_preset.xml`)
- **Wave Modal Bottom Sheet neo đáy** (`WaveBottomSheetHelper.createDialog(..., maxHeightFraction = 0.88f)` — *lưu ý Mục 5.3 về chiều cao & blur*).
- Header: tiêu đề `Gợi ý AI & Preset`, badge nguồn `Gemini AI / Offline`, nút đóng.
- Thanh Ngữ cảnh (`tvAiContextSummary`) + **3 chip Tình trạng phần cứng** (`Nguyên bản (Zin)`, `Mất lưới lọc / Mod`, `Eartips Foam`) + ô nhập prompt & nút `Gửi` + 4 chip gợi ý động theo ngữ cảnh (`AiPromptContext`).
- Danh sách Preset nền (`rvAiPresets` / `item_ai_preset.xml`) + thẻ kết quả AI kèm **Bảng so sánh 5 dải `Trước → Sau → Chênh lệch`** đối chiếu đúng `baselineGainsDb` + lời giải thích.
- Thanh đáy ghim cố định: `Gợi ý khác` & `Áp dụng` (ghi thẳng vào `EqStateHolder`, bật `eqEnabled = true, isProMode = true`).
- Fallback offline tự động khi thiếu key / lỗi mạng / `429` / `500` / `503`.

---

### 4.6 Màn hình Đo gu A/B 10 bước ([SoundTestActivity.kt](../android/app/src/main/java/com/soundiff/app/ui/soundtest/SoundTestActivity.kt) / `activity_sound_test.xml`)
- Top Bar: nút Back tròn, tiêu đề `SheetTitle`, bộ đếm `1/10 .. 10/10` (`JetBrains Mono`), thanh tiến độ 10 phân đoạn.
- Track Bar nghe thử chạy trên `SoundTestAudioPlayer` độc lập (tự bypass `Session 0`).
- **2 thẻ Option A & Option B** đã được bọc vùng căn giữa theo chiều dọc (`layout_weight="1"`, `gravity="center_vertical"`) theo nhịp `space-between` của HTML demo Mục 4.6; thẻ B hỗ trợ tinh chỉnh `-12.0 .. +12.0 dB`.
- Readout dB lớn (`Space Grotesk` `tnum`) + hàng nút đáy `Trước / Bỏ qua` & `Tiếp theo / Áp dụng`.

---

### 4.7 & 4.8 Popup Lưu & Đồng bộ, Đổi mã Sync, Xác nhận Xóa / Chia sẻ
Toàn bộ đã chuyển sang `WaveBottomSheetHelper` (Wave Cap `34dp`, nền `studio_card`):
- `dialog_save_sync.xml`: đặt tên Preset, công tắc Đồng bộ Cloud, xem trước & copy mã chia sẻ 6 ký tự.
- `dialog_sync_code.xml`: đổi `Sync Code` cá nhân.
- `dialog_wave_confirm.xml`: xác nhận xóa preset hoặc hiện mã chia sẻ 6 ký tự.

---

## PHẦN V — PROFILE NGỮ CẢNH 6.033 TAI NGHE, ĐỒNG BỘ 11 HẠNG MỤC & BACKLOG KIỂM THỬ

### 5.1 Đặc tả 3 Profile Ngữ cảnh riêng theo từng tai nghe (`6.033` mẫu AutoEq)
Cả hai file `data/autoeq_headphones.json` và `android/app/src/main/assets/autoeq_headphones.json` (minified, giống hệt nhau byte-for-byte, `3,417,092` bytes) đều lưu sẵn 3 mảng `nightBands`, `streetBands`, `fpsBands` tính trực tiếp từ `base = to5BandGains()` của chính tai nghe đó (làm tròn bước `0.5 dB`, kẹp `[-12.0, +12.0]`):

| Ngữ cảnh | Mục tiêu âm học | Độ lệch 5 dải (`60 / 230 / 910 / 3.6k / 14k`) | Hệ số pha `base[i]` | `inputGain` trên `DspSessionEffects` |
|---|---|---|---|---|
| **Ban đêm (`NIGHT`)** | Hiệu ứng **ẩm đục qua tường (Muffly)** dịu tai, dễ ngủ | `[-3.0, +1.5, -2.0, -8.0, -11.5] dB` | `base[i] * 0.35f + delta` | **Tắt Auto Makeup Gain**, đặt **`-4.0 dB`** |
| **Ngoài phố (`STREET`)** | Nhạc nền thoáng tai, vẫn nghe được môi trường xe cộ | `[-7.0, -3.5, +0.5, -3.0, -4.5] dB` | `base[i] * 0.35f + delta` | **Tắt Auto Makeup Gain**, đặt **`0.0 dB`** |
| **Chơi game (`FPS`)** | Giảm ầm nổ, đẩy rõ tiếng chân & chi tiết | `[-6.0, -2.0, +2.0, +4.5, +1.5] dB` | `base[i] * 1.0f + delta` | **Bật Auto Makeup Gain** (`+2.5 dB` bù headroom trừ weighted avg, kẹp `[-4, +8] dB`) + Limiter `-0.1 dB / ratio 10:1` |

*(Fallback tương ứng nằm tại [ContextProfileResolver.kt](../android/app/src/main/java/com/soundiff/app/audio/ContextProfileResolver.kt); xử lý gain tại [DspSessionEffects.kt](../android/app/src/main/java/com/soundiff/app/audio/DspSessionEffects.kt#L273-L301).)*

---

### 5.2 Trạng thái 11 Hạng mục Đồng bộ Thiết kế (ĐÃ HOÀN TẤT trên `main` `f93abbf`)

| STT | Hạng mục | Trạng thái | Nhánh & Commit |
|---|---|---|---|
| **1** | Dời Mini-Player thành `globalMiniPlayer` dùng chung 3 tab + `PlayerDrawerBottomSheet` | Đã hoàn tất | `feat/ui-minh` `803fab4` · `feat/audio-nam` `a0c2e49` |
| **2** | Tạo `bg_wave_cap_card.xml` + `WaveBottomSheetHelper`, chuyển toàn bộ popup Tab 3 & AI Preset sang Wave Sheet `34dp` | Đã hoàn tất | `feat/ui-minh` `803fab4` · `feat/cloud-long` `2f96121` |
| **3** | Nhúng offline `Space Grotesk`, `Inter`, `JetBrains Mono` vào `res/font/` & tạo `styles_typography.xml` | Đã hoàn tất | `feat/ui-minh` `803fab4` · `feat/audio-nam` `a0c2e49` · `feat/cloud-long` `2f96121` |
| **4** | Viết lại `VerticalFaderSeekBar` vẽ dọc & chạm dọc 1:1 (`match_parent` × `122dp`), sửa tụt thumb | Đã hoàn tất | `feat/audio-nam` `a0c2e49` |
| **5** | Căn giữa theo chiều dọc 2 thẻ Option A & B trong `activity_sound_test.xml` | Đã hoàn tất | `feat/audio-nam` `a0c2e49` |
| **6** | Tách `navActivePill` trượt mượt (`OvershootInterpolator(0.85f)`) trên `bottomNav` | Đã hoàn tất | `feat/ui-minh` `803fab4` |
| **7** | Đưa `tab1_finder_sheet` lên `globalSheetHost` + `globalOverlayDim` + `RenderEffect` blur (API 31+) che cả `topBar` | Đã hoàn tất | `feat/ui-minh` `803fab4` |
| **8** | Nâng độ rõ sóng nền `TopoBgView` (`#30423E38` / `#33D6BAA0`, edge alpha `0.35f`, nét `+0.25dp`) | Đã hoàn tất | `feat/ui-minh` `803fab4` |
| **9** | Gộp nút EQ ứng dụng ngoài theo công tắc EQ Master (`AudioEngine.syncExternalServiceWithMasterEq`) | Đã hoàn tất | `feat/audio-nam` `a0c2e49` · `feat/ui-minh` `803fab4` |
| **10** | Sinh lại `nightBands / streetBands / fpsBands` cho `6.033` tai nghe + cập nhật `computeInputGainDb` | Đã hoàn tất | `feat/ui-minh` `803fab4` · `feat/audio-nam` `a0c2e49` |
| **11** | Cập nhật contract tests & xác nhận `:app:testDebugUnitTest :app:assembleDebug` pass (`64/64` test) | Đã hoàn tất | `main` `f93abbf` |

---

### 5.3 Backlog Kiểm thử Thực tế (Các điểm tinh chỉnh còn tồn tại — CHƯA sửa code)

| Ưu tiên | Vấn đề phát hiện khi chạy máy thật | Nguyên nhân thực tế trong code | Hướng khắc phục đề xuất |
|---|---|---|---|
| **Cao** | **1. Font logo `SOUNDIFF` trông dày hơn HTML demo** | `styles_typography.xml` đặt đồng thời `@font/space_grotesk_bold` và `android:textStyle="bold"` (tương tự ở `HeroTitle`, `Subhead`, `SheetTitle`, `BigNumber`, `MonoBadge`, `MonoValue`) gây *faux-bold*; size `23sp` nhỏ nhẹ so với `24px` trong HTML. | Bỏ `android:textStyle="bold"` trên các style đã trỏ trực tiếp tới file `_bold.ttf` và cân nhắc chỉnh `Brand` lên `24sp`. |
| **Cao** | **2. Thanh trượt 5 dải Pro vẫn có bóng tròn mờ (ripple) chạy ngang** | `VerticalFaderSeekBar` kế thừa `AppCompatSeekBar(..., android.R.attr.seekBarStyle)` nên vẫn giữ background ripple/halo mặc định nằm ngang của `AbsSeekBar` khi chạm/kéo. | Tắt `background = null` trong `init` của `VerticalFaderSeekBar` (hoặc vẽ hiệu ứng nhấn dọc tùy biến nhẹ quanh thumb). |
| **Trung bình** | **3. Sheet AI Preset & các modal `WaveBottomSheetHelper` chưa Blur nền** | `BottomSheetDialog` tạo cửa sổ riêng chỉ đặt `backgroundDimAmount = 0.28`, chưa gọi `MainActivity.applyBackdropBlur(true/false)`. | Thêm hook show/dismiss trong `WaveBottomSheetHelper.createDialog()` để bật/tắt `RenderEffect` blur trên `mainContentShell` (API 31+). |
| **Trung bình** | **4. Chiều cao Sheet đang gần hết màn hình (Tab 1 ~94%, AI Preset 88%)** | `fragment_device.xml` dùng `layout_height="match_parent"` + `layout_marginTop="48dp"`; `AiPresetDialog.kt` truyền `maxHeightFraction = 0.88f`. | Giới hạn chiều cao mở rộng của các sheet chính về khoảng **`0.72f–0.75f` (~2/3 đến 3/4 màn hình)**. |
| **Ghi chú** | **5. Chưa có tự động đồng bộ lại theo ID máy (`ANDROID_ID`)** | `CloudPresetRepository` dùng Firebase Anonymous Auth (`ownerUid`) + `Sync Code`. Khi gỡ cài lại app, người dùng cần nhập lại `Sync Code` thủ công để khôi phục kho preset. | Nếu muốn hỗ trợ auto-restore sau reinstall: cần thiết kế rõ cơ chế định danh (hoặc giữ nguyên luồng `Sync Code` hiện tại cho bảo mật & đơn giản khi bảo vệ). |
