# PHÂN CHIA CÔNG VIỆC CODE THUẦN (`CODE_DIVISION`) — NHÓM 3 THÀNH VIÊN

> **Nguyên tắc bắt buộc (INT1449):**
> 1. Cả 3 thành viên **bắt buộc tự viết cả code Giao diện (`.xml`) và Logic (`.kt`)** trong đúng package và tiền tố file của mình.
> 2. **Không tự ý sửa file trong `common/`** (`Models.kt`, `EqStateHolder.kt`, `FirebaseHelper.kt`) khi chưa thống nhất với cả nhóm.
> 3. Bắt buộc dùng **ViewBinding** (`m1_`, `m2_`, `m3_`) và đặt tên ID rõ ràng để mỗi thành viên có thể tự sửa code trong **30 giây** khi giảng viên kiểm tra tại chỗ.

---

## 1. Cấu trúc Package & Tiền tố File

```text
app/src/main/
├── assets/
│   └── autoeq_headphones.json                # [Chung] 34 mẫu tai nghe dự phòng offline
├── res/
│   ├── raw/                                  # [TV2] 3-4 file .mp3 nhạc mẫu (edm, vocal, acoustic)
│   ├── values/
│   │   ├── colors.xml / themes.xml           # [TV1] Bảng màu Dark-mode thống nhất từ Figma
│   │   └── strings.xml                       # [Chung] Hoặc tách m1_strings.xml, m2_strings.xml, m3_strings.xml
│   └── layout/
│       ├── activity_main.xml                 # [TV1] Khung BottomNavigation 3 Tab
│       ├── m1_fragment_device.xml            # [TV1]
│       ├── m1_item_device.xml                # [TV1]
│       ├── m2_fragment_eq.xml                # [TV2]
│       ├── m2_activity_sound_test.xml        # [TV2]
│       ├── m2_dialog_ai_advisor.xml          # [TV1 + TV2]
│       ├── m3_fragment_cloud.xml             # [TV3]
│       ├── m3_item_preset.xml                # [TV3]
│       └── m3_dialog_save_sync.xml           # [TV3]
└── java/com/nhom/autoeq/
    ├── MainActivity.kt                       # [TV1] Giữ BottomNav & điều phối 3 Tab
    ├── common/                               # [Cả nhóm chốt cứng ở Ngày 2]
    │   ├── Models.kt
    │   ├── EqStateHolder.kt
    │   └── FirebaseHelper.kt
    ├── member1_device/                       # [TV1] Nhánh git: feat/m1-device
    ├── member2_eq/                           # [TV2] Nhánh git: feat/m2-eq
    └── member3_community/                    # [TV3] Nhánh git: feat/m3-cloud
```

---

## 2. Giao ước Dữ liệu Dùng chung (`common/`) — Chốt trước khi tách nhánh

| File | Thành phần chính | Đầu vào / Đầu ra |
| :--- | :--- | :--- |
| `Models.kt` | `FreqPoint(freqHz, gainDb)`, `Headphone(id, name, type, measurementSource, preampDb, bands10)`, `ContextMode`, `EqPreset(id, title, headphoneName, bands10, bassStrength, syncCode, shareCode, ownerUid)` | Mọi class đọc từ Firestore phải có giá trị mặc định cho toàn bộ thuộc tính |
| `EqStateHolder.kt` | Singleton/Shared ViewModel giữ: `selectedHeadphone`, `baseHeadphoneBands`, `userAdjustOffset`, `contextOffset`, `bassStrength`, `virtualizerStrength`, `isEqEnabled` | Tab 1 & Tab 3 ghi dữ liệu vào đây; Tab 2 lắng nghe (`LiveData`/`StateFlow`) để cập nhật UI & đẩy xuống `AudioEngine` |
| `FirebaseHelper.kt` | Cung cấp `ensureAnonymousSignIn()`, `db` (`FirebaseFirestore`), `headphonesRef`, `presetsRef`, hàm sinh `shareCode` 6 ký tự | Gọi chung từ Tab 1 và Tab 3 |

---

## 3. Phân chia Chi tiết Từng Thành viên

### Thành viên 1 (TV1) — Package `member1_device` | Prefix `m1_` | Nhánh `feat/m1-device`
- **File sở hữu:**
  - Layout: `activity_main.xml`, `m1_fragment_device.xml`, `m1_item_device.xml`, `colors.xml`, `themes.xml`
  - Code: `MainActivity.kt`, `DeviceFragment.kt`, `DeviceAdapter.kt` *(+ hỗ trợ giao diện `m2_dialog_ai_advisor.xml` ở Tuần 2)*
