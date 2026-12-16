# BẢN MÔ TẢ CHI TIẾT ỨNG DỤNG & LUỒNG HOẠT ĐỘNG (`APP_SPEC`)

**Tên ứng dụng:** **SOUNDIFF** (*Smart Auto-EQ*) — Ứng dụng Tối ưu Âm thanh Cá nhân hóa cho Tai nghe Giá rẻ  
**Môn học:** Phát triển Ứng dụng cho các Thiết bị Di động (INT1449)  
**Nền tảng:** Android Native (Kotlin, XML + ViewBinding, minSdk 26 — API 26–27 dùng `Equalizer`, API 28+ dùng `DynamicsProcessing`)  
**Giao diện mẫu (Figma Import):** [soundiff-figma-board.html](../ui-mockup/soundiff-figma-board.html) (16 Frames Light & Dark) · [soundiff-interactive.html](../ui-mockup/soundiff-interactive.html) (Bản bấm thử tương tác)

---

## 1. Phạm vi Sản phẩm (In-Scope / Out-of-Scope)

| Trong phạm vi (In-Scope — Phải làm) | Ngoài phạm vi (Out-of-Scope — Không làm) |
| :--- | :--- |
| Mở app dùng ngay, **không bắt buộc Đăng nhập / Đăng ký** (chạy ngầm Firebase Anonymous Auth lấy `ownerUid`) | Không làm màn hình Login/Register/OTP, không làm mạng xã hội feed/comment |
| Kho **6.033 mẫu tai nghe AutoEq** (`10-band FixedBandEQ` kèm `nightBands`/`streetBands`/`fpsBands`) đọc nền từ `assets/autoeq_headphones.json` | Không thu thập/crawl live từ web ngoài trong lúc chạy app |
| Tìm kiếm, lọc theo loại (`Nhét tai`, `TWS`, `Chụp tai`) + sắp xếp A–Z, tự hiển thị ảnh tai nghe từ Cloud, lưu tai nghe mặc định (`SharedPreferences`) | Không tự động đo tai nghe bằng micro |
| **4 Chế độ Profile Nghe:** *Tùy chỉnh (lấy thông số từ Tab 2), Ban đêm, Ngoài phố, FPS* | Không dùng cảm biến GPS/Camera để tự đoán ngữ cảnh |
| Trình phát **3–4 bài nhạc mẫu (`res/raw/`, giữ nguyên tên bài khi đổi ngôn ngữ)** + thanh tua (Seekbar) + **Chọn nhạc MP3/FLAC từ máy** (`GetContent("audio/*")`) trong Ngăn kéo Trình phát | Không tích hợp API nghe nhạc trực tuyến của Spotify/Zing MP3 |
| Bảng EQ 2 chế độ hiển thị: **Cơ bản (3 cần)** và **Nâng cao (5 hoặc 10 cần + BassBoost + Virtualizer)** | Không làm EQ >10 dải (15–31 band) |
| Nút so sánh tức thì **Âm gốc ↔ Auto-EQ** + **Visualizer** (kèm xin quyền `RECORD_AUDIO`) | Không can thiệp mặc định toàn hệ thống ở bản MVP (chỉ thêm công tắc *Ứng dụng ngoài / Thử nghiệm* nếu còn dư thời gian) |
| **Trắc nghiệm Đo gu A/B 10 bước (-12..+12 dB)** (*Sub-Bass -> Mid-Bass -> Warmth -> Vocal -> Clarity -> Sibilance -> Air -> Soundstage -> V-Shape -> Tilt*) | — |
| **Trợ lý AI chỉnh EQ** (Gemini API trả JSON + bộ từ khóa offline dự phòng) | Không tự huấn luyện model Deep Learning riêng |
| Lưu Preset gom thành **Folder theo từng tai nghe** + **Đồng bộ Cloud (`Sync Code` khôi phục toàn bộ)** + **Chia sẻ (`Share Code` 6 ký tự chữ/số ngẫu nhiên)** qua Firestore | Không làm thanh toán hay quảng cáo |

---

## 2. Quy chuẩn Giao diện (Design System cho Figma & XML — Phong cách Soft Tactile Borderless)

