# BẢN MÔ TẢ CHI TIẾT ỨNG DỤNG & LUỒNG HOẠT ĐỘNG (`APP_SPEC`)

**Tên ứng dụng:** **SOUNDIFF** (*Smart Auto-EQ*) — Ứng dụng Tối ưu Âm thanh Cá nhân hóa cho Tai nghe Giá rẻ  
**Môn học:** Phát triển Ứng dụng cho các Thiết bị Di động (INT1449)  
**Nền tảng:** Android Native (Kotlin, XML + ViewBinding, minSdk 26 / khuyến nghị nâng cấp AudioFX API 28+)  
**Giao diện mẫu (Figma Import):** [soundiff-figma-board.html](../ui-mockup/soundiff-figma-board.html) (16 Frames Light & Dark) · [soundiff-interactive.html](../ui-mockup/soundiff-interactive.html) (Bản bấm thử tương tác)

---

## 1. Phạm vi Sản phẩm (In-Scope / Out-of-Scope)

| Trong phạm vi (In-Scope — Phải làm) | Ngoài phạm vi (Out-of-Scope — Không làm) |
| :--- | :--- |
| Mở app dùng ngay, **không bắt buộc Đăng nhập / Đăng ký** (chạy ngầm Firebase Anonymous Auth lấy `ownerUid`) | Không làm màn hình Login/Register/OTP, không làm mạng xã hội feed/comment |
| Kho **34 mẫu tai nghe phổ biến** (AutoEq 10-band) đọc từ Firestore + fallback offline từ `assets/` | Không thu thập/crawl live từ web ngoài trong lúc chạy app |
| Tìm kiếm, lọc theo loại (`Nhét tai`, `TWS`, `Chụp tai`), lưu tai nghe mặc định (`SharedPreferences`) | Không tự động đo tai nghe bằng micro |
| **4 Chế độ Ngữ cảnh:** *Bình thường, Đêm khuya, Ngoài đường, Gaming FPS* | Không dùng cảm biến GPS/Camera để tự đoán ngữ cảnh |
| Trình phát **3–4 bài nhạc mẫu (`res/raw/`)** + nút **Chọn nhạc MP3/FLAC từ máy** (`GetContent("audio/*")`) | Không tích hợp API nghe nhạc trực tuyến của Spotify/Zing MP3 |
| Bảng EQ 2 chế độ hiển thị: **Cơ bản (3 cần)** và **Nâng cao (5 hoặc 10 cần + BassBoost + Virtualizer)** | Không làm EQ >10 dải (15–31 band) |
| Nút so sánh tức thì **Âm gốc ↔ Auto-EQ** + **Visualizer** (kèm xin quyền `RECORD_AUDIO`) | Không can thiệp mặc định toàn hệ thống ở bản MVP (chỉ thêm công tắc *Ứng dụng ngoài / Thử nghiệm* nếu còn dư thời gian) |
| **Trắc nghiệm Đo gu A/B 3 bước** (*Bass -> Mid -> Treble*) | — |
| **Trợ lý AI chỉnh EQ** (Gemini API trả JSON + bộ từ khóa offline dự phòng) | Không tự huấn luyện model Deep Learning riêng |
| Lưu Preset cá nhân trên máy + **Đồng bộ Cloud (`Sync Code`)** + **Chia sẻ (`Share Code` 6 ký tự)** qua Firestore | Không làm thanh toán hay quảng cáo |

---

## 2. Quy chuẩn Giao diện (Design System cho Figma & XML — Phong cách Soft Tactile Borderless)

