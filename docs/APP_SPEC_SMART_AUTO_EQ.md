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
| Tìm kiếm, lọc theo loại (`In-ear`, `TWS`, `Chụp tai`), lưu tai nghe mặc định (`SharedPreferences`) | Không tự động đo tai nghe bằng micro |
| **4 Chế độ Ngữ cảnh:** *Bình thường, Đêm khuya, Ngoài đường, Gaming FPS* | Không dùng cảm biến GPS/Camera để tự đoán ngữ cảnh |
| Trình phát **3–4 bài nhạc mẫu (`res/raw/`)** + nút **Chọn nhạc MP3/FLAC từ máy** (`GetContent("audio/*")`) | Không tích hợp API nghe nhạc trực tuyến của Spotify/Zing MP3 |
| Bảng EQ 2 chế độ hiển thị: **Cơ bản (3 cần)** và **Nâng cao (5 hoặc 10 cần + BassBoost + Virtualizer)** | Không làm EQ >10 dải (15–31 band) |
| Nút so sánh tức thì **Gốc (Original) ↔ Nâng cấp (Enhanced)** + **Visualizer** (kèm xin quyền `RECORD_AUDIO`) | Không can thiệp mặc định toàn hệ thống ở bản MVP (chỉ thêm công tắc *Beta / Legacy Mode* nếu còn dư thời gian) |
| **Trắc nghiệm Đo gu A/B 3 bước** (*Bass -> Mid -> Treble*) | — |
| **Trợ lý AI chỉnh EQ** (Gemini API trả JSON + bộ từ khóa offline dự phòng) | Không tự huấn luyện model Deep Learning riêng |
| Lưu Preset cá nhân trên máy + **Đồng bộ Cloud (`Sync Code`)** + **Chia sẻ (`Share Code` 6 ký tự)** qua Firestore | Không làm thanh toán hay quảng cáo |

---

## 2. Quy chuẩn Giao diện (Design System cho Figma & XML — Phong cách Soft Tactile Borderless)

- **Kích thước Frame thiết kế:** `360 x 800 px` (Android Compact), khóa hướng màn hình dọc (`portrait`).
- **Ngôn ngữ thiết kế:** Clean Neutral Studio kết hợp **Hero Showcase + Finder Sheet ở Tab 1** và **Thẻ nổi gọn mắt (Modular Cards) ở Tab 2 & Tab 3**:
  - Chữ **`SOUNDIFF` cỡ lớn (`25sp`, `Space Grotesk` Bold, bỏ dòng phụ)** đứng chung trên nền Studio với vùng hiển thị tai nghe chính ở Tab 1.
  - Chỉ **Tab 1 dùng Finder Sheet tràn 2 cạnh chạm đáy (`28px 28px 0 0`)** cho riêng mục tìm kiếm & đổi tai nghe khác (34 mẫu).
  - **Tab 2 (`Âm thanh`) & Tab 3 (`Kho Preset`)** bỏ Sheet tràn viền, sử dụng các thẻ nổi tách lớp sạch gọn trên nền Studio.
- **Phân cấp Hero & Khung ghép ảnh PNG (Tab 1):**
  - **Tầng trên (Hero Showcase — ngoài Sheet):** Nằm chung không gian với logo `SOUNDIFF`, hiển thị trạng thái `Auto-EQ · Đã kết nối`, tên tai nghe cỡ lớn (`27sp`), pill `+3.5 dB`, **khung ghép ảnh tai nghe PNG tách nền (`1:1`, `~186dp`)** và **4 nút Ngữ cảnh ưu tiên icon** (*Thường, Đêm, Đường, FPS*).
  - **Tầng dưới (Finder Sheet — tràn 2 cạnh đáy):** Mặc định thu gọn với ô **Tìm & đổi tai nghe khác (34 mẫu)** + Mini Player + Đảo đáy; vuốt lên hoặc chạm ô tìm kiếm để bung toàn bộ danh sách 34 tai nghe.
  - **Thẻ đang chọn đảo màu Đồng Bronze `#A77962` chữ trắng** thay vì đen gắt.
  - **Nhịp điệu bo góc:** Finder Sheet `28px 28px 0 0`, Modal `26px`, Card nổi Tab 2–3 `20px`, Nút/Tìm kiếm `12px`, Segmented Pill & Đảo đáy `999px`.
- **Tương tác Vuốt, Đảo điều hướng & Lớp Animation bổ sung (Motion-Ready):**
  - **Light Mode:** Nền gradient xám-kem dịu `#F6F4F0 -> #E3DFD6`, Finder Sheet & Card nổi màu **Trắng tinh `#FFFFFF`**, và **Đảo đáy màu Đen than `#1E1F23`** nổi bật đồng nhất vị trí qua cả 3 Tab.
  - **Dark Mode:** Nền gradient `#212328 -> #0B0C0E`, Finder Sheet `#18191D`, Card nổi `#1D1E23` (viền mảnh `1px rgba(255,255,255,0.08)`), và **Đảo đáy màu Smoke Slate `#2A2C32`** (viền mảnh `1px rgba(255,255,255,0.12)`).
  - **Khả năng bồi thêm Animation trên Android:** Tách Hero Showcase khỏi Finder Sheet cho phép trượt `BottomSheetBehavior` / `MotionLayout` độc lập ở Tab 1, kết hợp ảnh PNG bồng bềnh (`ObjectAnimator`), hiệu ứng lò xo (`SpringAnimation`) khi chuyển Ngữ cảnh / Pill / Đảo đáy và thanh phổ âm nhảy theo nhạc (`Visualizer`).
  - Vuốt lên/xuống Finder Sheet ở Tab 1; vuốt ngang 3 Tab (`ViewPager2`); vuốt ngang trên Card EQ để chuyển **Cơ bản ↔ Nâng cao**; vuốt ngang Mini Player đổi bài & chạm/kéo lên mở ngăn kéo MP3/App ngoài.