- **Kích thước Frame thiết kế:** `360 x 800 px` (Android Compact), khóa hướng màn hình dọc (`portrait`).
- **Ngôn ngữ thiết kế:** **Soft Stone Studio** kết hợp **Hero Showcase + Asymmetric Wave Finder Sheet ở Tab 1** và **Thẻ nổi tối giản ở Tab 2 & Tab 3**:
  - Chữ **`SOUNDIFF` cỡ lớn (`24sp`, `Space Grotesk` Bold, nét vuông bo góc nhẹ, bỏ dòng phụ)** đi kèm **icon sóng âm thanh 5 vạch (`soundwave`)** bên trái, đứng trực tiếp trên nền Studio phủ họa tiết **sóng âm học chạy ngang liên tục giữ nguyên chu kỳ xuyên suốt khi chuyển tab (`#topoBgLayer` cố định ngoài container re-render, các dải sóng hòa âm hình sin có `linearGradient` mờ 2 mép trôi ngang `10–18s linear`)**.
  - Chỉ **Tab 1 dùng Finder Sheet uốn lượn sóng bất đối xứng rõ nét (`32px`, Asymmetric Wave Bottom Sheet)** cho riêng mục tìm kiếm & đổi tai nghe khác (34 mẫu).
  - **Hiệu ứng làm mờ nền nhẹ khi mở Sheet / Modal (`Subtle Backdrop Blur`):** Mọi ngăn kéo & hộp thoại nổi (`Finder Sheet` khi bung ở Tab 1, `Ngăn kéo Trình phát`, `AI Gợi ý EQ`, `Lưu & Chia sẻ`, `Hộp thoại Xác nhận`) phủ lớp làm mờ nhẹ **`backdrop-filter: blur(4px)`** lên nền phía sau để giữ bố cục mờ dịu mà vẫn nhận ra lớp nội dung bên dưới.
  - **Tab 2 (`Âm thanh`) & Tab 3 (`Kho lưu`)** đặt thông tin tên tai nghe / Sync trực tiếp lên nền Studio (không bọc card thừa). Ở **cả Tab 1 & Tab 2**, góc phải trên đồng bộ đặt **công tắc gạt Bật/Tắt EQ (Master Toggle tối giản không bọc nền)** đối xứng với dòng trạng thái (`AUTO-EQ` ↔ `ORIGINAL`); riêng Tab 2 bỏ thanh gạt lớn `Âm gốc | Auto-EQ` & bỏ nút Reset rời để dành trọn không gian cho Card EQ trung tâm (`Đo gu A/B` & **`AI & Preset`** tách ngay dưới Header; toàn bộ Preset có sẵn kiểu Wavelet nằm gọn thành danh sách cuộn dọc bên trong popup **`AI & Preset`**; `Nhạc máy` và `Ứng dụng ngoài` gom vào **Ngăn kéo Trình phát** mở từ Mini Player).
- **Phân cấp Hero & Thẻ đang chọn nổi bật:**
  - **Tầng trên (Hero Showcase — ngoài Sheet):** Nằm chung không gian với logo `SOUNDIFF`, bên trái hiển thị trạng thái `ĐÃ KẾT NỐI · AUTO-EQ` (bản EN: `CONNECTED · AUTO-EQ`, chuyển thành `ORIGINAL` khi tắt công tắc), tên tai nghe cỡ lớn (`27sp`, thoáng toàn chiều ngang không kẹp pill dB thừa), bên phải cân giữa là **công tắc Bật/Tắt EQ tối giản không nền**; ở giữa là **ảnh minh họa sản phẩm tách nền sẵn (`PNG` trong suốt theo từng mẫu tai nghe, `object-fit: contain` + `drop-shadow`, không đóng khung viền cứng, đặt nổi trực tiếp trên 2 vòng sóng chuyển động nhẹ)** và cụm **Môi trường nghe (`MÔI TRƯỜNG NGHE`):** 4 nút kính mờ tối giản chỉ gồm Icon + Tên (*Tùy chỉnh [dùng EQ từ Tab 2], Ban đêm, Ngoài phố, FPS*). Khi tắt công tắc về `ORIGINAL`, thẻ Profile đang bật đổi sang màu xám mờ nhẹ & khóa tùy chỉnh.
  - **Tầng dưới (Asymmetric Wave Finder Sheet):** Mép trên uốn 1 nhịp sóng tự nhiên bất đối xứng (lên rồi xuống lệch tâm, bỏ thanh gạch ngang `-` vì đã có nút mũi tên lên/xuống); mặc định thu gọn với ô **Tìm & đổi tai nghe khác (34)** + Mini Player + Đảo đáy; khi bung mở nổi lên trên lớp nền làm mờ nhẹ `blur(4px)` để tìm kiếm, lọc và sắp xếp toàn bộ 34 tai nghe.
  - **Thẻ đang chọn:**
    - Ở **Tab 1 (Danh sách tai nghe)**: Phủ **Gradient Đồng Bronze**, viền sáng mảnh kèm hào quang nhẹ (`selRim`) + **pill `Đang dùng` kèm icon sóng động (`miniWave`)**.
    - Ở **Tab 3 (Kho lưu Preset)**: Nhận diện thị giác cao mà **không cần chữ `"Đang áp"`** và không chiếm chỗ tên bài bên phải — dùng **Gradient Đồng Bronze + thanh chỉ dấu dọc sáng mép trái** kết hợp **đổi icon bên trái (vị trí icon đám mây/máy) thành icon sóng âm động (`miniWave`)**, đồng thời **icon bên trái tên Thư mục tai nghe chứa preset đang bật cũng đổi thành icon sóng âm & tô viền điểm nhấn** để nhận diện ngay cả khi thư mục đang thu gọn.
  - **Nhịp điệu bo góc:** Wave Finder Sheet & Modal lượn sóng `32px`, Card nổi Tab 2–3 `22px`, Monitor EQ `15px`, Nút/Tìm kiếm `12px`, Segmented Pill & Đảo đáy `999px`.
