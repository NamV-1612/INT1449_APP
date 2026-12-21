# Sổ Tay Kiến Thức Kho Lưu Cloud & Trợ Lý AI — Long (TV3)

Tài liệu này tóm tắt **toàn bộ kiến thức phía sau phần code của Long** (`ui/presets/`, `PresetCatalog.kt`) bằng ngôn ngữ dễ hiểu để bạn nắm chắc kiến trúc lưu trữ, đồng bộ Firestore và tích hợp Gemini AI khi kiểm thử hoặc bảo vệ đồ án.

---

## 1. Bức tranh toàn cảnh: Vai trò "Kho lưu & AI Advisor" của Long

Long phụ trách **2 mảng chính**:
1. **Tab 3 — Kho lưu cục bộ & Đồng bộ Cloud (`PresetsFragment`, `PresetVaultViewModel`, `CloudPresetRepository`):** Cho phép lưu cấu hình EQ hiện tại theo thư mục từng mẫu tai nghe, ghi nhớ preset đang chọn, chia sẻ 1 preset bằng mã 6 ký tự (`Share Code`) hoặc tải/gộp từ mã đồng bộ (`Sync Code`) mà không cần đăng nhập tài khoản thủ công.
2. **Trợ lý `AI & Preset` trên Tab 2 (`PresetCatalog`, `GeminiRemoteConfig`, `GeminiEqClient`, `AiEqAdvisor`, `AiPresetDialog`):** Phân tích mô tả người dùng + ngữ cảnh tai nghe để đề xuất EQ dạng Structured JSON qua Gemini API, kèm chế độ Offline Fallback chạy được ngay cả khi mất mạng.

---

## 2. Giải thích chi tiết từng file Long phụ trách

### A. Lưu cục bộ & Nhớ Preset đang áp dụng ([PresetStore.kt](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/java/com/soundiff/app/ui/presets/PresetStore.kt), [SavedPreset.kt](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/java/com/soundiff/app/ui/presets/SavedPreset.kt), [PresetCodec.kt](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/java/com/soundiff/app/ui/presets/PresetCodec.kt))
- **`SavedPreset` & `PresetSettings`:**
  - Lưu **thông số chỉnh tay của người dùng** (`basicOffsets`, `proOffsets`, `bassBoostPercent`, `virtualizerPercent`, `isProMode`, `eqEnabled`, `context`, kèm `HeadphoneProfile`), **không lưu đường cong đã cộng AutoEq hai lần**.
  - Khi áp dụng (`applyTo`), đánh dấu `hasUserEditedCustomEq = true` để các tác vụ nạp danh sách nền không vô tình ghi đè preset vừa chọn.
  - **`matches(EqUiState)`:** Kiểm tra khớp theo dung sai `abs(a - b) < 0.05f` (tránh lỗi so sánh float `-0.0f != +0.0f` của Kotlin làm mất trạng thái đang chọn).
- **Nhớ preset đang chọn qua chuyển tab & khởi động lại (`PresetStore` + `PresetVaultViewModel`):**
  - `PresetStore` lưu `applied_preset_id` cùng danh sách `presets_v1`, `own_sync_code`, `active_sync_code`, `owner_uid` trong `SharedPreferences` (`tab3_preset_vault`).
  - **Quy chuẩn 1 mã đồng bộ duy nhất `SND-XXXXXXXX` theo `ANDROID_ID` & tự kết nối ngầm:**
    - `CloudCodes.forDevice(androidId)` băm SHA-256 chuỗi `"soundiff-device-v1:$androidId"` và lấy 4 byte đầu để tạo mã cố định `SND-XXXXXXXX` (12 ký tự) ngay lúc mở app; `PresetVaultViewModel` chạy `connectSilently()` ngầm khi có mạng (`timeout 8s`, không khóa nút/UI).
    - **Cơ chế khi "Xóa dữ liệu" ứng dụng:** Hệ điều hành xóa sạch token Firebase Anonymous Auth và `tab3_preset_vault` → app nhận `uid` ẩn danh mới nhưng `CloudCodes.forDevice(androidId)` vẫn tính lại đúng mã `SND-XXXXXXXX` của máy! Khi gặp `SyncCodeTakenException` vì kho cũ đang thuộc `uid` trước đó, app tự chuyển về đọc kho `SND-XXXXXXXX` qua `openVault(code, create = false)` ở chế độ **chỉ xem (read-only)** để không mất preset cũ (có thể áp dụng ngay hoặc đổi sang mã tùy chỉnh mới để lưu tiếp).

