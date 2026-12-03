# BẢN MÔ TẢ CHI TIẾT ỨNG DỤNG & LUỒNG HOẠT ĐỘNG (`APP_SPEC`)

**Tên dự án:** Smart Auto-EQ — Ứng dụng Tối ưu Âm thanh Cá nhân hóa cho Tai nghe Giá rẻ  
**Môn học:** Phát triển Ứng dụng cho các Thiết bị Di động (INT1449)  
**Nền tảng:** Android Native (Kotlin, XML + ViewBinding, minSdk 26 / khuyến nghị nâng cấp AudioFX API 28+)  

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

## 2. Quy chuẩn Giao diện (Design System cho Figma & XML)

- **Kích thước Frame thiết kế:** `360 x 800 px` (Android Compact), khóa hướng màn hình dọc (`portrait`).
- **Bảng màu (Dark-mode Audio):**
  - Nền chính (`bg_primary`): `#121417`
  - Nền thẻ (`bg_card`): `#1E222A` (bo góc `12dp`–`16dp`)
  - Màu nhấn chính (`accent_primary`): `#FF6B35` (hoặc `#4ECDC4` cho nút/trạng thái phụ)
  - Chữ chính (`text_primary`): `#FFFFFF` | Chữ phụ (`text_secondary`): `#9CA3AF`
  - Trạng thái cảnh báo (`warning`): `#F59E0B` | Trạng thái lỗi/xóa (`danger`): `#EF4444`
- **Typography:** Font `Roboto` / `Inter` (`Title 20sp Bold`, `Section 16sp SemiBold`, `Body 14sp Regular`, `Caption 12sp`).
- **Quy tắc trạng thái rỗng / lỗi (Empty & Error States):**
  - Mất mạng khi mở Tab 1 -> tự nạp từ `assets/autoeq_headphones.json`, hiện badge nhỏ *"Đang dùng dữ liệu offline"*.
  - Từ chối quyền `RECORD_AUDIO` -> ẩn cột sóng nhạc thật (hoặc hiện thanh tĩnh), nhạc & EQ vẫn chạy bình thường.
  - Đang phát bằng loa ngoài -> hiện banner nhắc *"Đang phát loa ngoài — Hãy đeo tai nghe để nghe đúng Auto-EQ"*.

---

## 3. Đặc tả Chi tiết 7 Màn hình & Luồng Hoạt động

### Màn hình 1 — Tab 1: Tai nghe & Ngữ cảnh (`m1_fragment_device.xml`)
- **Thành phần UI:**
  1. Ô tìm kiếm theo tên tai nghe (`EditText` / `SearchView`).
  2. Hàng chip lọc: `Tất cả`, `In-ear`, `TWS`, `Chụp tai`.
  3. Thẻ nổi bật **"Tai nghe đang chọn"**: hiển thị tên tai nghe, loại và nguồn đo AutoEq (`oratory1990` / `crinacle`...).
  4. Cụm **4 nút Chế độ Ngữ cảnh**: *Bình thường*, *Đêm khuya*, *Ngoài đường*, *Gaming FPS*.
  5. Danh sách tai nghe (`RecyclerView`).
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