- **Tương tác Vuốt, Đảo điều hướng & Lớp Animation bổ sung (Motion-Ready):**
  - **Light Mode (không dùng đen gắt):** Nền gradient xám-kem dịu `#F8F6F2 -> #E8E4DB` phủ đường đồng mức sóng động cả trên & dưới, Sheet & Card nổi màu **Trắng tinh `#FFFFFF`**, chữ chính màu xám than dịu `#34322F`, nút Môi trường nghe dùng **xám kính mờ trong suốt (`rgba(58,54,49,0.08)` + `blur`)**, và **Đảo đáy màu Xám kính mờ trong suốt (`rgba(96,91,84,0.16)` + `blur(16px)` + viền mảnh `1px rgba(58,54,49,0.12)`)** hòa dịu vào nền kem; tab đang chọn nổi màu Đồng Bronze `#A77962` (icon & chữ trắng).
  - **Dark Mode (cam nâu trầm dịu, dễ nhìn lâu trên nền tối):** Nền gradient `#24262E -> #0F1015` phủ đường đồng mức `rgba(214,186,160,0.10)`, Finder Sheet `#1A1C23`, Card nổi `#1F222A` (viền mảnh `1px rgba(255,255,255,0.11)`), tông cam nâu trầm dịu mắt **Matte Copper-Bronze (`#B8866C`)**, thẻ đang chọn **Gradient `#9C6E58 -> #7C5442`** (không chói gắt trên nền đen), và **Đảo đáy màu Smoke Slate trong suốt (`rgba(42,44,52,0.72)` + `blur(16px)`, viền mảnh `1px rgba(255,255,255,0.14)`)**.
  - **Đồ thị & Animation:** Đường cong EQ SVG ở Tab 2 uốn lượn theo thời gian thực; logo sóng âm & badge thẻ đang chọn nhịp theo trạng thái phát; ảnh PNG bồng bềnh (`ObjectAnimator`) và `BottomSheetBehavior` cho Wave Finder Sheet.
  - Vuốt lên/xuống Finder Sheet ở Tab 1; vuốt ngang 3 Tab (`ViewPager2`); vuốt ngang trên Card EQ để chuyển **Cơ bản ↔ Nâng cao**; vuốt ngang Mini Player đổi bài & chạm/kéo lên mở ngăn kéo Nhạc máy/Ứng dụng ngoài.