- **Kích thước Frame thiết kế:** `360 x 800 px` (Android Compact), khóa hướng màn hình dọc (`portrait`).
- **Ngôn ngữ thiết kế:** **Soft Stone Studio** kết hợp **Hero Showcase + Asymmetric Wave Finder Sheet ở Tab 1** và **Thẻ nổi tối giản ở Tab 2 & Tab 3**:
  - Chữ **`SOUNDIFF` cỡ lớn (`24sp`, `Space Grotesk` Bold, nét vuông bo góc nhẹ, bỏ dòng phụ)** đi kèm **icon sóng âm thanh 5 vạch (`soundwave`)** bên trái, đứng trực tiếp trên nền Studio phủ họa tiết **đường đồng mức âm học khắp cả nửa trên và nửa dưới (`Topographic Contours`)**.
  - Chỉ **Tab 1 dùng Finder Sheet uốn lượn sóng bất đối xứng rõ nét (`32px`, Asymmetric Wave Bottom Sheet)** cho riêng mục tìm kiếm & đổi tai nghe khác (34 mẫu).
  - **Tab 2 (`Âm thanh`) & Tab 3 (`Kho lưu`)** đặt thông tin tên tai nghe / Sync trực tiếp lên nền Studio (không bọc card thừa), gom trọn trình điều chỉnh EQ + đồ thị đường cong + 2 nút `Đo gu A/B` & `AI Chỉnh` vào **1 EQ Card trung tâm duy nhất**.
- **Phân cấp Hero & Thẻ đang chọn nổi bật:**
  - **Tầng trên (Hero Showcase — ngoài Sheet):** Nằm chung không gian với logo `SOUNDIFF`, hiển thị trạng thái `ĐÃ KẾT NỐI · AUTO-EQ` (bản EN: `AUTO-EQ · CONNECTED`), tên tai nghe cỡ lớn (`27sp`), pill `+3.5 dB`, **khung ghép ảnh tai nghe PNG tách nền (`1:1`, `~182dp`)** và cụm **Môi trường nghe (`MÔI TRƯỜNG NGHE`):** 4 nút kính mờ xám trong suốt (*Chuẩn, Ban đêm, Ngoài phố, FPS*) để phân biệt rõ với *Kho lưu* ở Tab 3.
  - **Tầng dưới (Asymmetric Wave Finder Sheet):** Mép trên uốn 1 nhịp sóng tự nhiên bất đối xứng (lên rồi xuống lệch tâm, bỏ thanh gạch ngang `-` vì đã có nút mũi tên lên/xuống); mặc định thu gọn với ô **Tìm & đổi tai nghe khác (34)** + Mini Player + Đảo đáy; vuốt lên hoặc chạm nút mũi tên/ô tìm kiếm để bung toàn bộ danh sách 34 tai nghe.
  - **Thẻ đang chọn:** Phủ **Gradient Đồng Bronze (`#BA886F -> #9E6E57`)** + **viền sáng mảnh kèm hào quang nhẹ (`selRim`)** + **icon sóng động (`miniWave`)** trong pill `Đang dùng` / `Đang áp` để nhận diện tức thì.
  - **Nhịp điệu bo góc:** Wave Finder Sheet & Modal lượn sóng `32px`, Card nổi Tab 2–3 `22px`, Monitor EQ `15px`, Nút/Tìm kiếm `12px`, Segmented Pill & Đảo đáy `999px`.
- **Tương tác Vuốt, Đảo điều hướng & Lớp Animation bổ sung (Motion-Ready):**
  - **Light Mode (không dùng đen gắt):** Nền gradient xám-kem dịu `#F8F6F2 -> #E8E4DB` phủ đường đồng mức cả trên & dưới, Sheet & Card nổi màu **Trắng tinh `#FFFFFF`**, chữ chính màu xám than dịu `#34322F`, nút Môi trường nghe dùng **xám kính mờ trong suốt (`rgba(58,54,49,0.08)` + `blur`)**, và **Đảo đáy màu Xám kính mờ trong suốt (`rgba(96,91,84,0.16)` + `blur`)** với tab đang chọn nổi màu Đồng Bronze `#A77962`.
  - **Dark Mode:** Nền gradient `#212328 -> #0B0C0E` phủ đường đồng mức `rgba(229,210,190,0.09)`, Finder Sheet `#18191D`, Card nổi `#1D1E23` (viền mảnh `1px rgba(255,255,255,0.09)`), và **Đảo đáy màu Smoke Slate trong suốt (`rgba(42,44,50,0.72)` + `blur`, viền mảnh `1px rgba(255,255,255,0.14)`)**.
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

