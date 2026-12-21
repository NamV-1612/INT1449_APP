# SOUNDIFF — Rà soát đối chiếu `soundiff-interactive.html` vs Code Android (`main` `f93abbf`)

> Tài liệu vắn tắt tách rõ **3 nhóm**: (1) **Chưa giống demo — sửa được ngay**, (2) **Khác biệt bắt buộc do tính năng thật**, (3) **Ghi chú kỹ thuật / hạn chế nền tảng**. Không sửa code trong lượt rà soát này.

---

## 1. Chưa giống demo & nên sửa (UI / Styling / Tương tác)

| Mức | Hạng mục | Bản Demo HTML | Code Android hiện tại | Đề xuất xử lý |
|---|---|---|---|---|
| **Cao** | **Popup hiện mã Share** (`PresetsFragment.showShareCode`) | Trong `renderSaveModal()` có hộp `.card-soft` bo `16dp` căn giữa, nhãn `MONO` in hoa, **mã `26px JetBrains Mono` đậm màu `accent` giãn chữ `0.2em`**, nút `Sao chép mã` kèm icon copy. | Tái sử dụng `dialog_wave_confirm.xml` (2 dòng text thường + nút `Đóng` / `Sao chép mã`) nên trông y hệt popup xác nhận xóa. | Tách riêng `dialog_share_code.xml` (Wave Cap `34dp`) tái tạo đúng hộp mã lớn + icon copy; `dialog_save_sync.xml` giữ thông báo mã sẽ sinh sau khi lưu. |
| **Cao** | **Font chữ & faux-bold** (`styles_typography.xml`, `fragment_device.xml`) | `Space Grotesk 700` sạch (`SOUNDIFF` `24px`, `letter-spacing: 0.10em`); badge ảnh dùng `JetBrains Mono`. | 7 style (`Brand`, `HeroTitle`, `Subhead`, `SheetTitle`, `BigNumber`, `MonoBadge`, `MonoValue`) khai báo đồng thời `@font/*_bold` + `android:textStyle="bold"` → nguy cơ tô đậm giả (*faux-bold*); `Brand` `23sp`. `tab1_btn_pick_photo` / `tab1_btn_reset_photo` dùng `fontFamily="monospace"` hệ thống. | Bỏ `android:textStyle="bold"` trên các style đã trỏ `_bold.ttf`, nâng `Brand` lên `24sp`, đổi 2 badge ảnh Tab 1 sang `@font/jetbrains_mono_bold`. |
| **Cao** | **Blur nền cho toàn bộ Modal** (`WaveBottomSheetHelper.kt`) | Mọi overlay (Finder Sheet, Player Drawer, AI & Preset, Save, Share, Sync, Confirm) đều phủ `backdrop-filter: blur(4px)`. | Chỉ `tab1_finder_sheet` (gắn vào `globalSheetHost`) có `RenderEffect` blur (API 31+). Các `BottomSheetDialog` qua `WaveBottomSheetHelper` chỉ tối nền `dim = 0.28`, chưa blur. | Thêm hook show/dismiss trong `WaveBottomSheetHelper.createDialog()` gọi `MainActivity.applyBackdropBlur(true/false)` (API 31+). |
| **Cao** | **Ripple ngang ở `VerticalFaderSeekBar`** (Tab 2 Pro) | Fader dọc sạch, không có bóng ripple ngang. | `VerticalFaderSeekBar` kế thừa `AppCompatSeekBar(..., android.R.attr.seekBarStyle)` chưa xóa `background`, nên vẫn sót ripple/halo tròn ngang khi chạm. *(Lưu ý: lỗi thumb tụt đáy đã sửa ở `a0c2e49`; nếu thấy ảnh cũ bị tụt đáy thì cần cài lại APK mới).* | Đặt `background = null` trong `init` của `VerticalFaderSeekBar.kt`. |
| **Trung bình** | **Chiều cao Sheet mở rộng** (Tab 1 Finder & AI Preset) | Finder Sheet `88%`; AI Preset co gọn theo nội dung (`max-height` danh sách `154px`). | `tab1_finder_sheet` để `match_parent` + `marginTop="48dp"` (~94%, sát `topBar`); `AiPresetDialog` cố định `maxHeightFraction = 0.88f` (nhiều đệm chip `32dp` + lặp lại dòng `tvAiMatchedGains` ngay trên bảng 5 dải). | Đưa chiều cao tối đa Finder / AI Sheet về khoảng `0.72f–0.78f` (hoặc `WRAP_CONTENT` có trần) và bỏ dòng `tvAiMatchedGains` trùng với bảng 5 dải. |
| **Trung bình** | **Nút tròn / vuông trên Global Mini-Player** (`activity_main.xml`, `MainActivity.kt`) | Nút Play/Pause & Expand đều hình **tròn** (`border-radius: 50%`); hỗ trợ vuốt trái/phải đổi bài và vuốt lên mở drawer. | `globalMiniPlayBtn` dùng `bg_accent_square` (vuông bo `12dp`); `globalMiniExpandBtn` lúc tròn (Tab 1, `bg_top_circle`) lúc vuông (Tab 2/3, `bg_search_box`). Chưa có cử chỉ vuốt đổi bài / mở drawer. | Đồng nhất 2 nút sang nền tròn (`oval`), bổ sung `GestureDetector` vuốt lên mở drawer / trái-phải đổi bài (nếu cần). |
| **Trung bình** | **Nút `Hủy` lặp đôi ở `dialog_sync_code.xml`** | Chỉ có 1 nút `Hủy` ở hàng nút đáy (hoặc 1 nút chữ `Hủy`/`Đóng` góc phải). | `dialog_sync_code.xml` có đồng thời `tab3_btn_cancel_sync` (góc phải trên) **và** `tab3_btn_cancel_sync_row` (bên trái hàng đáy). | Bỏ `tab3_btn_cancel_sync` góc phải trên để tránh thừa nút. |
| **Trung bình** | **Đồ thị `EqCurveView.kt`** (Tab 2) | Cao `46px`, không vẽ trục chữ `+12/0/-12`, hai mép nối mềm về `0 dB` (`edge` rộng `16px`). | Cao `104dp`, có trục `+12 / 0dB / -12`; neo phải `edgeEndX` chỉ cách `points[4]` `4dp` nên khi `14kHz` âm sâu, nét cong bị bẻ gập ngược lên khá gắt. | Tăng khoảng lượn mép (hoặc cho đường cong kết thúc ngang ở giá trị `points[0]`/`points[4]` thay vì kéo gấp về `0 dB`). |
| **Thấp** | **Tab 1 — Hàng tìm kiếm & chip lọc trong Finder** (`fragment_device.xml`) | Nút Sort chỉ là **icon vuông** `38×38dp`; chip lọc `wrap_content` không chia đều. | Nút Sort gồm icon + chữ `A–Z`; 4 chip lọc chia đều `weight=1` thành 4 ô chữ nhật bằng nhau. | Giữ nếu muốn dễ bấm bằng tiếng Việt; hoặc thu nút Sort về icon vuông cho gọn như demo. |
| **Thấp** | **Tab 2 — Số dB lớn, Carousel & nút Preset** (`fragment_eq.xml`) | `.big-num` tách riêng `.big-unit` (`dB` nhỏ `10.5px` màu `accent`); vuốt ngang slide Cơ bản ↔ Nâng cao. | Số & `dB` chung 1 `TextView` cùng màu/cỡ (`+3.5 dB`); chuyển Cơ bản/Nâng cao bằng `GONE/VISIBLE` (chưa có animation trượt). | Tách `Spannable` / 2 `TextView` cho đơn vị `dB` màu `studio_accent`; thêm chuyển cảnh mờ/trượt nhẹ khi đổi mode. |
| **Thấp** | **Tab 3 — Màu nút & pill `Áp dụng` trên thẻ preset** (`fragment_presets.xml`, `item_preset.xml`) | `Tải về` dùng `#58554F`; `+ Lưu cấu hình hiện tại` nền kính mờ chữ tối; thẻ preset **không** có pill `Áp dụng` (chạm cả thẻ). | `Tải về` dùng `studio_accent`; `+ Lưu cấu hình` nền đặc `studio_slate` chữ trắng; thêm pill `Áp dụng` bên cạnh `Share/Delete` (chiếm ngang tên preset). | Tùy chọn: ẩn pill `Áp dụng` (giữ bấm cả thẻ) và làm nhẹ nền nút `+ Lưu cấu hình` theo đúng `btn.slate` mờ của demo. |
| **Thấp** | **Màu & nút ở Popup Lưu, AI, A/B** | `Save`: không lặp label/hint dài, có icon cloud cạnh switch. `AI`: nút đóng là chữ `Đóng`, nút gửi là icon tròn mũi tên góc ô nhập. `A/B`: nút Play/Pause tròn chỉ có icon; nút Next `#58554F`. | `Save`: thêm dòng tên tai nghe, label `Tên cấu hình`, `tab3_tv_cloud_hint`, thiếu icon cloud cạnh switch. `AI`: nút đóng là icon `chevron_down`, nút gửi có chữ `Gửi` + icon. `A/B`: Play/Pause là pill có chữ + icon; nút Next `studio_slate`. | Chỉnh tinh nếu muốn bám sát tuyệt đối bố cục từng nút của demo. |