### B. Đồng bộ Cloud Firestore & Tải gộp không đổi mã ([CloudPresetRepository.kt](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/java/com/soundiff/app/ui/presets/CloudPresetRepository.kt), [PresetVaultViewModel.kt](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/java/com/soundiff/app/ui/presets/PresetVaultViewModel.kt), [CloudCodes.kt](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/java/com/soundiff/app/ui/presets/CloudCodes.kt))
- **Đồng bộ không cần tài khoản nhưng vẫn bảo vệ quyền sửa/xóa:**
  - App chạy ngầm **Firebase Anonymous Auth** lấy `uid` duy nhất cho thiết bị (`ownerUid`). Chỉ chủ sở hữu kho (`ownerUid == uid`) mới có quyền ghi/xóa preset trên Firestore; người khác tải về chỉ có quyền xem/áp dụng.
- **2 loại mã tách bạch (`CloudCodes`):**
  - **`Sync Code` (chuẩn mặc định `SND-XXXXXXXX` hoặc mã tự đặt của người dùng):** Mã đồng bộ cả kho của thiết bị, theo dõi real-time qua `addSnapshotListener()` (`watch()`). Người dùng có thể tự đổi mã riêng bằng `customizeOwnCode()` (nếu mã hiện tại là kho read-only sau khi xóa dữ liệu, repository tự tách `current = null` để tạo kho mới có quyền ghi mà không báo lỗi trùng).
  - **`Share Code` (6 ký tự chữ/số ngẫu nhiên, ví dụ `05U87E`):** Dùng để chia sẻ nhanh đúng **1 preset**.
- **Tải về bằng mã (`downloadOrConnect`) không làm mất kho hiện tại:**
  - Nhập Share Code 6 ký tự hoặc Sync Code máy khác → chạy qua **`mergeImportedPresets(current, incoming)`** để **chỉ cộng thêm những preset mới chưa trùng** vào kho cục bộ đang có, và **giữ nguyên hoàn toàn `syncCode` cá nhân** trên máy.

### C. Giao diện Tab 3 Gọn Sạch, DiffUtil & Tránh kẹt Bàn phím/Blur ([PresetsFragment.kt](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/java/com/soundiff/app/ui/presets/PresetsFragment.kt), [PresetFoldersAdapter.kt](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/java/com/soundiff/app/ui/presets/PresetFoldersAdapter.kt), [fragment_presets.xml](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/res/layout/fragment_presets.xml))
- **Đầu trang Tab 3 tối giản:** Đã loại bỏ dòng văn bản thừa *"Mã đồng bộ không cần tài khoản"* và tự ẩn dòng `tab3TvStatus` khi đang kết nối ổn định với kho chính chủ (`state.status == R.string.tab3_cloud_connected`), chỉ hiện thông báo khi đang xử lý, mất mạng, lỗi hoặc xem kho thiết bị khác.
- **Gom nhóm theo tai nghe & Thẩm mỹ:** `groupPresets()` gom preset vào từng folder tai nghe; `PresetFoldersAdapter` dùng **`DiffUtil.calculateDiff`** cập nhật mượt. Folder và Preset đang chọn dùng nền Gradient Đồng/Cam nâu kết hợp `MiniWaveView` sóng động.
- **Tránh lỗi kẹt bàn phím & màn blur:** `PresetsFragment` chủ động gọi `hideKeyboard(binding.tab3EditCode)` trước khi mở modal, đồng thời gắn `hideKeyboard` ở nút Hủy, Lưu, `IME_ACTION_DONE` và `onDismiss`.

