# SOUNDIFF — ĐẶC TẢ THIẾT KẾ CHUẨN HÓA UI/UX & ĐỒNG BỘ KỸ THUẬT (`UI_DESIGN_SPEC`)

> **Tài liệu chuẩn hóa chính thức (Single Source of Truth)** dung hòa giữa nguyên mẫu thẩm mỹ **Soft Stone Studio** ([soundiff-interactive.html](soundiff-interactive.html)) và toàn bộ các nâng cấp kỹ thuật thực tế của ứng dụng Android `com.soundiff.app` (`Kotlin + XML + ViewBinding`, **KHÔNG** dùng Jetpack Compose).
>
> - **Mục tiêu Phần I:** Tài liệu hóa hệ thống thẩm mỹ, triết lý Surface, Color Tokens, Typography 3 lớp và Kiến trúc điều hướng phục vụ báo cáo / thuyết trình bảo vệ.
> - **Mục tiêu Phần II–V:** Đặc tả chi tiết cấu trúc View, kích thước `dp`/`sp`, Font offline, Wave Cap `34dp`, Global Mini-Player dùng chung 3 tab, Profile Ngữ cảnh riêng cho từng tai nghe (`6.033` mẫu), và danh sách **11 hạng mục sai lệch / lỗi hiện tại cần khắc phục**.

---

## PHẦN I — TỔNG QUAN HỆ THỐNG THIẾT KẾ (SOFT STONE STUDIO)

### 1.1 Triết lý thẩm mỹ & Phân tầng bề mặt (Surface Elevation Hierarchy)
SOUNDIFF được thiết kế theo phong cách **Soft Stone Studio** (tông đá ấm dịu vào ban ngày, đồng ánh kim / than đậm vào ban đêm), tách bạch 4 lớp chiều sâu rõ ràng từ sau ra trước:

1. **Lớp 0 — Studio Gradient Canvas + Nền Sóng Địa Hình Động (`TopoBgView`):**
   - Toàn bộ màn hình dùng gradient chéo `172°` dịu mắt thay vì nền trắng/đen gắt.
   - Bên trên gradient là `TopoBgView`: 10 đường sóng sin mảnh liên tục chuyển động ngang chậm (`18s/chu kỳ`) ở độ mờ vừa phải, không chặn thao tác chạm (`clickable = false`).
2. **Lớp 1 — Open Studio Showcase & Cards (`studio_card` / `studio_card_soft`):**
   - Các phần tiêu đề chính (`Tab 1 Hero`, `Tab 3 Sync Header`, `Đo gu A/B`) đặt trực tiếp trên Canvas để giữ độ thoáng; các cụm điều khiển tập trung (`Card EQ`, `Thẻ Preset`, `Thẻ A/B`) dùng thẻ bo góc `20dp–22dp` kèm viền mỏng `1dp` (`studio_sheet_stroke`) và bóng mềm `2–3dp`.
3. **Lớp 2 — Wave-Capped Bottom Sheets & Popups (`Wave Cap 34dp`):**
   - Mọi bảng kéo từ dưới lên (`Kho tai nghe Tab 1`, `Player Drawer`) và mọi Popup (`AI & Preset`, `Lưu & Đồng bộ`, `Đổi mã Sync`, `Xác nhận Reset/Xóa`) đều neo đáy màn hình và đội trên đỉnh một **mũ sóng sin bất đối xứng cao `34dp`** tạo nhận diện đồng nhất cho toàn ứng dụng.
   - Phía sau Sheet/Popup khi mở phải có lớp **Scrim mờ + Blur nền (`overlay-dim`)** phủ từ cấp Activity/Root (trùm luôn cả Top Bar).
4. **Lớp 3 — Global Bottom Dock (`Mini-Player Pill` + `Floating Island Nav`):**
   - Cụm phát nhạc thu gọn và Đảo điều hướng nổi `54dp` bo tròn hoàn toàn (`999dp`) nổi cố định phía trên đáy màn hình, dùng chung xuyên suốt cả 3 tab.

---

### 1.2 Bảng Mã Màu Chuẩn (Light Mode & Dark Mode Tokens)
Đối chiếu trực tiếp từ biến CSS trong [soundiff-interactive.html](soundiff-interactive.html) sang file tài nguyên `values/colors.xml` và `values-night/colors.xml`:

| Token Android (`@color/...`) | CSS Var (HTML Demo) | Light Mode (Soft Stone Cream) | Dark Mode (Copper-Bronze Night) | Vai trò sử dụng |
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
| `studio_slate` | `--btn-slate` | `#4A4E57` | `#393E4A` | Nút CTA chính (`Lưu`, `Áp dụng`, `Tiếp theo`) |
| `studio_track` | `--track` | `#DDD9CF` | `#373B46` | Rãnh thanh trượt & thanh tiến trình chưa qua |
| `studio_island_bg` | `--island-bg` | `#29605B54` (hoặc Blur glass) | `#B82A2C32` (`72%`) | Nền Đảo đáy nổi |
| `studio_island_active_pill` | `--island-active-pill` | `#A77962` | `#4DB8866C` (`30%`) | Viền pill tab đang chọn trên Đảo đáy |
| `studio_island_active_fg` | `--island-active-icon` | `#FFFFFF` | `#F2DEC8` | Icon & chữ trên pill tab đang chọn |
| `studio_island_muted` | `--island-muted` | `#58544E` | `#A9ADB8` | Icon tab chưa chọn trên Đảo đáy |
| `studio_topo_stroke` | `--topo-stroke` | **Đề xuất nâng lên `#30423E38` (`~19%`)** | **Đề xuất nâng lên `#33D6BAA0` (`~20%`)** | Nét sóng `TopoBgView` (hiện tại `0x1A` quá mờ) |
| `studio_scrim` | `.overlay-dim` | `#26181614` (`15%`) + Blur | `#570A0B0E` (`34%`) + Blur | Màn phủ sau Wave Sheet & Modal Sheet |
| `studio_dot_green` / `warn` | `--ok` / `--warn` | `#4E9A68` / `#D67D4B` | `#5CB87B` / `#E58C5A` | Chấm trạng thái kết nối & cảnh báo loa ngoài |

---

### 1.3 Hệ thống Kiểu Chữ 3 Lớp Offline (Typography System)
Để giao diện Android khớp hoàn toàn với bản thiết kế HTML gốc mà không phụ thuộc kết nối mạng hay Google Play Services, cần nhúng 3 họ font `.ttf` vào `android/app/src/main/res/font/` và chuẩn hóa thành các `TextAppearance`:

#### A. Danh sách file font cần nhúng (`res/font/`)
1. **`Space Grotesk`** (`space_grotesk_medium.ttf` 500, `space_grotesk_semibold.ttf` 600, `space_grotesk_bold.ttf` 700)
   - *Vai trò:* Nhãn thương hiệu `SOUNDIFF`, tên tai nghe Hero Tab 1, mã Sync lớn Tab 3, tiêu đề màn hình/sheet, **chỉ số `dB` lớn** (`+3.5 dB` ở Tab 2 và `+0.0 dB` ở Đo gu A/B).
   - *Bắt buộc số thẳng cột:* `android:fontFeatureSettings="tnum"` để khi kéo thanh trượt số không bị giật chiều ngang.
2. **`Inter`** (`inter_regular.ttf` 400, `inter_medium.ttf` 500, `inter_semibold.ttf` 600, `inter_bold.ttf` 700)
   - *Vai trò:* Font mặc định cho toàn bộ `Theme.Soundiff` (`android:fontFamily="@font/inter"`). Dùng cho nút bấm, nhãn thanh trượt, mô tả preset, lời giải thích AI, thẻ tai nghe, ô nhập liệu.
3. **`JetBrains Mono`** (`jetbrains_mono_medium.ttf` 500, `jetbrains_mono_semibold.ttf` 600, `jetbrains_mono_bold.ttf` 700)
   - *Vai trò:* Nhãn trạng thái `ĐÃ KẾT NỐI · AUTO-EQ`, nút đổi ngôn ngữ `VI/EN`, tên dải tần (`60Hz · 230Hz · 910Hz · 3.6kHz · 14kHz`), số dB nhỏ (`+3.5 dB` / `-6.2`), timestamp `00:24 / 01:42`, bảng so sánh `Trước / Sau / Chênh lệch` trong AI Dialog, badge `Online/Offline`.
   - *Bắt buộc số thẳng cột:* `android:fontFeatureSettings="tnum"`.

#### B. Bảng quy chuẩn `TextAppearance.Soundiff.*` (`res/values/styles_typography.xml`)

| Style Name | Font Family & Weight | Size (`sp`) | Letter Spacing | Line Height / Caps | Vị trí áp dụng chuẩn |
|---|---|---|---|---|---|
| `TextAppearance.Soundiff.Brand` | `space_grotesk` 700 | `23sp` | `0.10` | `allCaps=true` | Chữ `SOUNDIFF` trên Top Bar |
| `TextAppearance.Soundiff.HeroTitle` | `space_grotesk` 700 | `25sp` | `-0.025` | `1.08` | Tên tai nghe chính Tab 1 (`tab1_tv_headphone_name`) |
| `TextAppearance.Soundiff.Subhead` | `space_grotesk` 700 | `21sp` | `-0.02` | `1.1` | Tên tai nghe ở Tab 2, mã Sync Tab 3 (`24sp`) |
| `TextAppearance.Soundiff.SheetTitle` | `space_grotesk` 700 | `17–18sp` | `-0.02` | `1.15` | Tiêu đề Sheet Kho tai nghe, AI Preset, Player Drawer, Đo A/B |
| `TextAppearance.Soundiff.BigNumber` | `space_grotesk` 700 (`tnum`) | `30–34sp` | `-0.04` | `1.0` | Số dB lớn Tab 2 (`tab2_tv_big_db`), Đo A/B (`tab2_ab_tv_delta_big`) |
| `TextAppearance.Soundiff.CardTitle` | `inter` 700 | `14–15sp` | `-0.01` | `1.2` | Tên tai nghe/preset trong danh sách, tiêu đề card A/B |
| `TextAppearance.Soundiff.Body` | `inter` 500–600 | `12.5–13.5sp` | `0` | `1.45` | Mô tả, giải thích AI, ô nhập text, nút CTA |
| `TextAppearance.Soundiff.Caption` | `inter` 500 | `11–11.5sp` | `0` | `1.3` | Dòng phụ, tên sub-meta, nút filter/chip |
| `TextAppearance.Soundiff.MonoBadge` | `jetbrains_mono` 700 (`tnum`) | `10–11sp` | `0.06` | `allCaps=true` | Status pill, tiêu đề mục (`MÔI TRƯỜNG NGHE`), `ĐANG CHỈNH · ...` |
| `TextAppearance.Soundiff.MonoValue` | `jetbrains_mono` 700 (`tnum`) | `10.5–12sp` | `0` | `1.15` | Chip dB (`val-chip`), cột Trước/Sau/Chênh lệch, thời gian `00:00` |

> **Quy tắc theme bắt buộc:** Trong `themes.xml` (`Light` và `Night`), khai báo `<item name="android:fontFamily">@font/inter</item>` và `<item name="fontFamily">@font/inter</item>` để tất cả widget không gán tay đều đồng nhất dùng `Inter`, loại bỏ hoàn toàn `monospace` mặc định (Roboto Mono) và `sans-serif` (Roboto) rời rạc.

---

### 1.4 Hệ thống Hình khối, Đổ bóng & Chuyển động
- **Bo góc (Corner Radii):**
  - Card chính / Wave Sheet thân: `20–22dp` (riêng Modal Sheet dùng `Wave Cap 34dp` ở đỉnh trên, đáy bo `0dp` sát cạnh dưới hoặc `28dp` nếu nổi trên thanh điều hướng gesture).
  - Card mềm bên trong (`card-soft`), nút CTA lớn: `14–16dp`.
  - Ô tìm kiếm, ô nhập text, nút phụ nhỏ (`34–40dp` vuông/chữ nhật): `11–12dp`.
  - Viên pill, chip lọc, Segmented Pill, Mini-Player, Đảo đáy nổi, nút tròn: `999dp` (hoặc `50%` vòng tròn) / `15dp` cho Mini-Player.
- **Đường cong chuyển động (Motion Curves):**
  - *Expo Ease-Out:* `PathInterpolator(0.22f, 1f, 0.36f, 1f)`, thời lượng `260ms` — dùng cho mở/đóng Wave Sheet, chuyển đổi Slide Cơ bản/Nâng cao.
  - *Spring / Overshoot nhẹ:* `OvershootInterpolator(1.4f)` / `SpringForce`, thời lượng `220–260ms` — dùng cho pill trượt trên Đảo đáy nổi, trạng thái nhấn nút (`scale 0.96`).

---

## PHẦN II — KHUNG CHUNG TOÀN ỨNG DỤNG (`activity_main.xml` & `MainActivity.kt`)

### 2.1 Cấu trúc phân tầng từ dưới lên (`FrameLayout` Root)
Thứ tự xếp tầng trong `activity_main.xml` để đảm bảo **Overlay Blur che được cả Top Bar**, trong khi **Đảo đáy & Mini-Player** vẫn nằm đúng vị trí theo thiết kế gốc:

```text
FrameLayout (rootContainer, background=@drawable/bg_studio_gradient)
├── TopoBgView (id: @+id/topoBgView)                     — Lớp sóng nền động
├── LinearLayout (id: @+id/mainContentShell)             — Cần nhận RenderEffect Blur khi Overlay mở!
│   ├── LinearLayout (id: @+id/topBar)                   — Logo Sóng + SOUNDIFF + nút VI/EN + nút Sáng/Tối
│   └── ViewPager2 (id: @+id/viewPager, weight=1)        — 3 trang: DeviceFragment / EqFragment / PresetsFragment
├── View / FrameLayout (id: @+id/globalOverlayDim)       — Lớp Scrim + Blur trùm lên mainContentShell (gồm cả topBar!)
├── FrameLayout (id: @+id/globalSheetHost)               — Host cho Tab 1 Finder Sheet mở rộng (hoặc Modal Sheet neo đáy)
└── LinearLayout (id: @+id/bottomDock, gravity=bottom)   — Nằm trên ViewPager2 & phía dưới Modal Popup
    ├── LinearLayout (id: @+id/globalMiniPlayer)         — Global Mini-Player Pill (dùng chung 3 tab!)
    └── LinearLayout (id: @+id/bottomNav)                — Floating Island Nav 3 tab (54dp)
```

> **Lưu ý Contract Test:** Giữ nguyên các `@+id` bắt buộc trong [DeviceUiContractsTest.kt](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/test/java/com/soundiff/app/ui/device/DeviceUiContractsTest.kt): `topoBgView`, `topBar`, `brandWaveBox`, `tvBrand`, `btnLang`, `btnTheme`, `viewPager`, `bottomNav`, `navDeviceItem`, `navEqItem`, `navPresetsItem`.

### 2.2 Top Bar (`topBar`)
- `paddingHorizontal = 20dp`, `paddingTop = 12dp`, `paddingBottom = 8dp`.
- Trái: Hộp vuông `32×32dp` bo góc `10dp` (`brandWaveBox`) chứa icon 4 thanh sóng đứng (`ic_brand_wave`) chuyển động nhấp nhô nhẹ khi đang phát nhạc (`isPlaying = true`), bên cạnh là chữ `SOUNDIFF` (`TextAppearance.Soundiff.Brand`).
- Phải: Pill `VI / EN` (`minWidth = 42dp`, `height = 36dp`, font `JetBrains Mono Bold 12sp`) + nút tròn Theme `36×36dp` (`ic_moon` / `ic_sun`).

### 2.3 Global Mini-Player Pill (`globalMiniPlayer` — Dùng chung cả 3 Tab)
Chuyển toàn bộ cụm phát nhạc từ cuối Tab 2 ra **khung chung `bottomDock` của `activity_main.xml`** để khớp với thiết kế nguyên mẫu HTML (`mini-player`):

1. **Vị trí & Giao diện mặc định (Tab 2 & Tab 3, hoặc Tab 1 khi Sheet đóng):**
   - Nằm ngay trên `bottomNav`, `marginHorizontal = 20dp`, `marginBottom = 8dp`.
   - Bo góc `15dp`, `padding = 8dp 11dp 6dp`, nền `studio_card` (`1dp` stroke `studio_sheet_stroke`), `elevation = 4dp`.
   - *Riêng khi ở Tab 1:* Đổi sang style `.on-sheet` (nền `studio_card_soft`, không viền, không đổ bóng) để hòa vào phần đáy của Peek Sheet Kho tai nghe; khi Tab 1 bung Sheet danh sách tai nghe (`isFinderExpanded = true`), **tự ẩn `globalMiniPlayer`** (`visibility = View.GONE` hoặc fade out) để dành tối đa không gian danh sách, chỉ giữ `bottomNav` phía dưới.
2. **Bố cục bên trong Mini-Player Pill:**
   - **Hàng trên (`mini-top-row`):**
     - Box `30×30dp` bo `9dp` chứa icon nốt nhạc (`studio_accent`).
     - Tên bài đang phát (`Inter SemiBold 11.5sp`, `maxLines = 1`, `ellipsize = end`) — chạm vào vùng tên bài hoặc nút `Chevron Up` (`32×32dp` tròn) để mở **Player Drawer (Wave Bottom Sheet)**.
     - Nút tròn Play/Pause (`32×32dp`, nền `studio_accent`, icon trắng `ic_tab2_play` / `ic_tab2_pause`).
   - **Hàng dưới (`mini-seek-row`):**
     - Thời gian hiện tại (`00:24`) — Thanh tua `4dp` — Tổng thời lượng (`01:42`) (font `JetBrains Mono 9.5sp`, màu `studio_text_muted`).
3. **Đồng bộ khi bật EQ Hệ thống (`eqEnabled = true`):**
   - Theo yêu cầu gộp logic nút EQ ngoài: bật công tắc EQ Master (`tab1_switch_eq` / `tab2_switch_master_eq`) ở cạnh tên tai nghe sẽ đồng thời giữ `EqForegroundService` chạy cho ứng dụng ngoài khi không phát nhạc mẫu trong app.
   - Khi ứng dụng ngoài đang được xử lý EQ mà không phát nhạc mẫu nội bộ, dòng chữ trên Mini-Player có thể hiện trạng thái `SOUNDIFF · Đang lọc ứng dụng ngoài` (chạm vào để mở Player Drawer chọn phát thử nhạc mẫu nội bộ hoặc chọn file MP3).

### 2.4 Floating Island Bottom Navigation (`bottomNav` — Sửa mượt animation)
- Kích thước: `height = 54dp`, `marginHorizontal = 20dp`, `marginBottom = 14dp`, bo `999dp`, nền `studio_island_bg`, viền `1dp` `studio_island_border`, `elevation = 8dp`, `padding = 5dp 8dp`.
- Chia đều **3 cột** (`layout_weight = 1`) cho `Tai nghe`, `Âm thanh`, `Kho lưu`.
- **Cơ chế Animation chuẩn (Sửa lỗi giật/bóp chữ hiện tại):**
  - *Nguyên nhân lỗi cũ:* `MainActivity.updateBottomIslandSelection()` dùng `TransitionManager.beginDelayedTransition(..., ChangeBounds())` kết hợp bật tắt `tab.label.visibility = View.VISIBLE / GONE` ngay trong 1 frame, khiến độ rộng pill và text thay đổi đột ngột, dễ cắt/nhảy chữ `"Tai nghe"` / `"Âm thanh"` trên màn hình hẹp.
  - *Chuẩn thiết kế mới:*
    1. Tách riêng một **View Pill trượt (`navActivePill`)** chạy nền phía dưới 3 tab, animate bằng `translationX` + `width` với `OvershootInterpolator(1.1f)` (`220ms`) mượt từ tab cũ sang tab mới.
    2. Nhãn chữ `nav*Label` trong tab được chọn dùng hiệu ứng `alpha (0f -> 1f)` + `scaleX (0.85f -> 1f)` với `ChangeBounds()` có `ResizeClip` hoặc animate `layoutParams`/`maxWidth` êm trong `200ms`, kết hợp cross-tint màu icon & text mượt giữa `studio_island_muted` và `studio_island_active_fg`.

---