---

## 2. Khác biệt BẮT BUỘC (Do tính năng thực tế khác demo HTML)

Những điểm dưới đây **không nên sửa ngược về demo** vì phục vụ nghiệp vụ thật của app:

- **Tab 1 — Catalog `6.033` mẫu AutoEq & ảnh tai nghe:** Demo chỉ có 8 mẫu hardcode (ghi nhãn `34 mẫu`) và ảnh PNG cắt nền (`cutout`). App thật nạp `6.033` profile từ `assets/autoeq_headphones.json`, hiển thị ảnh đại diện bo tròn `centerCrop` + nút `Ảnh mặc định` khi đổi ảnh máy.
- **Tab 1 & Tab 2 — 3 Profile Ngữ cảnh riêng từng tai nghe + Khóa slider:** Demo dùng mảng offset tĩnh `PROFILE_DELTAS` và không khóa Tab 2. App thật lưu riêng `nightBands / streetBands / fpsBands` cho từng tai nghe (`computeInputGainDb`: `NIGHT = -4.0 dB`, `STREET = 0.0 dB`, `FPS = Auto Makeup Gain`) nên bắt buộc có **Banner khóa ngữ cảnh + nút `Mở Tùy chỉnh`** ở Tab 2.
- **Tab 2 — Nút `Auto Negative EQ (0 dB)`:** Không có trong demo nhưng cần thiết cho DSP thật (`DynamicsProcessing`/`Equalizer`) để hạ đỉnh `maxGain > 0` về `0.0 dB`, tránh clipping/bóp âm lượng.
- **Tab 2 / Player Drawer — Đồng bộ EQ ứng dụng ngoài theo EQ Master:** Demo có công tắc thứ hai `Áp dụng cho ứng dụng ngoài (Thử nghiệm)`. App thật đã gộp theo **1 công tắc EQ Master duy nhất**, nên `PlayerDrawerBottomSheet` chỉ hiện badge trạng thái (`TỰ ĐỘNG BẬT / ĐANG CHỜ / ĐANG TẮT`).
- **Tab 3 — Firebase Firestore & Share Code sinh từ server:**
  - `dialog_save_sync.xml` **không thể** hiện trước mã chia sẻ 6 ký tự như demo (Firestore chỉ tạo mã sau khi lưu thành công).
  - Bổ sung nút **Copy Sync** và **Về kho của tôi** (`tab3_btn_own_vault`) trên header, kiểm tra quyền xóa theo `ownerUid` (Anonymous Auth), và thông báo trạng thái kết nối cloud / cached / read-only.