### Màn hình 1 & 2 — Tab 1: Hero Tai nghe Chính + Ngăn kéo Vuốt lên Tìm 34 Tai nghe (`m1_fragment_device.xml`)
- **Thành phần UI:**
  1. **Tầng Hero Showcase (phía trên, ngoài Sheet):** Nằm liền mạch cùng chữ `SOUNDIFF`, hiển thị trạng thái `Auto-EQ · Đã kết nối`, tên tai nghe, pill `+3.5 dB`, **khung ảnh tai nghe PNG tách nền cỡ lớn ở trung tâm** và cụm **4 Chế độ Môi trường nghe** (*Chuẩn, Ban đêm, Ngoài phố, FPS*).
  2. **Tầng Finder Sheet (ở đáy, tràn 2 cạnh `BottomSheet`):** Mặc định thu gọn chỉ gồm thanh **"Tìm & đổi tai nghe khác (34 mẫu)"**, Mini Player và Đảo đáy; khi vuốt lên hoặc chạm vào sẽ bung ô tìm kiếm, chip phân loại (`Tất cả`, `Nhét tai`, `TWS`, `Chụp tai`) và danh sách 34 tai nghe (`RecyclerView`).
- **Luồng thao tác:**
  - Chọn 1 tai nghe -> cập nhật `baseHeadphoneBands` trong `EqStateHolder`, lưu `my_headphone_id` vào `SharedPreferences`, hiển thị Toast *"Đã áp dụng Auto-EQ cho [Tên]"*.
  - Bấm chọn Ngữ cảnh -> cập nhật `contextOffset` trong `EqStateHolder` -> tự động áp dụng vào `AudioEngine` đang phát.

### Màn hình 3 — Tab 2 (Cơ bản): Bộ xử lý EQ Trực quan (`m2_fragment_eq.xml`)
- **Thành phần UI (giảm số lượng thẻ, không bị loạn ở đáy):**
  1. Header trực tiếp trên nền Studio (giống Tab 1 nhưng gọn hơn): Ngữ cảnh, tên tai nghe, nút Reset và thanh chọn **Âm gốc ↔ Auto-EQ** để nghe đối chiếu trước/sau.
  2. **1 EQ Card trung tâm duy nhất** chứa:
     - **Đồ thị đường cong EQ (`EQ Curve Monitor`)** kèm mốc `60Hz..14kHz` và vạch chuẩn `0 dB`.
     - Chỉ số nổi bật `+3.5 dB Trầm` kèm công tắc gọn `Cơ bản | Nâng cao` (`Basic | Pro` ở bản EN).
     - 3 thanh kéo có vạch mốc giữa `0 dB`: **Âm trầm (`60–250Hz`)**, **Âm trung (`500Hz–2k`)**, **Âm cao (`4–8kHz`)**.
     - Hàng công cụ tích hợp ở chân Card EQ: **"Đo gu A/B"** và **"AI Chỉnh"** (tách khỏi cụm Mini Player & Đảo đáy).

### Màn hình 3b — Tab 2 (Nâng cao): Bảng EQ Chi tiết (`m2_fragment_eq.xml` - chế độ Nâng cao)
- **Thành phần UI:** Giữ nguyên Header & thanh `Âm gốc ↔ Auto-EQ` + Bottom Dock (Mini Player & Đảo đáy) đồng nhất kích thước với chế độ Cơ bản; bên trong **1 EQ Card duy nhất** bung ra:
  1. **5 thanh kéo tần số dọc (`60 / 230 / 910 / 3.6k / 14k`)** hiển thị rõ mốc `Hz` và giá trị `dB`.
  2. Thanh **Tăng âm trầm** (`Bass Boost`, `0..100%`) và **Âm thanh vòm** (`Virtualizer`, `0..100%`).
  3. Thanh công cụ tích hợp ở đáy card: nút **"Nhạc máy"** và công tắc **"Ứng dụng ngoài"** (tự tạm dừng nhạc mẫu khi bật).
- **Luồng đồng bộ:** Kéo ở Cơ bản hay Nâng cao đều cập nhật chung vào `userAdjustOffset` của `EqStateHolder`.