## PHẦN III — COMPONENT DÙNG LẠI: WAVE CAP 34dp & BOTTOM SHEETS

### 3.1 Hình học Đầu sóng uốn lượn (`WAVE_CAP_SVG` / `bg_wave_cap.xml`)
Mọi Sheet và Dialog trong SOUNDIFF đều sử dụng chung đường cong sin 1 chu kỳ có pha lệch tạo nét uốn lượn hữu cơ (cao bên trái `y=3.5dp`, trũng bên phải `y=29.5dp`):

- `viewportWidth = "360"`, `viewportHeight = "34"`.
- Công thức tham chiếu từ `soundiff-interactive.html`: `y(x) = 16.5 - 13 * sin((2π * x) / 360 + 0.35)` với `x = 0..360`.
- Gồm 2 path:
  1. Path tô kín từ đường sóng xuống đáy `y = 34` (`fillColor`):
     - `bg_wave_cap.xml`: dùng `@color/studio_sheet_bg` (cho **Wave Sheet Kho tai nghe Tab 1**).
     - `bg_wave_cap_card.xml` *(Mới cần tạo)*: dùng `@color/studio_card` (cho **toàn bộ Modal / Popup Bottom Sheet**: `Player Drawer`, `AI & Preset`, `Lưu & Đồng bộ`, `Đổi mã Sync`, `Xác nhận Reset/Xóa`).
  2. Path viền trên dày `1.2` (`strokeColor = @color/studio_sheet_stroke`), không stroke ở cạnh đáy để nối liền mạch với thân Sheet bên dưới (`marginTop = "-1dp"` hoặc `marginBottom = "-1dp"` trên `ImageView` Wave Cap).

### 3.2 Quy chuẩn bọc `WaveModalBottomSheet` cho mọi Popup
Thay thế `AlertDialog` và hộp thoại nổi giữa màn hình hiện tại bằng một mẫu Bottom Sheet thống nhất neo sát đáy:

```text
FrameLayout / BottomSheetDialog root (window background transparent, scrim studio_scrim + Blur nền sau)
└── LinearLayout (width=match_parent, layout_gravity=bottom, orientation=vertical)
    ├── ImageView (height=34dp, scaleType=fitXY, src=@drawable/bg_wave_cap_card)
    └── LinearLayout (width=match_parent, background=@color/studio_card,
                      paddingHorizontal=20dp, paddingTop=4dp, paddingBottom=24dp, marginTop=-1dp)
        └── [Nội dung Popup: Header tiêu đề Space Grotesk + nút Đóng/Hủy JetBrains Mono + Body + CTA Row]
```

- Cho phép vuốt xuống (`Swipe down > 40dp`) hoặc chạm vùng Scrim tối mờ bên ngoài để đóng Sheet.
- Hiệu ứng xuất hiện: trượt từ đáy lên với `Expo Ease-Out` (`260ms`).

---

## PHẦN IV — ĐẶC TẢ CHI TIẾT 8 MÀN HÌNH & POPUP

### 4.1 Tab 1 — Tai nghe & Ngữ cảnh (`DeviceFragment` / `fragment_device.xml`)

| Thành phần | Spec giao diện & Token chuẩn | Ràng buộc ID & Logic giữ nguyên |
|---|---|---|
| **1. Header Row** | Bên trái: Chấm tròn `7dp` (`studio_dot_green` khi bật EQ, `studio_text_muted` khi tắt, `studio_dot_warn` khi loa ngoài) + nhãn `JetBrains Mono Bold 10.5sp` (`ĐÃ KẾT NỐI · AUTO-EQ`); dưới là tên tai nghe `Space Grotesk Bold 25sp` (`studio_text`, `maxLines=1`, `ellipsize=end`). Bên phải: `SwitchCompat` tối giản `50dp`. *Bổ sung đồng bộ với nút EQ ngoài:* Bật/tắt công tắc này đồng bộ bật/tắt luôn cả xử lý EQ ứng dụng ngoài (`EqForegroundService`). | `tab1_header_row`, `tab1_status_dot`, `tab1_tv_status`, `tab1_tv_headphone_name`, `tab1_switch_eq` |
| **2. Hero Center Stage** | Khung trung tâm co giãn (`weight=1`), gồm 2 vòng sóng đồng tâm (`224dp` ngoài `studio_ring_outer`, `196dp` trong `studio_ring_inner`, nét đứt mảnh) + quầng sáng `184dp` (`bg_hero_glow`) + ảnh tai nghe bo tròn `162dp` nổi động lên xuống nhẹ (`hpFloat` ±6dp, 4.4s). Dưới đáy ảnh có pill `Đổi ảnh` (`bg_hero_badge`, icon máy ảnh + `JetBrains Mono 9.5sp`); góc trên phải có pill `Mặc định` (`tab1_btn_reset_photo`) khi dùng ảnh tự chọn. *(Có thể hiển thị thêm pill readout dB đỉnh ở góc phải hoặc giữ tinh giản tối đa theo Tab 1 hiện tại).* | `tab1_photo_section`, `tab1_hero_ring_outer`, `tab1_hero_ring_inner`, `tab1_photo_slot`, `tab1_iv_photo`, `tab1_btn_pick_photo`, `tab1_btn_reset_photo` |
| **3. Môi trường nghe (4 ô Kính mờ)** | Nhãn mục `MÔI TRƯỜNG NGHE` (`JetBrains Mono Bold 10.5sp`, `letterSpacing 0.06`). Hàng 4 ô ngang chia đều (`layout_weight=1`, gap `8dp`, bo `14dp`, cao ~`62dp`): `Tùy chỉnh`, `Ban đêm`, `Ngoài phố`, `FPS`. Ô đang chọn dùng nền Gradient Bronze (`bg_selected_bronze`), chữ trắng; ô thường dùng `bg_ctx_tile_normal` (kính mờ viền `1dp`). Khi tắt EQ Master, 4 ô chuyển mờ `alpha 0.45f` và khóa click. | `tab1_tv_env_label`, `tab1_profile_row`, `tab1_btn_profile_custom`, `tab1_btn_profile_night`, `tab1_btn_profile_street`, `tab1_btn_profile_fps` |
| **4. Collapsed Peek Sheet** | Gắn ở đáy Tab 1 (ngay trên `globalMiniPlayer` + `bottomNav`): dải Wave Cap `34dp` (`bg_wave_cap`) + khối trắng/đêm `studio_sheet_bg` chứa thanh tìm kiếm giả `Tìm & đổi tai nghe khác (6.033)...` + nút vuông mũi tên lên `40×40dp` (`studio_accent`). | `tab1_drawer_peek`, `tab1_peek_search_box`, `tab1_tv_peek_hint`, `tab1_btn_open_finder` |
| **5. Expanded Finder Sheet (~88% chiều cao)** | **BẮT BUỘC nâng tầng Scrim + Blur lên cấp `MainActivity` (`globalOverlayDim` + `globalSheetHost`)** để che mờ **blur** toàn bộ nền phía sau **bao gồm cả `topBar` (`SOUNDIFF / VI / Theme`)**, chỉ chừa `bottomNav` ở đáy giống demo HTML. Thân Sheet gồm: Wave Cap `34dp`, tiêu đề `Tìm tai nghe khác` (`Space Grotesk Bold 18sp`) + `6.033 MẪU · CHUẨN AUTOEQ` (`JetBrains Mono`), nút đóng tròn `Chevron Down`, ô Search + nút Sort `A–Z / Z–A`, hàng 4 chip lọc (`Tất cả`, `Nhét tai`, `TWS`, `Chụp tai`), `RecyclerView` thẻ `item_headphone.xml` (card đang chọn tô Bronze + `MiniWaveView` + badge `Đang dùng`; card khác có nút pill `Chọn`). | `tab1_finder_scrim`, `tab1_finder_sheet`, `tab1_btn_close_finder`, `tab1_search_row`, `tab1_et_search`, `tab1_btn_sort`, `tab1_filter_row`, `tab1_btn_filter_*`, `tab1_rv_headphones`, `item_headphone.xml` |