- **Đa ngôn ngữ (Tiếng Việt / English):** Thanh Top Bar góc phải đặt **icon chuyển ngôn ngữ `VI` / `EN`** ngay cạnh nút chuyển Light/Dark, đồng bộ toàn bộ giao diện (trạng thái, môi trường nghe, tìm kiếm, EQ, Đo gu A/B, AI Gợi ý, Preset & Toast); trên Android triển khai qua `res/values/strings.xml` + `res/values-en/strings.xml` (`AppCompatDelegate.setApplicationLocales`).
- **Typography (Digital Geometric):** **`Space Grotesk`** (`600–700`, vuông bo góc nhẹ) cho tiêu đề `SOUNDIFF`, tên tai nghe và số dB lớn (`34sp`); **`JetBrains Mono`** (`500–700`) cho thông số kỹ thuật số `Hz`, chip dB, giờ hệ thống, badge `VI/EN` và mã chia sẻ; **`Inter`** cho nhãn nội dung tiếng Việt & tiếng Anh.
- **Quy tắc trạng thái rỗng / lỗi (Empty & Error States):**
  - Mất mạng khi mở Tab 1 -> tự nạp từ `assets/autoeq_headphones.json`, hiện badge nhỏ *"Đang dùng dữ liệu offline"*.
  - Từ chối quyền `RECORD_AUDIO` -> ẩn cột sóng nhạc thật (hoặc hiện thanh tĩnh), nhạc & EQ vẫn chạy bình thường.
  - Đang phát bằng loa ngoài -> hiện banner nhắc *"Đang phát loa ngoài — Hãy đeo tai nghe để nghe đúng Auto-EQ"*.

---

## 3. Đặc tả Chi tiết 8 Trạng thái Màn hình & Luồng Hoạt động

### Màn hình 1 & 2 — Tab 1: Hero Tai nghe Chính + Ngăn kéo Vuốt lên Tìm 34 Tai nghe (`fragment_device.xml`)
- **Thành phần UI:**
  1. **Tầng Hero Showcase (phía trên, ngoài Sheet):** Nằm liền mạch cùng chữ `SOUNDIFF`, bên trái hiển thị trạng thái `ĐÃ KẾT NỐI · AUTO-EQ` (`ĐÃ KẾT NỐI · ORIGINAL` khi tắt EQ) + tên tai nghe thoáng hết chiều ngang, bên phải cân giữa là **công tắc gạt Bật/Tắt EQ (không nền, trượt mượt)**; **ảnh từng tai nghe tách nền sẵn (PNG trong suốt không khung viền cứng) nổi trên vòng sóng âm** và cụm **4 Chế độ Profile nghe** (*Tùy chỉnh [lấy từ Tab 2], Ban đêm, Ngoài phố, FPS* — tối giản chỉ Icon + Tên; khi công tắc đang tắt thì nút đang chọn chuyển xám mờ nhẹ & khóa tùy chỉnh).
  2. **Tầng Finder Sheet (ở đáy, tràn 2 cạnh `BottomSheet`):** Mặc định thu gọn chỉ gồm thanh **"Tìm & đổi tai nghe khác (34 mẫu)"**, Mini Player (kèm **thanh tua seekbar** & giữ nguyên tên bài hát khi đổi VI/EN) và Đảo đáy xám kính mờ trong suốt; khi bung mở sẽ **đổ mờ `blur` toàn bộ phần nền & Hero Showcase phía sau**, hiển thị ô tìm kiếm, nút **sắp xếp A–Z**, chip phân loại (`Tất cả`, `Nhét tai`, `TWS`, `Chụp tai`) và danh sách 34 tai nghe (`RecyclerView`, tên dài rút gọn `...` không đè badge `Đang dùng`, nút **`Chọn`** bọc pill nhạt).
- **Luồng thao tác:**
  - Chọn 1 tai nghe -> nạp thẳng `to5BandGains()` vào `proOffsets`/`basicOffsets` trong `EqStateHolder` (ở chế độ `Tùy chỉnh`) để thanh trượt Tab 2 khớp trực tiếp đường cong tai nghe, lưu `my_headphone_id` vào `SharedPreferences`, hiển thị Toast *"Đã áp dụng Auto-EQ cho [Tên]"*.
  - Bấm chọn Ngữ cảnh -> chuyển giữa `Tùy chỉnh` (dùng trực tiếp thanh trượt Tab 2) và 3 Profile tự động (`Ban đêm`, `Ngoài phố`, `FPS` dùng `bandsForContext` theo graph gốc từng tai nghe, khóa chỉnh tay ở Tab 2 kèm banner *"Mở Tùy chỉnh"*).