- **Hàm & Logic phải tự viết:**
  1. Dựng `MainActivity` (khóa `portrait`, quản lý 3 Fragment không làm mất trạng thái khi chuyển Tab).
  2. Tải danh sách 34 tai nghe từ Firestore `headphones`; nếu lỗi mạng/offline thì đọc từ `assets/autoeq_headphones.json`.
  3. Tìm kiếm theo tên và lọc theo `In-ear` / `TWS` / `Chụp tai`.
  4. Sự kiện bấm chọn tai nghe: cập nhật `EqStateHolder.setHeadphone(...)` và lưu `my_headphone_id` vào `SharedPreferences`.
  5. Sự kiện bấm 4 nút Ngữ cảnh: cập nhật `EqStateHolder.setContextMode(...)`.
- **Kiến thức cần nắm khi bảo vệ 30s:** `RecyclerView.Adapter`, `SharedPreferences`, đọc JSON từ `assets/`, truyền trạng thái sang Tab 2 qua `EqStateHolder`.

---

### Thành viên 2 (TV2) — Package `member2_eq` | Prefix `m2_` | Nhánh `feat/m2-eq`
- **File sở hữu:**
  - Layout: `m2_fragment_eq.xml`, `m2_activity_sound_test.xml`, `m2_dialog_ai_advisor.xml`
  - Code: `AudioEngine.kt`, `AutoEqMapper.kt`, `EqFragment.kt`, `SoundTestActivity.kt`, `AiEqAdvisor.kt` *(+ `EqForegroundService.kt` nếu làm Global Mode)*
- **Hàm & Logic phải tự viết:**
  1. `AutoEqMapper.mapToDeviceBands(...)`: nội suy `log10` từ 10 mốc tần số sang số band phần cứng máy, cân bằng preamp chống tụt âm lượng và `coerceIn` trong `[minLevelMb, maxLevelMb]`.
  2. `AudioEngine`: phát 3–4 bài mẫu `res/raw/` + file từ máy (`GetContent("audio/*")`) bằng **1 `MediaPlayer` duy nhất**; gắn `Equalizer` (Phase 1) / `DynamicsProcessing` (Phase 2), `BassBoost`, `Virtualizer`; kiểm tra `RECORD_AUDIO` trước khi bật `Visualizer`; lắng nghe rút tai nghe (`ACTION_AUDIO_BECOMING_NOISY`) để tự `pause()` và cảnh báo nếu đang phát loa ngoài.
  3. `EqFragment`: Chuyển đổi hiển thị **Cơ bản (3 cần)** ↔ **Nâng cao (5/10 cần)**, nút gạt **Gốc ↔ Nâng cấp**, nút Reset.
  4. `SoundTestActivity`: 5 bước nghe thử A/B (*Sub-Bass 60Hz -> Vocal 910Hz -> Treble 3.6kHz -> Không gian 14kHz -> V-Shape*), nút `-1/+1 dB`, cộng offset vào `EqStateHolder`.
  5. `AiEqAdvisor`: Gọi Gemini API parse JSON (giới hạn `[-8, +8]` dB) + bộ từ khóa offline fallback khi mất mạng.
- **Kiến thức cần nắm khi bảo vệ 30s:** `audioSessionId`, đơn vị millibel (`1 dB = 100 mB`), `Equalizer.bandLevelRange`, quyền `RECORD_AUDIO`, thuật toán cộng dB của bài test A/B.

---

### Thành viên 3 (TV3) — Package `member3_community` | Prefix `m3_` | Nhánh `feat/m3-cloud`
- **File sở hữu:**
  - Layout: `m3_fragment_cloud.xml`, `m3_item_preset.xml`, `m3_dialog_save_sync.xml`
  - Code: `CloudVaultFragment.kt`, `PresetAdapter.kt`, `SavePresetDialog.kt`
- **Hàm & Logic phải tự viết:**
  1. Lưu, đọc, đổi tên, xóa danh sách Preset cá nhân dưới dạng JSON trong `SharedPreferences`.
  2. Quản lý `Sync Code` cá nhân: lắng nghe real-time collection `cloud_presets` theo `syncCode` bằng `addSnapshotListener` (gỡ listener tại `onDestroyView()`).
  3. `SavePresetDialog`: Lấy `EqPreset` hiện tại từ `EqStateHolder`, gắn `ownerUid` từ Anonymous Auth và sinh mã `shareCode` 6 ký tự -> đẩy lên Firestore.
  4. Ô nhập `Share Code`: truy vấn Firestore tìm đúng preset theo mã -> tải về & áp dụng ngay.
  5. Bảo vệ xóa: chỉ cho phép xóa document trên Cloud nếu `preset.ownerUid == currentUid`.
  6. Nút **"Áp dụng ngay"**: nạp `preset` vào `EqStateHolder` và chuyển `BottomNavigationView` sang Tab 2.
- **Kiến thức cần nắm khi bảo vệ 30s:** `SharedPreferences` + JSON, `get()` vs `addSnapshotListener()`, cơ chế `Sync Code` / `Share Code` / `ownerUid`, cách nút *"Áp dụng ngay"* cập nhật Tab 2.