---

### 4.2 Tab 2 — Bộ Chỉnh Âm Thanh EQ (`EqFragment` / `fragment_eq.xml`)

| Thành phần | Spec giao diện & Token chuẩn | Lưu ý kỹ thuật & Sửa lỗi |
|---|---|---|
| **1. Studio Header + 2 Nút Công cụ** | Trái: status dot + `CHẾ ĐỘ ĐANG BẬT · ...` (`JetBrains Mono`), dưới là tên tai nghe (`Space Grotesk Bold 22sp`). Phải: Switch EQ Master đồng bộ Tab 1. Hàng dưới: 2 nút pill ngang `40dp` bo `12dp` (`Đo gu A/B` nền `studio_card` + `AI & Preset` nền `studio_accent_soft`, chữ & viền `studio_accent`). | Giữ ID: `tab2_header_row`, `tab2_switch_master_eq`, `tab2_btn_ab_test`, `tab2_btn_ai_preset` |
| **2. Thẻ EQ Trung tâm (`tab2_eq_card`)** | Nền `studio_card`, bo `22dp`, `padding = 14dp`. Bên trong: **(a)** Khung `Graph Monitor` (`bg_tab2_monitor`, bo `14dp`) chứa `EqCurveView` (`104dp`, vẽ đường cong mượt + vùng fill `studio_accent_soft` + đường 0dB nét đứt + nhãn trục `JetBrains Mono 9.5sp`). **(b)** Hàng Readout dải đang chỉnh (`ĐANG CHỈNH · ...` `JetBrains Mono 9.5sp` + số lớn `Space Grotesk Bold 28–32sp` `tnum`) đối xứng với Segmented Pill `Cơ bản | Nâng cao` (`bg_tab2_seg_track`). | `tab2_eq_card`, `tab2_eq_body`, `tab2_curve_view`, `tab2_tv_adjusting_lbl`, `tab2_tv_big_db`, `tab2_btn_basic`, `tab2_btn_pro` |
| **3. Banner Khóa Ngữ cảnh (Khi không ở `Tùy chỉnh`)** | Hiện thẻ mềm bo `14dp` viền `studio_accent` báo đang dùng Profile tự động (`Ban đêm / Ngoài phố / FPS`) khóa thanh trượt, kèm nút `Chuyển sang Tùy chỉnh` (`tab2_btn_switch_custom`). Toàn bộ slider bên dưới khóa chạm & giảm `alpha`. | `tab2_context_banner`, `tab2_tv_context_banner_title`, `tab2_tv_context_banner_desc`, `tab2_btn_switch_custom` |
| **4. Vùng Thanh trượt + `Auto Negative EQ`** | Trên cùng là pill `Auto Negative EQ (0 dB)` (`32dp`, nền `studio_accent_soft`). **(a) Cơ bản:** 3 thanh ngang tactile (`Âm trầm 60–250Hz`, `Âm trung 500Hz–2k`, `Âm cao 4–8kHz`), mỗi hàng có icon + tên `Inter Bold` + dải tần `JetBrains Mono` + pill giá trị `bg_tab2_val_chip`. **(b) Nâng cao:** 5 cột fader dọc (`60Hz, 230Hz, 910Hz, 3.6kHz, 14kHz`) cao `122dp` có vạch tâm `0 dB` + thanh trượt `Bass Boost` và `Virtualizer` (`0..100%`). | **FIX BẮT BUỘC LỖI 5 THANH DỌC:** sửa [VerticalFaderSeekBar.kt](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/java/com/soundiff/app/ui/eq/VerticalFaderSeekBar.kt) & [fragment_eq.xml](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/res/layout/fragment_eq.xml) (chi tiết ở Mục 5.2.4). |
| **5. Vị trí Mini-Player ở Tab 2** | **LOẠI BỎ khối `tab2_mini_player_card` khỏi lòng `ScrollView` của Tab 2** sau khi hoàn tất việc chuyển sang **Global Mini-Player Pill & Player Drawer dùng chung 3 tab** trong `activity_main.xml` (nếu còn giữ contract ID tạm thời chỉ tham chiếu qua Shell/Drawer). Nhờ đó Tab 2 trở nên gọn gàng trên 1 màn hình đúng như mẫu HTML gốc. | Chỉ giữ cảnh báo loa ngoài/xung đột hệ thống (`tab2_tv_speaker_warning`) ngay dưới EQ Card. |

---

### 4.3 Tab 3 — Kho Lưu & Đồng Bộ (`PresetsFragment` / `fragment_presets.xml`)

| Thành phần | Spec giao diện & Token chuẩn | Ràng buộc ID & Thiết kế |
|---|---|---|
| **1. Sync Header (Trên Studio Canvas)** | Chấm xanh + `ĐỒNG BỘ TRỰC TUẾN` (`JetBrains Mono`), mã Sync lớn `NAM-2026` (`Space Grotesk Bold 24sp`, tracking `0.06`, hỗ trợ nút Copy & Sửa mã `36×36dp` bo `11dp`, và pill `ĐỒNG BỘ`). Dưới là tên tai nghe hiện tại (`Inter Bold 11.5sp`) và trạng thái đồng bộ. | `tab3_status_dot`, `tab3_tv_sync_label`, `tab3_tv_sync_code`, `tab3_btn_copy_sync`, `tab3_btn_change_sync`, `tab3_btn_own_vault`, `tab3_tv_current_headphone`, `tab3_tv_status` |
| **2. Ô Nhập Mã & Nút Lưu Mới** | Hàng 1: ô nhập mã chia sẻ 6 ký tự (`44dp`, `bg_top_pill`, text `JetBrains Mono`) + nút `Tải về` (`44dp`, `studio_accent`, bo `12dp`). Hàng 2: nút CTA rộng toàn phần `Lưu cấu hình hiện tại` (`46dp`, `studio_slate`, bo `14dp`). | `tab3_edit_code`, `tab3_btn_download`, `tab3_btn_save` |
| **3. Danh sách Thư mục & Thẻ Preset** | Nhãn `CẤU HÌNH ĐÃ LƯU` (`JetBrains Mono 10.5sp`), nhóm theo từng tai nghe (`item_preset_folder.xml`: thẻ xổ xuống đóng/mở có icon thư mục hoặc `MiniWaveView` khi chứa preset đang dùng, số lượng `N cấu hình` `JetBrains Mono`). Bên trong là thẻ Preset (`item_preset.xml`): hiện badge 3 dải `dB` (`+2.0 / +0.5 / -1.5`), nguồn `Cloud / Cục bộ`, chế độ; thẻ đang dùng chuyển nền Bronze Gradient + chỉ báo bên trái + `MiniWaveView`, kèm 2 nút `Chia sẻ` & `Xóa` `32×32dp`. | Giữ nguyên toàn bộ ID trong `Tab3UiContractsTest`. |