### Màn hình 3 — Tab 2 (Cơ bản): Bộ xử lý EQ Trực quan (`fragment_eq.xml`)
- **Thành phần UI (rộng thoáng hơn nhờ gộp Bypass thành công tắc góc phải trên):**
  1. Header trực tiếp trên nền Studio: Bên trái là trạng thái (`MÔI TRƯỜNG · ...` hoặc `ĐANG NGHE · ORIGINAL`) + tên tai nghe; góc phải là **công tắc Bật/Tắt EQ (cùng tọa độ với Tab 1)**; ngay dưới là cặp nút **"Đo gu A/B"** + **"AI & Preset"**, dành trọn chiều cao còn lại cho **1 EQ Card trung tâm thật thoáng** (khi tắt công tắc, Card EQ mờ xám & khóa kéo).
  2. **1 EQ Card trung tâm duy nhất** chứa:
     - **Đồ thị đường cong EQ (`EQ Curve Monitor`)** vẽ **3 điểm** ở Cơ bản (và **5 điểm `60..14kHz`** khi chuyển sang Nâng cao).
     - **Chỉ số dB lớn cập nhật động theo dải đang chạm/kéo** (`ĐANG CHỈNH · ÂM TRẦM / ÂM TRUNG / ÂM CAO`) kèm công tắc gọn `Cơ bản | Nâng cao` (`Basic | Pro` ở bản EN).
     - 3 thanh kéo căn giữa cân đối có vạch mốc giữa `0 dB`: **Âm trầm (`60–250Hz`)**, **Âm trung (`500Hz–2k`)**, **Âm cao (`4–8kHz`)**.

### Màn hình 3b — Tab 2 (Nâng cao): Bảng EQ Chi tiết (`fragment_eq.xml` - chế độ Nâng cao)
- **Thành phần UI:** Giữ nguyên Header, đồ thị đường cong **5 điểm** & Bottom Dock (Mini Player có seekbar & Đảo đáy); bên trong Card EQ hiển thị:
  1. **5 thanh kéo tần số (`60 / 230 / 910 / 3.6k / 14k`)** đồng bộ hai chiều với 3 thanh Cơ bản + nút **Auto Negative EQ (0 dB)** tự hạ đỉnh dương về ngưỡng trần `0.0 dB` chống vỡ tiếng.
  2. Thanh **Tăng âm trầm** (`Bass Boost`, `0..100%`) và **Âm thanh vòm** (`Virtualizer`, `0..100%`), chạy qua `DynamicsProcessing` (API 28+) có **Auto Makeup Gain (`setInputGainAllChannelsTo`)** giữ độ lớn đồng đều khi bật/tắt EQ kèm **Limiter (`-0.1 dB`, `ratio 10:1`)**.
  3. Mục **"Nhạc máy"** và công tắc **"Ứng dụng ngoài (Hướng 1 — Session 0)"** được gom gọn trong **Ngăn kéo Trình phát** (mở từ Mini Player, tự tạm dừng nhạc mẫu khi bật và khởi chạy `EqForegroundService` giữ `audioSessionId = 0`).
- **Luồng đồng bộ:** Ở `Tùy chỉnh`, kéo Cơ bản hay Nâng cao đều cập nhật trực tiếp lên `proOffsets` (không cộng ngầm thêm lớp `base * 0.5`). Khi đang bật Profile tự động, khu vực thanh trượt tự làm mờ/khóa và hiện banner chuyển nhanh về `Tùy chỉnh`.

### Màn hình 4 — Trắc nghiệm Đo gu A/B 10 bước (`activity_sound_test.xml`)
- **Thành phần UI:** Thanh tiến độ **10 bước (`1/10 -> 10/10`)** phủ đủ các dải *Sub-Bass 60Hz, Mid-Bass 230Hz, Warmth, Vocal 910Hz, Clarity 3.6kHz, Sibilance 6–8kHz, Air 14kHz, Soundstage, V-Shape, Tilt*, tiêu đề bước, **1 nút Play/Pause duy nhất**, 2 thẻ **`A` và `B`**, kèm thanh kéo & nút **`-1.0 dB` / `+1.0 dB`** cho Mẫu B trong khoảng **`-12.0..+12.0 dB`** phát qua **`SoundTestAudioPlayer` độc lập** (có Auto Makeup Gain và tự động bypass Session 0 khi mở màn hình).
- **Luồng xử lý:**
  - Chọn A hoặc B (tinh chỉnh mức B `-12..+12 dB`), bấm *Áp dụng* ở bước `10/10` -> **ghi đè sạch** cấu hình vào cả 3-band & 5-band `EqStateHolder` (tự chuyển về `Tùy chỉnh`) và quay về Tab 2.