- **AI & Preset (`dialog_ai_preset.xml`) — Gemini API thật + Fallback Offline:** Bắt buộc phải có thêm badge `Gemini AI · Online / Offline Fallback`, loading spinner, banner lỗi mạng/quota/thiếu key, dòng `Ngữ cảnh`, **3 chip phần cứng** (`Nguyên bản / Mất lưới lọc / Eartips Foam`), và **bảng so sánh 5 dải `Trước → Sau → Chênh`** đối chiếu đúng `baselineGainsDb`.
- **Đo gu A/B (`activity_sound_test.xml`) — 10 bước & `-12..+12 dB`:** Demo chỉ có 5 bước (`+0.5..+6.0 dB`) bằng WebAudio. App thật nâng cấp lên **10 bước chuyên sâu**, chạy trên `SoundTestAudioPlayer` tách biệt `Session 0`, có thêm **SeekBar `-12..+12 dB`** và dòng tóm tắt dự kiến 5 dải (`tab2_ab_tv_summary`).
- **Phát hiện loa ngoài thật:** Demo bấm vào status pill để giả lập loa ngoài; Android tự đọc thiết bị xuất từ `AudioManager` và hiện cảnh báo thật.
- **Độ rõ sóng nền `TopoBgView`:** Đã chủ động nâng đậm hơn demo (`#30423E38` / `#33D6BAA0`, nét `+0.25dp`) theo phản hồi kiểm thử trên màn hình điện thoại thật.