---

### 4.4 Player Drawer (`PlayerDrawerBottomSheet` — Mới tách ra toàn app)
Mở ra khi chạm vào tên bài nhạc hoặc nút `Chevron Up` trên **Global Mini-Player Pill** (ở bất kỳ Tab 1, 2, 3 nào):
- **Khung:** Wave Modal Bottom Sheet (`Wave Cap 34dp` fill `studio_card`).
- **Header:** Tiêu đề `Trình phát & Nguồn nhạc` (`Space Grotesk Bold 17sp`) + nút `Thu gọn` (`JetBrains Mono 11sp`).
- **Danh sách 3 bản nhạc mẫu (`sheet-list` nền `studio_card_soft` bo `18dp`):** mỗi hàng gồm icon tròn `32dp` (`studio_accent` khi đang chọn), tên track (`Inter SemiBold`), thời lượng (`JetBrains Mono`), dấu check bên phải.
- **Nút hành động:** `Chọn file nhạc MP3 / WAV từ máy` (`height = 44dp`, bo `14dp`, nền `studio_card_soft`, icon thư mục).
- **Trạng thái EQ Ứng dụng ngoài (`Global EQ`):**
  - Theo quyết định hợp nhất ở Mục 5.2.9: **bỏ công tắc tách rời dư thừa** nếu đã gắn đồng bộ theo công tắc EQ Master cạnh tên tai nghe, thay bằng **thẻ thông báo trạng thái trực tiếp** (*"EQ ứng dụng ngoài đang chạy ngầm theo công tắc chính"* hoặc chỉ bật/tắt dịch vụ foreground tại chỗ nếu người dùng muốn ngắt tạm) và đảm bảo luồng `AudioEngine` / `EqForegroundService` không xung đột khi phát nhạc mẫu.

---

### 4.5 Hộp thoại AI & Preset (`AiPresetDialog` / `dialog_ai_preset.xml`)
- **Nâng cấp hình khối:** Chuyển sang **Wave Modal Bottom Sheet neo đáy** (`Wave Cap 34dp` fill `studio_card`, tối đa ~90% chiều cao màn hình) thay cho hộp dialog bo góc thông thường.
- **Header:** Box icon `30dp` tia sao + tiêu đề `Gợi ý AI & Preset` (`Space Grotesk Bold 17.5sp`) + Badge nguồn `Online / Offline` (`JetBrains Mono 10sp`) + nút đóng tròn `30dp`.
- **Ngữ cảnh & Tag Mod Phần cứng:** Tóm tắt ngắn (`KZ EDX Pro (IEM) · Tùy chỉnh`) + 3 Chip chọn nhanh (`Nguyên bản (Zin)`, `Mất lưới lọc / Mod nozzle`, `Eartips Foam`).
- **Ô nhập Prompt & Chip gợi ý nhanh:** Khung nhập `2` dòng bo `14dp` + nút `Gửi` (`studio_accent`), bên dưới là 4 chip gợi ý (`EDM Bass`, `Vocal rõ`, `Nghe lâu đỡ mệt`, `Game FPS`).
- **Vùng cuộn giữa (`NestedScrollView`):** Danh sách Preset nền (`rvAiPresets`, `item_ai_preset.xml`) + Thẻ kết quả AI nền `studio_card_soft` bo `16dp` hiển thị: Tên Preset khớp (`Space Grotesk`), dải tóm tắt dB, **Bảng 5 dải `Trước -> Sau -> Chênh lệch`** (`JetBrains Mono tnum` thẳng hàng tuyệt đối) khớp 100% với mốc nền được chọn, và đoạn giải thích (`Inter 12sp`).
- **Thanh đáy ghim cố định (ngoài `NestedScrollView`):** 2 nút `Gợi ý khác` (`studio_card_soft`) & `Áp dụng` (`studio_accent`), luôn nhìn thấy trên mọi kích thước màn hình.

---

### 4.6 Màn hình Đo gu A/B 10 bước (`SoundTestActivity` / `activity_sound_test.xml`)
- **Bố cục tổng thể toàn màn hình (`space-between` chuẩn như demo HTML):**
  - **Không dồn hết khối lên trên đỉnh** trong `ScrollView`; thiết kế `LinearLayout` phân tầng đều theo chiều dọc (hoặc dùng `ScrollView fillViewport=true` với `Space` / phân bổ khoảng cách trên-dưới cân đối) để ở mọi tỉ lệ màn hình (từ 6.1" đến 6.7"), cấu trúc luôn giữ đúng nhịp thở như bản HTML:
    1. **Top Bar + Thanh tiến trình 10 phân đoạn + Tiêu đề bước:** ghim ở phần trên.
    2. **Track Bar nghe thử (`tab2_ab_btn_play_pause`):** ngay dưới tiêu đề bước (chạy trên `SoundTestAudioPlayer` độc lập, tự bypass Session 0).
    3. **Cụm 2 thẻ Option A & Option B (`tab2_ab_card_a`, `tab2_ab_card_b`):** **CĂN GIỮA THEO CHIỀU DỌC** ở khoảng không trung tâm màn hình (`layout_weight="1"` bao ngoài với `gravity="center_vertical"`, đảm bảo khoảng trống trên và dưới cụm 2 thẻ A/B cân xứng nhau giống demo HTML). Style bo `20dp`, viền & nền Bronze Gradient khi đang chọn + `MiniWaveView`; riêng thẻ B có thêm thanh kéo & nút `-0.5 / +0.5 dB` trong biên độ `-12.0 .. +12.0 dB`.
    4. **Chỉ số Readout dB lớn (`Space Grotesk 32sp`) + Tên tai nghe + Dải dự kiến:** nằm trên thanh nút đáy.
    5. **Hàng nút đáy (`tab2_ab_btn_prev` & `tab2_ab_btn_next`):** ghim sát đáy màn hình (`Bỏ qua / Trước` & `Tiếp theo (n/10) / Áp dụng`).