### Màn hình 5 — Popup `AI & Preset` (`dialog_ai_preset.xml`)
- **Thành phần UI:** Ô nhập mô tả tiếng Việt/EN có nút Gửi, **3 chip Tình trạng phần cứng (`Nguyên bản (Zin)` / `Mất lưới lọc / Mod` / `Eartips Foam`)**, **4 chip gợi ý bấm nhanh thích ứng theo tai nghe & môi trường (`AiPromptContext`)**, danh sách dọc 8 Preset kiểu Wavelet, khung **Preset nền AI vừa khớp + badge `Gemini AI` / `Offline` + bảng so sánh 5 dải dB Trước -> Sau (đối chiếu đúng với `baselineGainsDb` của preset nền hoặc `EQ hiện tại`) + lời giải thích đồng bộ dấu `+/-`**, nút **"Gợi ý khác"**, nút **"Áp dụng"**.
- **Luồng xử lý:** Gọi Gemini REST API (`gemini-4-hydrogen`, tự dự phòng `gemini-3.5-flash-lite` khi bận/404/429) đọc key từ Firestore `appConfig/ai` (hoặc `local.properties`), lấy JSON (`basePresetId`, `adjustmentsDb` trong `[-8, +8]` dB, `explanation`); nếu mất mạng/lỗi -> tự động fallback về bộ từ khóa Offline (có tính thêm bù trừ `HardwareModTag`). Người dùng cũng có thể chọn trực tiếp Preset trong danh sách dọc rồi bấm *Áp dụng*.

### Màn hình 6 — Tab 3: Kho lưu & Đồng bộ Cloud (`fragment_presets.xml`)
- **Thành phần UI:**
  1. Khối **Đồng bộ Trực tuyến**: Hiển thị `Sync Code` (kèm chú thích **"Mã đồng bộ không cần tài khoản"**), bấm nút Sửa mở **popup nhập mã mới**, ô nhập dùng chung cho cả **Mã chia sẻ 6 ký tự** (tải 1 preset) và **Mã đồng bộ tổng** (khôi phục toàn bộ kho cấu hình của thiết bị đó).
  2. Nút **"+ Lưu cấu hình hiện tại"** dùng **tông màu Xám mờ kính (`backdrop-filter: blur`)** (không trùng màu Đồng Bronze của thẻ đang chọn).
  3. Danh sách Preset gom vào **Folder theo từng tai nghe** (bấm vào để xổ/thu gọn): cấu hình đang áp dụng được nhận diện bằng **nền Gradient Đồng Bronze + thanh chỉ dấu dọc sáng mép trái + icon sóng âm động đặt bên trái (thay vị trí icon đám mây/máy để rộng chỗ cho tên, bỏ chữ `"Đang áp"`)**; đồng thời **Folder chứa cấu hình đang bật cũng hiển thị icon sóng âm bên trái tên thư mục** để nhận biết ngay khi thu gọn. Chọn áp dụng **giữ nguyên ở Tab 3** (không nhảy về Tab 2), chia sẻ mã 6 ký tự chữ+số ngẫu nhiên, bấm xóa hiện **popup xác nhận Xóa / Hủy**.

### Màn hình 7 — Popup Lưu & Chia sẻ Mã (`dialog_save_sync.xml`)
- **Thành phần UI:** Ô nhập tên preset, **1 công tắc "Đồng bộ đám mây & tạo mã chia sẻ"** (khi Bật mới hiển thị **Mã chia sẻ 6 ký tự** ngẫu nhiên + nút Copy mã; khi Tắt thì ẩn mã chia sẻ), và **1 nút duy nhất "Lưu cấu hình"** ở đáy.

---

## 4. Kiến trúc Công nghệ Tóm tắt

- **Frontend Mobile:** Kotlin, Android SDK, XML + ViewBinding, `BottomNavigationView`, `RecyclerView`.
- **Xử lý Âm thanh:** `MediaPlayer` (1 instance giữ `audioSessionId`), `DynamicsProcessing` (API 28+ / Android 9+, 5 dải Post-EQ + Limiter chống méo) tự động dự phòng `Equalizer` cho Android 8 (API 26–27) hoặc thiết bị không hỗ trợ, `BassBoost`, `Virtualizer`, `Visualizer`, `AudioManager`.
- **Backend & Cloud:** Firebase Cloud Firestore (`headphones`, `cloud_presets`), Firebase Anonymous Authentication.
- **Lưu trữ Local:** `SharedPreferences` + JSON (`Gson`).
- **AI Advisor:** Gemini API (HTTP REST + Structured JSON) + Rule-based Keyword Fallback offline.
