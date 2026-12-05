# SOUNDIFF — Smart Auto-EQ (Android)

Ứng dụng Android tối ưu âm thanh cá nhân hóa cho tai nghe phổ thông/giá rẻ dựa trên dữ liệu chuẩn từ [AutoEq](https://autoeq.app/), hỗ trợ đo gu nghe cá nhân, chế độ ngữ cảnh, trợ lý AI chỉnh EQ và đồng bộ cấu hình qua Firebase Cloud Firestore.

> **Đồ án môn:** Phát triển Ứng dụng cho các Thiết bị Di động (**INT1449**) — Học viện Công nghệ Bưu chính Viễn thông (PTIT).

---

## Tính năng chính

1. **Kho 34 mẫu tai nghe AutoEq & Chế độ Ngữ cảnh (Tab 1):**
   - Tìm kiếm, lọc theo loại (`In-ear`, `TWS`, `Chụp tai`), lưu tai nghe mặc định trên máy.
   - Dự phòng offline hoàn toàn từ `assets/autoeq_headphones.json` khi mất mạng.
   - Chuyển nhanh 4 chế độ Profile nghe 1 chạm: *Tùy chỉnh (lấy từ Tab 2), Ban đêm, Ngoài phố, FPS*.
2. **Bộ xử lý EQ, Nhạc mẫu & Trợ lý AI (Tab 2):**
   - Trình phát nhạc mẫu nội bộ (`res/raw/`) + chọn file MP3/FLAC từ điện thoại, kèm cột sóng nhạc `Visualizer` và cảnh báo khi đang phát bằng loa ngoài.
   - 2 chế độ hiển thị: **Cơ bản (3 cần Bass – Mid – Treble)** và **Nâng cao (5–10 dải tần + BassBoost + Virtualizer)**.
   - Nút so sánh tức thì **Gốc (Original) ↔ Nâng cấp (Enhanced)**.
   - **Trắc nghiệm Đo gu A/B 5 bước** (*Sub-Bass 60Hz -> Vocal 910Hz -> Treble 3.6kHz -> Không gian 14kHz -> V-Shape*, tùy chỉnh nhanh `-1.0 / +1.0 dB`).
   - **Trợ lý AI chỉnh EQ:** Gợi ý cấu hình từ mô tả tiếng Việt (Gemini API + bộ từ khóa offline dự phòng).
3. **Kho Preset Cá nhân & Đồng bộ Cloud (Tab 3):**
   - Mở app dùng ngay không cần đăng nhập (dùng ngầm Firebase Anonymous Auth `ownerUid` để bảo vệ quyền xóa).
   - Lưu/sửa/xóa preset cá nhân trên máy (`SharedPreferences`).
   - Đồng bộ real-time đa thiết bị qua **Mã đồng bộ (`Sync Code`)** và chia sẻ nhanh cho bạn bè qua **Mã 6 ký tự (`Share Code`)**.

---

## Công nghệ sử dụng

- **Ngôn ngữ & UI:** Kotlin, Android SDK, XML + ViewBinding, Material Components.
- **Xử lý âm thanh:** `MediaPlayer`, `Equalizer` / `DynamicsProcessing` (API 28+), `BassBoost`, `Virtualizer`, `Visualizer`, `AudioManager`.
- **Cloud & Auth:** Firebase Cloud Firestore, Firebase Anonymous Authentication.
- **AI Advisor:** Gemini API (Structured JSON) + Rule-based Keyword Fallback offline.
- **Dữ liệu tham chiếu:** [jaakkopasanen/AutoEq](https://github.com/jaakkopasanen/AutoEq) (`10-band FixedBandEQ`).

---

## Cấu trúc thư mục hiện tại & dự kiến khi code Android

```text
smart-auto-eq/
├── README.md
├── CONTRIBUTING.md
├── .gitignore
├── data/
│   └── autoeq_headphones.json       # Dữ liệu 34 mẫu tai nghe trích từ AutoEq
└── docs/
    ├── APP_SPEC_SMART_AUTO_EQ.md    # Đặc tả chi tiết 7 màn hình & phạm vi sản phẩm
    └── CODE_DIVISION.md             # Phân chia file .xml / .kt cho 3 thành viên
```

Khi khởi tạo Android Studio Project vào thư mục này, cấu trúc source code sẽ tuân theo:
- `app/src/main/java/com/nhom/autoeq/common/` — `Models.kt`, `EqStateHolder.kt`, `FirebaseHelper.kt`
- `app/src/main/java/com/nhom/autoeq/member1_device/` — Giao diện & logic Tab 1 (`m1_`)
- `app/src/main/java/com/nhom/autoeq/member2_eq/` — Giao diện & logic Tab 2 + AudioFX + AI (`m2_`)
- `app/src/main/java/com/nhom/autoeq/member3_community/` — Giao diện & logic Tab 3 Cloud Sync (`m3_`)

---

## Hướng dẫn thiết lập & chạy Project (Dành cho thành viên nhóm)

1. **Clone repository:**
   ```bash
   git clone <URL_REPO_CUA_NHOM>
   cd smart-auto-eq
   ```
2. **Cấu hình Firebase (Bắt buộc):**
   - Tạo project trên [Firebase Console](https://console.firebase.google.com/), bật **Cloud Firestore** và **Anonymous Authentication**.
   - Tải file `google-services.json` và đặt vào thư mục `app/google-services.json` *(file này được `.gitignore` loại trừ, không đẩy lên Git công khai)*.
   - Copy `data/autoeq_headphones.json` vào `app/src/main/assets/autoeq_headphones.json`.
3. **Cấu hình API Key cho Trợ lý AI (Tùy chọn nếu bật AI online):**
   - Mở file `local.properties` ở thư mục gốc Android project và thêm:
     ```properties
     GEMINI_API_KEY=your_gemini_api_key_here
     ```
   - Không dán trực tiếp API Key vào file `.kt` hoặc `strings.xml`.
4. **Build & Chạy trên điện thoại Android thật:**
   - Bật **USB Debugging** trên điện thoại, cắm cáp USB truyền dữ liệu và nhấn **Run (`Shift + F10`)** trong Android Studio.
   - Đeo tai nghe (khuyến nghị tắt *Dolby Atmos* / *Mi Sound Enhancer* của máy để cảm nhận chính xác hiệu ứng Auto-EQ).

---

## Tài liệu tham khảo & Thành viên thực hiện

- **Tài liệu nhóm:**
  - [Đặc tả ứng dụng (APP_SPEC_SMART_AUTO_EQ.md)](docs/APP_SPEC_SMART_AUTO_EQ.md)
  - [Phân chia công việc code (CODE_DIVISION.md)](docs/CODE_DIVISION.md)
  - [Quy trình làm việc nhóm (CONTRIBUTING.md)](CONTRIBUTING.md)
- **Thành viên Nhóm (3 người):**
  - Thành viên 1 (`member1_device`): *[Điền Họ tên - MSSV]*
  - Thành viên 2 (`member2_eq`): *[Điền Họ tên - MSSV]*
  - Thành viên 3 (`member3_community`): *[Điền Họ tên - MSSV]*