---

### 4.7 & 4.8 Popup Lưu & Đồng bộ, Đổi mã Sync, và Xác nhận Reset / Xóa
Chuẩn hóa đồng loạt từ `AlertDialog` / card bo góc thành **Wave Modal Bottom Sheet neo đáy (`Wave Cap 34dp`)**:
- **`dialog_save_sync.xml`:** Tiêu đề `Lưu cấu hình mới` (`Space Grotesk Bold 17sp`) + nút `Hủy` (`JetBrains Mono`), tên tai nghe, ô nhập tên Preset (`bg_tab3_input_14`), công tắc `Đồng bộ lên Cloud`, hộp xem trước mã chia sẻ 6 ký tự cực lớn (`JetBrains Mono Bold 26sp`, `letterSpacing 0.20`, màu `studio_accent`) + nút `Sao chép mã`, nút CTA `Lưu Preset` (`studio_slate`).
- **`dialog_sync_code.xml`:** Wave Bottom Sheet với tiêu đề `Đổi mã đồng bộ`, gợi ý ngắn, ô nhập mã in hoa `JetBrains Mono Bold`, hàng 2 nút `Hủy` & `Lưu`.
- **Popup Xác nhận Reset / Xóa Preset:** Thay `MaterialAlertDialogBuilder` hệ thống bằng Wave Bottom Sheet 2 nút (`Hủy` nền `studio_card_soft`, `Đặt lại` nền `studio_accent` / `Xóa` nền `studio_slate`).

---

## PHẦN V — ĐẶC TẢ PROFILE NGỮ CẢNH RIÊNG THEO TAI NGHE & ĐỐI CHIẾU SAI LỆCH CẦN SỬA

### 5.1 Đặc tả 3 Profile Ngữ cảnh riêng theo từng tai nghe (`6.033` mẫu AutoEq)
Mỗi chiếc tai nghe trong kho dữ liệu (`data/autoeq_headphones.json` và `android/app/src/main/assets/autoeq_headphones.json` — do **TV1 Minh** phụ trách) **bắt buộc** giữ 3 mảng riêng `nightBands`, `streetBands`, `fpsBands` được tính trực tiếp từ đường cong `bands10` của chính mẫu tai nghe đó (tuyệt đối không bỏ mất tính cá nhân hóa theo từng tai nghe để quay về 1 công thức phẳng chung).