- **Typography:** Font chữ chính `Inter` / `Roboto`, kết hợp **`Space Grotesk`** cho số dB lớn (`34–38sp Bold`) và **`JetBrains Mono`** cho thông số `Hz`, mã chia sẻ và thời gian.
- **Quy tắc trạng thái rỗng / lỗi (Empty & Error States):**
  - Mất mạng khi mở Tab 1 -> tự nạp từ `assets/autoeq_headphones.json`, hiện badge nhỏ *"Đang dùng dữ liệu offline"*.
  - Từ chối quyền `RECORD_AUDIO` -> ẩn cột sóng nhạc thật (hoặc hiện thanh tĩnh), nhạc & EQ vẫn chạy bình thường.
  - Đang phát bằng loa ngoài -> hiện banner nhắc *"Đang phát loa ngoài — Hãy đeo tai nghe để nghe đúng Auto-EQ"*.

---

## 3. Đặc tả Chi tiết 8 Trạng thái Màn hình & Luồng Hoạt động

### Màn hình 1 & 2 — Tab 1: Hero Tai nghe Chính + Ngăn kéo Vuốt lên Tìm 34 Tai nghe (`m1_fragment_device.xml`)
- **Thành phần UI:**
  1. **Tầng Hero Showcase (phía trên, ngoài Sheet):** Nằm liền mạch cùng chữ `SOUNDIFF`, hiển thị trạng thái `Auto-EQ · Đã kết nối`, tên tai nghe, pill `+3.5 dB`, **khung ảnh tai nghe PNG tách nền cỡ lớn ở trung tâm** và cụm **4 Chế độ Ngữ cảnh ưu tiên icon** (*Thường, Đêm, Đường, FPS*).
  2. **Tầng Finder Sheet (ở đáy, tràn 2 cạnh `BottomSheet`):** Mặc định thu gọn chỉ gồm thanh **"Tìm & đổi tai nghe khác (34 mẫu)"**, Mini Player và Đảo đáy; khi vuốt lên hoặc chạm vào sẽ bung ô tìm kiếm, chip phân loại (`Tất cả`, `In-ear`, `TWS`, `Chụp tai`) và danh sách 34 tai nghe (`RecyclerView`).
- **Luồng thao tác:**
  - Chọn 1 tai nghe -> cập nhật `baseHeadphoneBands` trong `EqStateHolder`, lưu `my_headphone_id` vào `SharedPreferences`, hiển thị Toast *"Đã áp dụng Auto-EQ cho [Tên]"*.
  - Bấm chọn Ngữ cảnh -> cập nhật `contextOffset` trong `EqStateHolder` -> tự động áp dụng vào `AudioEngine` đang phát.

### Màn hình 2 — Tab 2 (Cơ bản): Bộ xử lý EQ & Nhạc thử (`m2_fragment_eq.xml`)
- **Thành phần UI:**
  1. Header: Tên tai nghe đang dùng + Badge trạng thái đầu ra (*Tai nghe đã kết nối* / *Loa ngoài*).
  2. Khối trình phát nhạc: Tên bài đang phát, nút `Play/Pause`, `Next`, nút **"Chọn nhạc từ máy"**, dải sóng nhạc `Visualizer`.
  3. Hàng điều khiển nhanh: Công tắc to **Gốc (Original) ↔ Nâng cấp (Enhanced)** + Tab chuyển **Cơ bản | Nâng cao**.
  4. Cụm chỉnh tay (Chế độ Cơ bản): 3 thanh kéo lớn **Bass (`60–250Hz`)**, **Mid (`500Hz–2kHz`)**, **Treble (`4–8kHz`)**.
  5. 2 nút hành động: **"Đo gu A/B 3 bước"** và **"AI Gợi ý EQ"**, cùng nút **"Reset về chuẩn tai nghe"**.

### Màn hình 3 — Tab 2 (Nâng cao): Bảng EQ Chi tiết (`m2_fragment_eq.xml` - chế độ Pro)
- **Thành phần UI:** Giữ nguyên phần đầu của Màn hình 2, phần cụm chỉnh tay bung ra:
  1. **5 (hoặc 10) thanh kéo tần số** hiển thị rõ mốc `Hz` và giá trị `dB` hiện tại.
  2. Thanh **Bass Boost** (`0..1000`) và **Virtualizer** (`0..1000`).
  3. *(Tùy chọn Phase 2)* Công tắc **"Áp dụng cho app ngoài (Beta)"** + dòng lưu ý tắt *Dolby Atmos / Mi Sound*.
- **Luồng đồng bộ:** Kéo ở Cơ bản hay Nâng cao đều cập nhật chung vào `userAdjustOffset` của `EqStateHolder`.

### Màn hình 4 — Trắc nghiệm Đo gu A/B 3 bước (`m2_activity_sound_test.xml`)
- **Thành phần UI:** Thanh tiến độ (`Bước 1/3: Bass` -> `2/3: Mid` -> `3/3: Treble`), 2 thẻ lớn bấm chọn **Phương án A** (nhẹ/cân bằng) và **Phương án B** (tăng cường dải đang test), nút **Nghe thử** (phát trực tiếp nhạc mẫu kèm EQ tạm thời), nút **Tiếp tục / Áp dụng kết quả**.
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