---

## 3. Hạn chế kỹ thuật / Đánh đổi nền tảng Android

- **Blur kính mờ (`backdrop-filter: blur`):** CSS blur miễn phí trên mọi element (`floating-island`, mọi modal). Trên Android, `RenderEffect.createBlurEffect` chỉ có từ **API 31+** và không blur tự động cửa sổ `BottomSheetDialog` riêng nếu không hook về `Activity.mainContentShell`; dưới API 31 chỉ fallback scrim đậm.
- **Bóng đổ mềm (`box-shadow`):** CSS lan mờ rất dịu (`opacity 0.06`); Android `elevation` mặc định tạo bóng sắc/tối hơn một chút trên Light Mode.
- **Khôi phục kho preset khi cài lại app:** `CloudPresetRepository` đang dùng Anonymous Auth (`ownerUid`) + `Sync Code` thủ công, chưa dùng `ANDROID_ID` tự động.
- **Lưu ý dữ liệu kiểm thử cục bộ:** Khi rà soát `git diff --ignore-cr-at-eol`, toàn bộ code `.kt`/`.xml` đang khớp với `main` `f93abbf` (chỉ có khác biệt xuống dòng LF/CRLF).

---

## 4. Checklist ưu tiên nếu sửa đợt tiếp theo

1. Tạo `dialog_share_code.xml` (hộp mã `card-soft` `16dp`, mã `26sp JetBrains Mono` giãn `0.2em`, icon Copy) thay thế `showConfirmWaveDialog` trong `PresetsFragment.showShareCode()`.
2. Bỏ `android:textStyle="bold"` trên 7 style trong `styles_typography.xml`, nâng `Brand` → `24sp`, đổi 2 badge ảnh Tab 1 sang `@font/jetbrains_mono_bold`.
3. Xóa `background = null` trong `VerticalFaderSeekBar.kt` để hết ripple ngang.
4. Hook `MainActivity.applyBackdropBlur()` vào `WaveBottomSheetHelper.createDialog()`.
5. Giới hạn chiều cao `tab1_finder_sheet` & `AiPresetDialog` (`~0.75f`), bỏ dòng `tvAiMatchedGains` trùng lặp và bỏ nút `tab3_btn_cancel_sync` thừa ở `dialog_sync_code.xml`.
6. Đồng nhất 2 nút `globalMiniPlayBtn` / `globalMiniExpandBtn` sang hình tròn (`oval`) & làm mềm mép phải `EqCurveView.kt`.