- **Cơ chế ưu tiên đọc:** [HeadphoneProfile.bandsForContext()](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/java/com/soundiff/app/data/Models.kt#L43-L65) và [ContextProfileResolver.kt](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/java/com/soundiff/app/audio/ContextProfileResolver.kt) đọc trực tiếp mảng của chính tai nghe đang chọn từ JSON trước; nếu tai nghe thiếu dữ liệu mới rơi về công thức dự phòng tương ứng.
- **Công thức sinh dữ liệu chuẩn cho 5 dải `[60Hz, 230Hz, 910Hz, 3.6kHz, 14kHz]` từ `base = to5BandGains()` của từng tai nghe** (làm tròn bước `0.5 dB`, kẹp `[-12.0, +12.0]`):

| Ngữ cảnh | Mục tiêu âm học thực tế | Độ lệch mục tiêu 5 dải (`60 / 230 / 910 / 3.6k / 14k`) | Hệ số pha nền `base[i]` | Xử lý Input Gain trên DSP (`DspSessionEffects`) |
|---|---|---|---|---|
| **Ban đêm (`NIGHT`)** | Hiệu ứng **ẩm đục qua tường (Muffly)** giúp thư giãn, ngủ sâu, không chói gắt hay thình thịch | `[-3.0, +1.5, -2.0, -8.0, -11.5] dB` | `base[i] * 0.35f + delta` | **Tắt Auto Makeup Gain**, đặt `inputGain = -4.0 dB` để tự động làm nhỏ dịu đi lúc bật Ban đêm; sau đó người dùng tăng/giảm phím âm lượng cứng tự do |
| **Ngoài phố (`STREET`)** | Nhạc nền **thoáng tai, nghe rõ giai điệu** nhưng vẫn lọt âm thanh xe cộ, tiếng còi xung quanh | `[-7.0, -3.5, +0.5, -3.0, -4.5] dB` | `base[i] * 0.35f + delta` | **Tắt Auto Makeup Gain**, đặt `inputGain = 0.0 dB` (không bù ngược độ lớn sau khi đã cắt gọn bass) |
| **Chơi game (`FPS`)** | Giảm ầm nổ bom đạn, **đẩy nổi tiếng bước chân & nạp đạn** dựa trên nền tai nghe cân bằng nhất | `[-6.0, -2.0, +2.0, +4.5, +1.5] dB` | `base[i] * 1.0f + delta` | **Bật Auto Makeup Gain** bình thường + Limiter `-0.1 dB` |

*(Ghi chú phân việc kỹ thuật: **Minh (TV1)** chạy script tái sinh lại 3 mảng `nightBands`, `streetBands`, `fpsBands` cho đủ `6.033` tai nghe trong 2 file `.json`; **Nam (TV2)** cập nhật tầng Preamp/Auto Makeup Gain trong `DspSessionEffects.kt` / `AudioEngine.kt` + fallback trong `ContextProfileResolver.kt`.)*

---

### 5.2 Bảng Đối chiếu 11 Sai lệch Hiện tại & Kế hoạch Khắc phục (Checklist Thực thi)

| STT | Hạng mục lỗi / Sai lệch | Nguyên nhân gốc rễ trong code hiện tại | Hướng sửa chuẩn xác | Người sở hữu |
|---|---|---|---|---|
| **1** | **Cụm phát nhạc (Mini-Player) chỉ nằm ở Tab 2** | `tab2_mini_player_card` đang đặt ở cuối `ScrollView` trong [fragment_eq.xml](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/res/layout/fragment_eq.xml#L968-L1128). | Dời thành `globalMiniPlayer` vào `bottomDock` của [activity_main.xml](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/res/layout/activity_main.xml), tự chuyển style `.on-sheet` trên Tab 1, ẩn khi mở Finder Sheet, bấm mở `PlayerDrawerBottomSheet`. | Minh (Shell) + Nam (Audio binding) |
| **2** | **Popup / Dialog thiếu đầu uốn lượn (Wave Cap 34dp)** | `bg_wave_cap.xml` mới chỉ gắn cho `fragment_device.xml`; các dialog Tab 3 (`dialog_ai_preset`, `dialog_save_sync`, `dialog_sync_code`, `AlertDialog`) đang dùng hộp bo góc phẳng. | Tạo `bg_wave_cap_card.xml` fill `@color/studio_card`, chuẩn hóa tất cả Popup thành **Wave Modal Bottom Sheet neo đáy** đội đầu sóng `34dp`. | Long (Tab 3 Dialogs) + Minh (Drawable chuẩn) |
| **3** | **Font chữ chưa đồng bộ mẫu HTML** | Chưa nhúng font `.ttf`, đang dùng xen kẽ `sans-serif` và `monospace` hệ thống (Roboto / Roboto Mono). | Nhúng đủ `Space Grotesk`, `Inter`, `JetBrains Mono` vào `res/font/`, set `Inter` làm font gốc trong `themes.xml`, khai báo bộ `TextAppearance.Soundiff.*`. | Minh |
| **4** | **Lỗi 5 thanh trượt dọc Nâng cao Tab 2: tụt thumb xuống đáy & kéo dọc nhận ngang / bị kẹp ở +12 dB** | Trong [fragment_eq.xml](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/res/layout/fragment_eq.xml#L604-L831) đặt `layout_width="34dp"`, `paddingLeft/Right="12dp"`. Khi chạm, [VerticalFaderSeekBar.kt](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/java/com/soundiff/app/ui/eq/VerticalFaderSeekBar.kt#L57-L60) đẩy `mapped` sang `super.onTouchEvent()`, nhưng `AbsSeekBar.trackTouchEvent()` lại chia tỉ lệ theo `getWidth() - padding = 34 - 24 = 10dp` thay vì `height` (`122dp`). Ngoài ra khi chuyển `tab2_pro_group` từ `GONE -> VISIBLE`, thumb drawable chưa cập nhật đúng bounds xoay trục dọc. | (a) Tự tính `progress` theo trục dọc thực tế `height` trong `VerticalFaderSeekBar.onTouchEvent()` (giữ `parent.requestDisallowInterceptTouchEvent(true)` đến `UP/CANCEL` để `ScrollView` & `ViewPager2` không cướp vuốt), kích hoạt listener chuẩn; (b) đồng bộ lại bounds thumb sau `onSizeChanged`/`onLayout`; (c) mở rộng `layout_width="match_parent"` trong cột để tăng vùng chạm. | Nam |
| **5** | **Màn hình Đo gu A/B: 2 lựa chọn A & B bị dồn lên trên, chưa căn giữa** | [activity_sound_test.xml](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/res/layout/activity_sound_test.xml#L170-L617) đặt tất cả phần tử xếp tuần tự từ trên xuống trong `ScrollView`. | Chia lại vùng cuộn/trung tâm với khối bọc có `layout_weight="1"` và `gravity="center_vertical"` cho cụm 2 card `tab2_ab_card_a` + `tab2_ab_card_b`, phân tầng trên-giữa-dưới khớp nhịp `space-between` của HTML demo Mục 4.6. | Nam |
| **6** | **Animation Đảo đáy nổi (`bottomNav`) bị giật / chưa mượt** | [MainActivity.kt](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/java/com/soundiff/app/MainActivity.kt#L103-L128) dùng `TransitionManager.beginDelayedTransition` kèm bật tắt `View.VISIBLE/GONE` đột ngột trên `tab.label`. | Tách `navActivePill` trượt ngang theo tọa độ tab (`OvershootInterpolator`), kết hợp hiệu ứng fade + scale mượt cho chữ nhãn khi chọn tab mới. | Minh |
| **7** | **Mở Kho tai nghe Tab 1: nền chỉ tối nhẹ, chưa Blur và còn lộ sáng rõ Top Bar** | `tab1_finder_scrim` đặt nằm bên trong `fragment_device.xml` (nằm dưới `topBar` trong `ViewPager2`) và mới dùng màu phẳng `@color/studio_scrim`. | Đưa `globalOverlayDim` + `tab1_finder_sheet` lên tầng Root của `activity_main.xml` (trên `topBar`, dưới `bottomNav`); áp dụng `RenderEffect.createBlurEffect(18f, 18f, Shader.TileMode.CLAMP)` lên `mainContentShell` ở Android 12+ (API 31+) và tăng scrim fallback trên API < 31. | Minh |
| **8** | **Nền sóng uốn lượn `TopoBgView` quá nhạt** | Màu `studio_topo_stroke` đang để alpha `0x1A` (~10%), viền 2 bên giảm tiếp còn `0.18f` trong [TopoBgView.kt](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/java/com/soundiff/app/ui/common/TopoBgView.kt#L79-L85). | Tăng alpha `studio_topo_stroke` lên `#30423E38` (Light) / `#33D6BAA0` (Dark), nâng độ mờ mép `0.18f -> 0.35f` và tăng nhẹ bề rộng nét (`+0.25dp`) để chuyển động nổi rõ dịu mắt. | Minh |
| **9** | **Hợp nhất nút "EQ ứng dụng ngoài" theo công tắc EQ Master** | Nút gạt `tab2_switch_external` đang nằm tách biệt dưới cuối Tab 2, không có trong nguyên mẫu ở vị trí đó và dễ gây hiểu nhầm cho người dùng phổ thông. | Khi gạt bật công tắc EQ Master (`tab1_switch_eq` / `tab2_switch_master_eq`), app tự động quản lý luôn `EqForegroundService` cho ứng dụng ngoài khi không phát nhạc mẫu; trong `PlayerDrawerBottomSheet` hiển thị pill trạng thái trực quan thay vì bắt người dùng nhớ bật 2 công tắc. | Nam + Minh |
| **10** | **Cập nhật 3 Profile Ngữ cảnh riêng theo từng tai nghe (`6.033` mẫu)** | Mảng `nightBands` / `streetBands` trong `autoeq_headphones.json` hiện còn nhẹ (Ban đêm chưa ra chất *muffly qua tường*, Ngoài phố vẫn tăng bass `+3 dB`), và `DspSessionEffects` vẫn tự cộng Auto Makeup Gain ở cả 2 chế độ này. | TV1 (Minh) sinh lại `nightBands / streetBands / fpsBands` cho đủ `6.033` tai nghe theo công thức pha nền tại Mục 5.1; TV2 (Nam) tắt Auto Makeup Gain cho `NIGHT` (`inputGain = -4 dB`) và `STREET` (`inputGain = 0 dB`). | Minh (JSON) + Nam (DSP) |
| **11** | **Bảo toàn Contract ViewBinding & Unit Tests** | Các bài test hợp đồng giao diện kiểm tra danh sách `@+id/...` cố định. | Giữ nguyên tên các `@+id/...` bắt buộc hoặc cập nhật đồng bộ ngay trong [DeviceUiContractsTest.kt](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/test/java/com/soundiff/app/ui/device/DeviceUiContractsTest.kt), [Tab2UiContractsTest.kt](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/test/java/com/soundiff/app/ui/eq/Tab2UiContractsTest.kt), [Tab3UiContractsTest.kt](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/test/java/com/soundiff/app/ui/presets/Tab3UiContractsTest.kt) kèm `:app:testDebugUnitTest :app:assembleDebug` pass 100%. | Cả nhóm |