### Màn hình 4 — Trắc nghiệm Đo gu A/B 3 bước (`m2_activity_sound_test.xml`)
- **Thành phần UI:** Thanh tiến độ (`1/3 -> 3/3`), tiêu đề bước, **Thanh phát nhạc thử tương ứng từng dải tần** (`Bước 1: Nhạc điện tử Bass · 60Hz`, `Bước 2: Bolero Giọng Ca Ấm · 910Hz`, `Bước 3: Acoustic Đêm Tĩnh · 3.6kHz` kèm Play/Pause), 2 thẻ lớn **Mẫu A** và **Mẫu B** có sóng âm động, đồng hồ chênh lệch `dB` và nút **Tiếp tục / Áp dụng**.
- **Luồng xử lý:**
  - Bước 1 (Bass): Chọn B -> `+3.0 dB` ở `60Hz`, `+1.5 dB` ở `230Hz`.
  - Bước 2 (Mid): Chọn B -> `+2.5 dB` ở `910Hz`.
  - Bước 3 (Treble): Chọn B -> `+3.0 dB` ở `3.6kHz` và `14kHz` (nếu chọn A ở bước nào thì giữ nguyên `+0 dB` ở bước đó).
  - Bấm *Áp dụng* -> cộng kết quả vào `userAdjustOffset` và quay về Tab 2.

### Màn hình 5 — Popup Trợ lý AI Chỉnh EQ (`m2_dialog_ai_advisor.xml`)
- **Thành phần UI:** Ô nhập mô tả tiếng Việt, 3–4 chip gợi ý bấm nhanh (*"Nghe EDM bass căng"*, *"Giọng hát đỡ chói"*, *"Nghe lâu êm tai"*), nút **"Tạo cấu hình"**, khung hiển thị giải thích của AI, nút **"Áp dụng"**.
- **Luồng xử lý:** Gọi Gemini API lấy JSON (`adjustmentsDb` giới hạn `[-8, +8]` dB + `explanation`); nếu mất mạng hoặc lỗi JSON -> chạy ngay bộ từ khóa offline trong `AiEqAdvisor.kt`.

### Màn hình 6 — Tab 3: Kho Preset Cá nhân & Đồng bộ Cloud (`m3_fragment_cloud.xml`)
- **Thành phần UI:**
  1. Khối **Đồng bộ Cloud**: Hiển thị/đổi `Sync Code` cá nhân + ô nhập `Share Code` (6 ký tự) kèm nút **"Tải Preset"**.
  2. Nút nổi bật **"Lưu cấu hình hiện tại"** (mở Màn hình 7).
  3. Danh sách Preset (`Local` & `Cloud` đồng bộ real-time): tên preset, tên tai nghe, nút **Áp dụng**, nút **Chia sẻ mã**, nút **Đổi tên / Xóa** (chỉ hiện nút xóa Cloud nếu `ownerUid` trùng máy hiện tại).

### Màn hình 7 — Popup Lưu & Chia sẻ Mã (`m3_dialog_save_sync.xml`)
- **Thành phần UI:** Ô nhập tên preset, checkbox **"Đồng bộ lên Cloud để chia sẻ"**, hiển thị **Mã chia sẻ 6 ký tự** (vd `EQ4821`) + nút **Copy mã**, nút **Lưu**.

---

## 4. Kiến trúc Công nghệ Tóm tắt

- **Frontend Mobile:** Kotlin, Android SDK, XML + ViewBinding, `BottomNavigationView`, `RecyclerView`.
- **Xử lý Âm thanh:** `MediaPlayer` (1 instance giữ `audioSessionId`), `Equalizer` (Phase 1) / `DynamicsProcessing` (Phase 2, API 28+), `BassBoost`, `Virtualizer`, `Visualizer`, `AudioManager`.
- **Backend & Cloud:** Firebase Cloud Firestore (`headphones`, `cloud_presets`), Firebase Anonymous Authentication.
- **Lưu trữ Local:** `SharedPreferences` + JSON (`Gson`).
- **AI Advisor:** Gemini API (HTTP REST + Structured JSON) + Rule-based Keyword Fallback offline.