### D. Lõi AI Gemini, Structured Output & Chống lệch mốc so sánh ([GeminiRemoteConfig.kt](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/java/com/soundiff/app/ui/presets/GeminiRemoteConfig.kt), [GeminiEqClient.kt](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/java/com/soundiff/app/ui/presets/GeminiEqClient.kt), [AiEqAdvisor.kt](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/java/com/soundiff/app/ui/presets/AiEqAdvisor.kt), [AiPresetDialog.kt](file:///c:/Users/namxb/Downloads/app%20cuoi%20ki/smart-auto-eq/android/app/src/main/java/com/soundiff/app/ui/presets/AiPresetDialog.kt))
- **`GeminiRemoteConfig`:** Đọc `geminiApiKey` từ Cloud Firestore (`appConfig/ai`) sau khi sign-in ẩn danh và cache vào RAM; nếu chưa có thì fallback `BuildConfig.GEMINI_API_KEY`.
- **`GeminiEqClient` (Structured JSON + Chuỗi Model ổn định):**
  - Ưu tiên gọi **`gemini-helium`** (`thinkingLevel = "minimal"`), tự fallback lần lượt **`gemini-4-helium`** → **`gemini-flash-lite-latest`** → **`gemini-3.5-flash-lite`** khi gặp lỗi mạng/quota.
  - Ép `responseMimeType = "application/json"` + `responseSchema` trả về `basePresetId`, `adjustmentsDb` (`[-8..+8]` dB), `explanation`; gửi kèm **`baseline_bands`** thực tế để giải thích khớp 100% dấu `+/-` trên bảng.
  - Hiển thị câu chờ thân thiện *"Đang suy nghĩ cấu hình theo yêu cầu…"* (`tab1_ai_loading`) lúc đang gọi API và tự Fallback Offline nếu mất mạng.

---

## 3. Checklist tự kiểm thử nhanh phần Cloud & AI

1. **Giao diện đầu trang Tab 3 & Tải về không đổi Sync Code:** Kiểm tra dưới `NAM-2026` gọn thoáng không còn chữ thừa; nhập mã khác vào ô tải về rồi bấm **Tải về** → preset mới cộng vào danh sách, mã đồng bộ chính giữ nguyên.
2. **Đổi mã Sync & Bàn phím:** Bật bàn phím ở ô tải về rồi bấm sửa mã → không bị kẹt blur, bấm Lưu/Hủy bàn phím rút xuống gọn.
3. **Nhớ preset đang chọn:** Áp dụng 1 preset ở Tab 3 → chuyển tab / đổi Dark-Light → quay lại vẫn giữ highlight & sóng `MiniWaveView`.
4. **AI Online & Offline:** Mở `AI & Preset`, bấm Gửi → hiện *"Đang suy nghĩ cấu hình theo yêu cầu…"* rồi trả bảng 5 dải ngang khớp dấu `+/-`; tắt mạng thử lại → ra `Offline Fallback`.

---

## 4. Gợi ý trả lời 30 giây khi giảng viên hỏi bảo vệ

- **"Làm sao app vừa không bắt đăng nhập vừa ngăn người khác xóa preset trên Cloud, và chuyện gì xảy ra khi người dùng xóa sạch dữ liệu?"**
  → *"Dạ app dùng Firebase Anonymous Authentication tạo `ownerUid` ngầm cho từng lượt cài. Quyền ghi/xóa trên Firestore kiểm tra `ownerUid`. Mỗi máy quy chuẩn 1 mã đồng bộ duy nhất `SND-XXXXXXXX` băm từ `ANDROID_ID` và âm thầm tự kết nối khi có mạng. Khi xóa dữ liệu máy, app vẫn tự nhận đúng mã `SND-XXXXXXXX` để xem và áp dụng lại preset cũ (read-only do khác `uid` bảo mật), đồng thời cho phép người dùng đổi sang mã tùy chỉnh mới nếu muốn tiếp tục lưu lên Cloud."*
- **"Tại sao tích hợp AI lại dùng Structured JSON Schema và có bộ Offline Fallback?"**
  → *"Em cấu hình `responseMimeType = application/json` + `responseSchema` cho `gemini-helium` (`thinkingLevel = minimal`) để kết quả luôn parse ra đúng mảng 5 dải `[-8..+8] dB` và đối chiếu chính xác `baseline_bands`; khi thiết bị mất mạng hoặc quá tải API, `AiEqAdvisor` tự chuyển sang bộ từ khóa Offline ngay trên máy."*
