# KỊCH BẢN PHÁT TRIỂN CODE THEO LƯỢT — SOUNDIFF (SMART AUTO-EQ)

> **Nguyên tắc thực hiện:**
> - Nhánh `main` ban đầu chỉ giữ **bộ khung tối giản nhất** (`Top bar SOUNDIFF + VI/EN + Sáng/Tối + ViewPager2 + BottomNavigationView 3 Tab` + các file giao ước `Models.kt`, `EqStateHolder.kt`).
> - Nội dung từng Tab bắt đầu từ **giao diện thô + "nút ma"**, rồi phát triển dần qua từng **Lượt / Commit** rõ ràng để lịch sử Git của **Minh (TV1)**, **Nam (TV2)** và **Long (TV3)** mạch lạc, dễ ghép nhánh và dễ bảo vệ.

---

## LƯỢT 0 — Dựng Khung `main` Siêu Gọn (Trước khi 3 bạn tách nhánh)

- **Những gì có sẵn trên `main`:**
  - `MainActivity.kt` + `activity_main.xml`:
    - Top bar: Chữ `SOUNDIFF`, nút đổi ngôn ngữ `VI / EN`, nút đổi chế độ Sáng / Tối (`L/D`).
    - Giữa: `ViewPager2` chia 3 Tab.
    - Đáy: Đảo `BottomNavigationView` mặc định của Android (`Tai nghe` | `Âm thanh` | `Kho lưu`).
  - 3 Fragment giữ chỗ (`DeviceFragment`, `EqFragment`, `PresetsFragment`) chỉ hiện 1 dòng chữ tên Tab & tên người phụ trách giữa màn hình *(hoàn toàn trống, chưa có bất kỳ nút/thanh kéo/danh sách nào)*.
  - Chỉ giữ lại đúng 3 tài nguyên giao ước chung để lúc ghép nhánh không xung đột: `data/Models.kt`, `audio/EqStateHolder.kt`, `assets/autoeq_headphones.json` *(chưa có `AudioEngine`, `HeadphoneRepository`, `SoundTestActivity`, `AiEqAdvisor`, `PresetCatalog`, `EqForegroundService` — mỗi bạn tự tạo mới trên nhánh của mình ở Lượt 2 & 3)*.
- **Commit chốt `main` (`db55339`):**
  - `"khung cơ bản mọi người dựng element chức năng đi"`
- **Sau Lượt 0:** Cả 3 thành viên kéo `main` về tách nhánh riêng:
  - **Minh (`TV1`):** `feat/ui-minh`
  - **Nam (`TV2`):** `feat/audio-nam`
  - **Long (`TV3`):** `feat/cloud-long`

---

## LƯỢT 1 — Dựng Giao diện XML Thô & "Nút Ma" (Chưa chạy chức năng)

*Mục tiêu: Mỗi bạn tự dựng khung giao diện thô bằng các thành phần Android mặc định (`Button`, `SwitchCompat`, `SeekBar`, `EditText`, `RecyclerView`). Nút nào chưa tới lượt làm thì để "nút ma" (bấm hiện Toast nhắc hoặc chưa xử lý).*

### 1. Nhánh `feat/ui-minh` (Minh — Tab 1)
- Dựng `fragment_device.xml` thô: Tên tai nghe + công tắc `SwitchCompat` góc phải trên, khung ảnh trống, 4 nút Profile (`Tùy chỉnh`, `Ban đêm`, `Ngoài phố`, `FPS`), ô tìm kiếm + nút `A-Z` + 4 nút lọc + `RecyclerView`.
- **Nút ma lúc này:** Chọn ảnh, gạt công tắc EQ, bấm 4 Profile & bấm dòng tai nghe mới chỉ hiện Toast giả lập.
- **Commit:** `feat(tab1): add raw Tab 1 layout skeleton with placeholder controls`

### 2. Nhánh `feat/audio-nam` (Nam — Tab 2)
- Dựng `fragment_eq.xml` thô: Header + `SwitchCompat` EQ góc phải trên, **2 nút ma `Đo gu A/B` & `AI & Preset`** (đặt sẵn nút nhưng bấm chưa có chức năng), khung đồ thị trống, nút `Cơ bản | Nâng cao`, 3 `SeekBar` (`Bass / Mid / Treble`), nút `Nhạc máy` & công tắc `Ứng dụng ngoài`.
- **Nút ma lúc này:** `Đo gu A/B`, `AI & Preset`, `Nhạc máy`, `Ứng dụng ngoài` bấm chưa làm gì (hoặc Toast *"Chưa cài đặt"*).
- **Commit:** `feat(tab2): add raw Tab 2 EQ skeleton with dummy A/B and AI & Preset buttons`

### 3. Nhánh `feat/cloud-long` (Long — Tab 3)
- Dựng `fragment_presets.xml` thô: Hiện chữ `NAM-2026`, ô nhập mã + nút `Tải về`, nút `+ Lưu cấu hình`, `RecyclerView` hiển thị tạm 2–3 dòng tĩnh.
- **Nút ma lúc này:** Nút `Tải về`, `+ Lưu cấu hình` chưa lưu thật.
- **Commit:** `feat(tab3): add raw Tab 3 presets & cloud vault UI skeleton`

---

## LƯỢT 2 — Lắp Lõi Chức năng Chính của Từng Tab

### 1. Nhánh `feat/ui-minh` (Minh — Dữ liệu 34 Tai nghe & Logic Tab 1)
- **Commit 2.1:** Đọc `assets/autoeq_headphones.json` qua `HeadphoneRepository.kt`, chạy thật tìm kiếm + lọc loại + sắp xếp `A–Z`, chọn tai nghe lưu `SharedPreferences` & đẩy vào `EqStateHolder`.  
  `feat(tab1): load 34 headphones with search, filter, A-Z sort and state sync`
- **Commit 2.2:** Bật chọn ảnh từ máy (`GetContent`), nối công tắc `AUTO-EQ ↔ ORIGINAL` làm mờ & khóa 4 nút Profile khi tắt.  
  `feat(tab1): add photo picker and profile lock when ORIGINAL mode is active`

### 2. Nhánh `feat/audio-nam` (Nam — Lõi Audio `Session 0` & EQ Chính)
- **Commit 2.1:** Hoàn thiện `AudioEngine.kt` (`MediaPlayer` chọn MP3 máy + nhạc mẫu `res/raw/`, gắn `Equalizer` + `BassBoost` + `Virtualizer` + `Visualizer` an toàn quyền `RECORD_AUDIO`) và **`EqForegroundService.kt`** giữ **`audioSessionId = 0`** chạy bền nền khi mở Spotify/YouTube.  
  `feat(audio): implement AudioEngine and EqForegroundService for Session 0`
- **Commit 2.2:** Nối 3 thanh `Bass / Mid / Treble`, chế độ Nâng cao (5 dải + `BassBoost` + `Virtualizer`), vẽ đồ thị `EqCurveView.kt` và công tắc `AUTO-EQ ↔ ORIGINAL` tắt/bật EQ thật. *(Lúc này `Đo gu A/B` & `AI & Preset` vẫn là nút ma để tách commit ở Lượt 3.)*  
  `feat(tab2): wire Basic/Pro EQ sliders, CurveView and Session 0 switch`

### 3. Nhánh `feat/cloud-long` (Long — Kho Folder & Đồng bộ Firebase Cloud)
- **Commit 2.1:** Lưu/xóa Preset vào `SharedPreferences`, gom nhóm thành **Folder theo từng tai nghe** (xổ/thu gọn, áp dụng giữ nguyên Tab 3 & cập nhật `EqStateHolder`).  
  `feat(tab3): implement headphone preset folders and SharedPreferences storage`
- **Commit 2.2:** Kết nối **Firebase Anonymous Auth (`ownerUid`)** & **Cloud Firestore** (`Sync Code` real-time `addSnapshotListener`, `Share Code` 6 ký tự ngẫu nhiên, dialog Lưu & xác nhận Xóa).  
  `feat(cloud): add Firestore Sync Code, 6-char Share Code and ownerUid delete guard`

---

## LƯỢT 2.5 — Sửa Lỗi Tích Hợp (Pre-merge Fix) & Chốt Merge `main` Mốc Lượt 2

*Lý do merge ngay sau Lượt 2: sang Lượt 3, cả `Đo gu A/B` (Nam) và `AI & Preset` (Long) đều gắn trực tiếp lên Tab 2 (`EqFragment`) và dùng chung `EqStateHolder`, `AudioEngine`, `PresetStore`. Cần hợp nhất nền Lượt 2 ổn định trước khi code tiếp.*

### 1. Sửa lỗi lệch nhịp phát hiện khi ghép thử 3 nhánh (commit `fix(...)` trên nhánh riêng trước khi merge)
- **Nhánh `feat/ui-minh` (Minh):**
  - Trong `DeviceFragment.observeEqState()`, lưu lại `selectedHeadphone`, `context`, `eqEnabled` xuống `SharedPreferences` (`HeadphoneRepository`) khi nhận thay đổi từ Tab 2 (công tắc EQ) hoặc Tab 3 (bấm *Áp dụng* Preset).
  - **Commit gợi ý:** `fix(tab1): persist headphone, context and eqEnabled from EqStateHolder`
- **Nhánh `feat/cloud-long` (Long):**
  - Tách nút **Đổi mã** (`tab3_btn_change_sync`) thành chức năng cho người dùng **tự đặt / đổi mã đồng bộ riêng của máy (`own_sync_code`)** trên Tab 3 (khác với ô *Tải về* dùng để xem read-only kho máy khác / nhập Share Code 6 ký tự).
  - Gửi file `google-services.json` qua nhóm chat để Minh & Nam chép vào `android/app/google-services.json` *(không commit lên GitHub)*, bật **Anonymous Auth** & deploy `firestore.rules`.
  - **Commit gợi ý:** `fix(tab3): allow customizing own device sync code`
- **Nhánh `feat/audio-nam` (Nam):**
  - Cập nhật `EqFragment.renderUiState()` hiển thị đúng tên môi trường `st.context` (*Tùy chỉnh / Ban đêm / Ngoài phố / FPS*) khi EQ bật thay vì cố định chữ *Tùy chỉnh*.
  - Đảm bảo `AudioEngine.applyCurrentState()` áp dụng ngay cả khi đang phát nhạc mẫu nội bộ mà người dùng chuyển sang Tab 3 bấm *Áp dụng* (cho `AudioEngine` tự lắng nghe `EqStateHolder` hoặc đặt `offscreenPageLimit = 2` ở `MainActivity` khi merge).
  - Nâng cấp `AudioEngine.attachEffects()` dùng **`DynamicsProcessing` (Post-EQ 5 dải + Limiter) cho Android 9+ (API 28+)** và giữ **`Equalizer` cho Android 8 (API 26–27)** (tự dự phòng `Equalizer` nếu thiết bị chặn `DynamicsProcessing`, không ảnh hưởng UI Tab 1 / Tab 2 / Tab 3).
  - **Commit:** `fix(tab2): sync context label and apply EQ while on Tab 3` -> `feat(audio): upgrade API 28+ to DynamicsProcessing with API 26-27 Equalizer fallback`

### 2. Hợp nhất lên `main` (Mốc Lượt 2 hoàn chỉnh)
- Merge `feat/ui-minh`, `feat/audio-nam`, `feat/cloud-long` vào `main`.
- Khi giải quyết xung đột ở cuối `values/strings.xml` và `values-en/strings.xml`, giữ nguyên đủ 3 khối `tab1_*`, `tab2_*`, `tab3_*`.
- Test chéo 3 Tab trên máy thật (cả VI/EN, Sáng/Tối, Session 0 & Cloud Firestore) -> Minh, Nam, Long cùng `git pull origin main` về nhánh riêng trước khi vào **Lượt 3.1**.

---

## LƯỢT 3 — Biến Các "Nút Ma" trên Tab 2 thành Tính năng Thật (Chia 3.1 & 3.2)

*Tách thành 2 mốc rõ ràng: **3.1** chạy hoàn toàn ổn định kể cả khi mất mạng (Offline-first), rồi **3.2** mới tích hợp AI thật (Gemini API) để phân tích & sửa EQ thông minh cho người dùng. Ở cả **3.1** và **3.2**, **Nam** làm `Đo gu A/B`, còn **Long** và **Minh** cùng đồng hành phát triển `AI & Preset` theo lớp tách bạch để không xung đột file.*

### LƯỢT 3.1 — Hoàn thiện `Đo gu A/B` & Nền `AI & Preset` Offline
- **Nhánh `feat/audio-nam` (Nam phát triển nút ma `Đo gu A/B`):**
  - Tạo `ui/soundtest/SoundTestActivity.kt` + `activity_sound_test.xml` + khai báo vào `AndroidManifest.xml`: 5 bước (`1/5..5/5`), thẻ `A`/`B`, 1 nút Play/Pause, tinh chỉnh `-1.0 / +1.0 dB` phát thử tiếng qua `AudioEngine` -> cộng dồn vào `EqStateHolder`. Nối nút `tab2_btn_ab_test` trên Tab 2 mở màn hình này.
  - *(Nâng cấp tùy chọn đã bàn cho Tab 2)*: Thêm bộ sinh sẵn **4 cấu hình Profile khởi đầu theo `headphone.id`** (`Tùy chỉnh / Ban đêm / Ngoài phố / FPS`) để thanh trượt Tab 2 nhảy theo từng Profile & lưu riêng theo cặp `(headphoneId, context)` (lưu ý tránh cộng `context.bassDelta` hai lần trong `EqStateHolder.effective5BandsDb()`).
  - **Commit:** `feat(ab-test): turn A/B button into 5-step SoundTestActivity with audio preview`

- **Nhánh `feat/cloud-long` (Long dựng khung `AI & Preset` Offline):**
  - Tạo `data/PresetCatalog.kt` (8 Preset Wavelet có sẵn) + `res/layout/dialog_ai_preset.xml` + `ui/presets/AiPresetDialog.kt` (ô nhập mô tả, 4 chip gợi ý mặc định, danh sách cuộn dọc Tên/Mô tả/dB, nút *Gợi ý khác* & *Áp dụng*) + **bộ phân tích từ khóa đa chiều Offline** trong `ui/presets/AiEqAdvisor.kt` tự khớp Preset nền & tinh chỉnh 5 dải dB (`[-8, +8]` dB) vào `EqStateHolder`.
  - Chỉ nối `tab2_btn_ai_preset` trên `EqFragment.kt` mở dialog này (không chạm `tab2_btn_ab_test`).
  - **Commit:** `feat(ai-preset): add Wavelet preset catalog, dialog and offline keyword advisor`

- **Nhánh `feat/ui-minh` (Minh đồng hành phần Ngữ cảnh Tai nghe & Gợi ý Song ngữ cho `AI & Preset` + Báo cáo):**
  - Tạo `data/AiPromptContext.kt` (`AiQuickPrompt`, `AiListeningSnapshot`, `buildSnapshot(state)`, `quickPromptsFor(context, state)`): trích xuất tóm tắt *tai nghe đang chọn + loại tai nghe (`IEM`/`TWS`/`Chụp tai`) + môi trường nghe + 5 dải dB hiện tại* và bộ **4 chip gợi ý nhanh thích ứng theo tai nghe & môi trường** bằng cả **VI/EN** (chuỗi đặt ở cuối `values/strings.xml` & `values-en/strings.xml` với tiền tố `tab1_ai_`).
  - Rà soát lại VI/EN, Light/Dark trên bản Lượt 2.5, chuẩn bị kịch bản test chéo 3 Tab **tắt toàn bộ Wi-Fi / 4G**, tổng hợp ảnh máy thật Lượt 2.5 & 3.1 vào Báo cáo Word.
  - **Commit:** `feat(ai-context): add headphone-aware AI prompt context and bilingual quick chips`

- **Chốt 3.1 lên `main`:** Merge cả 3 nhánh & test chạy trơn tru 100% các luồng khi **tắt toàn bộ Wi-Fi / 4G**.

### LƯỢT 3.2 — Tích hợp AI thật (Gemini API) vào `AI & Preset` để Sửa EQ cho Người dùng
- **Nhánh `feat/cloud-long` (Long phụ trách lõi Gemini REST API & JSON Parser):**
  - Tạo `ui/presets/GeminiEqClient.kt` & nâng cấp `ui/presets/AiEqAdvisor.kt` gọi **Gemini REST API (`Dispatchers.IO`, Structured JSON)** kèm ngữ cảnh từ `AiPromptContext.buildSnapshot(state)` + mô tả người dùng (ví dụ: *"giảm chói giọng nữ nhưng giữ bass lực"*, *"sửa EQ hiện tại cho đỡ ù"*).
  - Trả về JSON gồm: `basePresetId` (chọn 1 trong 8 Preset nền hoặc `"current"` để **sửa trực tiếp trên đường EQ đang nghe**), `adjustmentsDb` cho 5 dải `60 / 230 / 910 / 3.6k / 14k Hz` (kẹp an toàn trong `[-8, +8]` dB), `explanation` theo ngôn ngữ `VI/EN` và cờ `isFromGemini`. Mất mạng / hết quota / lỗi JSON -> tự động **fallback về bộ Offline của Lượt 3.1**.
  - **Bảo mật Key:** Đọc `GEMINI_API_KEY` từ `local.properties` qua `BuildConfig`, **tuyệt đối không commit API Key lên GitHub**.
  - **Commit:** `feat(ai-advisor): integrate Gemini REST API with offline fallback`

- **Nhánh `feat/ui-minh` (Minh đồng hành nâng cấp UI Tương tác Gemini trên `AI & Preset`):**
  - Nâng cấp `res/layout/dialog_ai_preset.xml` & `ui/presets/AiPresetDialog.kt` (không đụng `GeminiEqClient.kt` / `AiEqAdvisor.kt`):
    - Cắm `AiPromptContext.quickPromptsFor(...)` để 4 chip gợi ý đổi động theo tai nghe & môi trường đang chọn.
    - Thêm trạng thái loading khi đang hỏi Gemini, badge phân biệt **`Gemini AI` (Online)** vs **`Offline Fallback`**, khung **so sánh trực quan 5 dải dB Trước -> Sau** + lời giải thích VI/EN, thông báo lỗi/hết mạng/thiếu key song ngữ thân thiện.
  - **Commit:** `feat(ai-ui): wire adaptive prompt chips, Gemini status badge and before-after dB preview`

- **Nhánh `feat/audio-nam` (Nam kiểm tra tương thích Audio & A/B):** Kiểm tra ngưỡng kẹp dB an toàn `[-8, +8]` dB không gây méo tiếng với `DynamicsProcessing` / `Equalizer` & đồng bộ khi chuyển qua lại giữa `SoundTestActivity`, `AI & Preset` và `Session 0`.
- **Hợp nhất chốt Lượt 3.2 lên `main`:** Merge -> kiểm thử cả 2 kịch bản **Có mạng (Gemini AI)** và **Tắt mạng (Offline Fallback)** trên điện thoại thật trước khi sang Lượt 3.4.

### LƯỢT 3.4 — Mở rộng Kho Tai nghe AutoEq, Tách Profile Theo Graph Gốc & Đọc API Key từ Firebase
*Mốc hoàn thiện chiều sâu dữ liệu & trải nghiệm trước khi thay áo giao diện Lượt 4: tách rạch ròi phần tinh chỉnh tay `Tùy chỉnh` với 3 Profile tự động theo graph gốc từng tai nghe, mở rộng thư viện AutoEq và đưa `GEMINI_API_KEY` lên Cloud Firestore để mọi bản APK chạy AI không cần phụ thuộc `local.properties`.*

- **Nhánh `feat/ui-minh` (Minh — Mở rộng AutoEq JSON & 3 Profile theo graph gốc):**
  - Cập nhật `assets/autoeq_headphones.json` (và `data/autoeq_headphones.json`) bổ sung thêm nhiều mẫu tai nghe từ **AutoEq GitHub** (chuẩn hóa `"type"` đúng 1 trong 3 chuỗi `"In-ear"`, `"TWS"`, `"Chụp tai"` để `HeadphoneFilter` lọc đúng; xuất JSON dạng nén 1 dòng minified để giữ APK gọn nhẹ).
  - Dùng AI/script phân tích từ graph gốc `bands10` của từng mẫu để sinh sẵn 3 mảng 5 dải `[60Hz, 230Hz, 910Hz, 3.6kHz, 14kHz]` (trong `[-12, +12]` dB): `nightBands`, `streetBands`, `fpsBands`.
  - Cập nhật `data/Models.kt` (`HeadphoneProfile` thêm 3 trường nullable `nightBands`, `streetBands`, `fpsBands` + `bandsForContext(context)` có fallback về `to5BandGains()` + delta nếu mẫu thiếu dữ liệu).
  - Chuyển đọc JSON trong `HeadphoneRepository.kt` / `DeviceFragment.kt` sang chạy nền (`Dispatchers.IO`) và debounce ô tìm kiếm để cuộn/lọc mượt khi danh sách lớn.
  - **Commit:** `feat(data): expand AutoEq headphone catalog with per-headphone context profiles`

- **Nhánh `feat/audio-nam` (Nam — Tách `Tùy chỉnh` khỏi Profile Auto & Khóa thanh trượt Tab 2):**
  - Cập nhật `EqStateHolder.kt` (`effective5BandsDb()`): khi `context == CUSTOM` dùng đúng tinh chỉnh người dùng trên Tab 2 / Đo gu A/B / AI & Preset; khi `context` là `NIGHT / STREET / FPS` lấy trực tiếp 5 dải `selectedHeadphone?.bandsForContext(context)` theo graph gốc tai nghe, **không cộng đè lên cấu hình `Tùy chỉnh`**.
  - Cập nhật `EqFragment.kt`, `fragment_eq.xml` và chuỗi `tab2_*`: khi chọn `Ban đêm / Ngoài phố / FPS`, thanh trượt Tab 2 hiển thị đúng 5 dải của Profile đó nhưng **tạm khóa & làm mờ nhẹ**, đồng thời hiện banner giải thích đây là cấu hình tự động theo graph gốc tai nghe kèm nút bấm nhanh **`Mở Tùy chỉnh`** ngay tại Tab 2.
  - **Commit:** `feat(tab2): separate custom EQ from per-headphone context profiles with lock banner`

- **Nhánh `feat/cloud-long` (Long — Lưu & đọc `GEMINI_API_KEY` từ Cloud Firestore):**
  - Tạo document cấu hình trên Firestore (ví dụ `appConfig/ai` gồm `geminiApiKey` và cờ `enabled`) kèm Firestore Rules chỉ cho phép đọc khi `request.auth != null` (Anonymous Auth) và cấm client ghi (`allow write: if false;`).
  - Nâng cấp `GeminiEqClient.kt` (có kiểm tra an toàn `FirebaseApp.getApps(...)` để không ảnh hưởng JVM unit test): khi gọi `suggestEq(...)`, nếu chưa có key ở tham số/cache thì đảm bảo `signInAnonymously()` và đọc `geminiApiKey` từ Firestore `appConfig/ai` về cache trong RAM (vẫn fallback về `BuildConfig.GEMINI_API_KEY` nếu có hoặc rơi về Offline nếu mất mạng/thiếu cấu hình).
  - **Commit:** `feat(cloud,ai): load Gemini API key from Firestore appConfig with safe fallback`

- **Hợp nhất chốt Lượt 3.4 lên `main`:** Merge `feat/ui-minh` (`Models.kt` + JSON) -> `feat/audio-nam` -> `feat/cloud-long`, test đủ 3 luồng (chuyển `Tùy chỉnh` ↔ `Ban đêm / Ngoài phố / FPS` giữ nguyên cấu hình tay; tìm kiếm thư viện tai nghe lớn mượt; và bản APK xóa key trong `local.properties` vẫn gọi được Gemini nhờ key trên Firestore) trước khi vào **Lượt 3.6**.

### LƯỢT 3.6 — Tinh chỉnh DSP (Auto Makeup Gain, Auto Negative EQ, Đồng bộ Tai nghe) & Sửa lỗi AI (`gemini-4-hydrogen`)
*Mốc vá lỗi và hoàn thiện trải nghiệm nghe/AI trước khi Minh bắt đầu Lượt 4 làm đẹp giao diện: giúp bật/tắt EQ không tụt âm lượng, thanh trượt `Tùy chỉnh` phản ánh đúng đường cong tai nghe đang chọn, đo gu A/B không bị chồng EQ Session 0, và sửa triệt để lỗi model/bảng so sánh AI.*

- **Nhánh `feat/audio-nam` (Nam — DSP Makeup Gain, Auto Negative EQ, Nạp đường cong trực tiếp & Cách ly Session 0 khi A/B):**
  - Cập nhật `DspSessionEffects.kt`: siết Limiter cuối chuỗi (`threshold = -0.1f`, `ratio = 10.0f`) và bổ sung **Auto Makeup Gain** (`computeAutoMakeupGainDb` + `dp.setInputGainAllChannelsTo(...)`, trả `0f` khi tắt EQ) để bù ~`2.5 dB` headroom của `DynamicsProcessing` và mức cắt trung bình 5 dải → bật/tắt EQ hoặc đo gu A/B giữ nguyên độ lớn cảm nhận mà vẫn chống clipping.
  - Cập nhật `EqStateHolder.kt`: ở chế độ `Tùy chỉnh (CUSTOM)`, `effective5BandsDb()` dùng **trực tiếp `proOffsets`** (bỏ cộng ngầm `base * 0.5f`); thêm `withSelectedHeadphone(...)` (nạp thẳng `headphone.to5BandGains()` lên thanh trượt Cơ bản/Nâng cao) và `withAutoNegativeEq()` (trừ toàn dải theo `maxGain > 0` về ngưỡng trần `0.0 dB`).
  - Cập nhật `AudioEngine.kt` + `SoundTestActivity.kt`: thêm `setAbTestBypass(true/false)` tạm tắt DSP Session 0 trong suốt lúc mở màn Đo gu A/B để tránh chồng EQ kép.
  - Cập nhật `fragment_eq.xml` + `EqFragment.kt` + chuỗi `tab2_*`: thêm nút `tab2_btn_auto_neg` (**Auto Negative EQ (0 dB)**) nằm trong `tab2_sliders_container` (tự mờ/khóa theo Profile tự động) kèm Toast thông báo.
  - Bổ sung unit test trong `EqStateSyncTest.kt` và `DspSessionEffectsTest.kt`.
  - **Commit:** `fix(audio,tab2): bổ sung Auto Makeup Gain, Auto Negative EQ và nạp thẳng thông số tai nghe`

- **Nhánh `feat/ui-minh` (Minh — Nạp đường cong từ Tab 1 & Tag Mod phần cứng cho AI):**
  - Cập nhật `DeviceFragment.kt`: khi chọn tai nghe mới (`onHeadphoneSelected`) hoặc nạp danh sách lần đầu khi người dùng chưa kéo tay, gọi `withSelectedHeadphone(...)` để thanh trượt Tab 2 đồng bộ ngay theo đường cong AutoEq chuẩn của tai nghe đó.
  - Cập nhật `AiPromptContext.kt`: thêm `enum class HardwareModTag` (`STOCK` — Nguyên bản Zin, `NO_FILTER_MOD` — Mất lưới lọc / Mod nozzle, `FOAM_TIPS` — Eartips Foam) kèm trường `hardwareMod` trong `AiListeningSnapshot`.
  - Cập nhật `dialog_ai_preset.xml` & chuỗi `tab1_ai_mod_*`, `tab1_ai_compare_heading_*`: thêm `ChipGroup` `chipGroupAiHardware` gồm 3 chip chọn tình trạng vật lý tai nghe.
  - **Commit:** `feat(tab1,ai): nạp đường cong khi chọn tai nghe và thêm tag mod phần cứng`

- **Nhánh `feat/cloud-long` (Long — Sửa lỗi Gemini 4 Hydrogen, đồng nhất bảng Trước–Sau & nối Tag Mod):**
  - Cập nhật `GeminiEqClient.kt`: nâng model chính lên **`gemini-4-hydrogen`** kèm cơ chế tự dự phòng sang **`gemini-3.5-flash-lite`** khi gặp lỗi `404`/`429`/`5xx`; đưa `hardwareMod` và quy tắc ép `explanation` đối chiếu trực tiếp với `baseline_bands` vào prompt.
  - Cập nhật `AiEqAdvisor.kt`: thêm `baselineGainsDb` đúng với `basePresetId` được chọn (hoặc `current5BandsDb` khi ở chế độ `current`), đồng thời áp dụng `hardwareMod.offlineDeltaDb` cả khi chạy Offline fallback.
  - Cập nhật `AiPresetDialog.kt`: sửa cột **Trước** và tiêu đề `tvAiCompareHeading` đối chiếu đúng với `baselineGainsDb` (khớp 100% dấu `+/-` với lời giải thích AI), tách mã lỗi `http_429`/`5xx` cho thông báo quota, và nối chọn `chipGroupAiHardware`.
  - Cập nhật unit test `GeminiEqClientTest.kt` & `AiPresetDialogTest.kt`.
  - **Commit:** `fix(ai): nâng cấp gemini-4-hydrogen, đồng nhất mốc so sánh bảng và nối tag mod`

- **Hợp nhất chốt Lượt 3.6 lên `main`:** Merge theo đúng thứ tự `feat/audio-nam` -> `feat/ui-minh` -> `feat/cloud-long` về `main`, chạy `testDebugUnitTest assembleDebug` và test trên máy thật trước khi bắt đầu **Lượt 4**.

---

## LƯỢT 4 — "Thay Áo Giao Diện" Chuẩn Figma / Mockup & Báo cáo

- **UI Polish (dựa theo `soundiff-interactive.html`):**
  - Nâng cấp `activity_main.xml` thành Đảo đáy Xám kính mờ nổi (`Floating Island`), thêm icon sóng 5 vạch cạnh chữ `SOUNDIFF`, sóng ngang nền chạy liên tục.
  - Làm đẹp Tab 1 (Wave BottomSheet tìm kho tai nghe AutoEq, ảnh PNG trên vòng sóng), Tab 2 (Card EQ bo tròn, 5 cột fader dọc có vạch `0 dB`, Ngăn kéo Trình phát), Tab 3 (icon sóng động bên trái Preset & Folder, nút Lưu màu Xám mờ).
  - **Commit:** `style(ui): polish Soft Stone Studio UI, floating island, wave sheet and animations`
- **Hồ sơ bảo vệ (Minh chủ trì, Nam & Long gửi ảnh máy thật):**
  - Hoàn thiện **Báo cáo Word 8 mục** + **Slide thuyết trình** + chạy thử bảng 10 Test Case & diễn tập sửa code 30 giây.

---

## LƯU Ý CHUNG, CÔNG NGHỆ & MẪU PROMPT CHO CẢ NHÓM

### 1. Lưu ý Môi trường & Công nghệ (Tránh lỗi khi Clone về)
- **Link Repo & Lệnh khởi tạo nhanh cho thành viên:**
  ```bash
  git clone https://github.com/NamV-1612/INT1449_APP.git
  cd INT1449_APP
  git checkout -b feat/ui-minh      # Minh (hoặc feat/audio-nam cho Nam, feat/cloud-long cho Long)
  ```
- **Mở đúng thư mục Android Studio:** `File -> Open` đúng tới thư mục `smart-auto-eq/android/` *(tuyệt đối không mở thư mục `smart-auto-eq` hay `INT1449_APP` ở ngoài, vì `build.gradle.kts` & `gradlew` nằm bên trong `android/`)*.
- **Gradle & JVM:** Dự án dùng **Gradle `8.7` + AGP `8.5.2` + Kotlin `1.9.24`** (yêu cầu JVM từ 8 đến 21). Nếu Android Studio bản mới báo *"Gradle 8.7 is incompatible with JVM 25"* -> bấm ngay nút xanh **`Use JVM 21`** *(hoặc vào `Settings -> Build Tools -> Gradle -> Gradle JVM` chọn JDK 17–21)*.
- **Khóa Stack & Cấm Jetpack Compose:** Bắt buộc viết bằng **Kotlin + Android XML + ViewBinding** (`compileSdk 34`, `minSdk 26`, `targetSdk 34`, `jvmTarget 17`). **Tuyệt đối không dùng Jetpack Compose** *(vì nếu không dặn trước, AI ở máy khác rất hay tự sinh giao diện bằng Compose thay cho file `.xml`, làm gãy khung ViewPager2 + ViewBinding của nhóm)*.
- **Tài nguyên & Dữ liệu có sẵn trên `main` (`db55339`):**
  - `Models.kt` & `EqStateHolder.kt` *(trạng thái tập trung dùng `StateFlow`, có sẵn `effective5BandsDb()`)*.
  - `assets/autoeq_headphones.json` *(đủ 34 mẫu tai nghe chuẩn AutoEq)*.
  - Đích giao diện tham chiếu: `ui-mockup/soundiff-interactive.html` & `ui-mockup/soundiff-figma-board.html` (mở trực tiếp bằng trình duyệt).
- **Quy ước Firebase, API Key & Nhạc mẫu (từ Lượt 2 trở đi):**
  - Ở Lượt 0–1 **chưa** thêm dependency Firebase hay `.mp3`.
  - Tới **Lượt 2**: **chỉ Long** thêm dependency Firebase Firestore/Auth + plugin `google-services` vào `build.gradle.kts` (rồi tạo project trên Firebase Console và gửi `google-services.json` qua nhóm chat cho Minh & Nam chép vào `android/app/google-services.json`, **tuyệt đối không commit/push lên GitHub**).
  - Tới **Lượt 2**: **Nam** tự chép file nhạc mẫu vào `res/raw/` và thêm quyền `<uses-permission android:name="android.permission.FOREGROUND_SERVICE*" />` + `<service android:name=".audio.EqForegroundService" />` vào `AndroidManifest.xml` (cho Hướng 1 `Session 0`).
  - Tới **Lượt 3.2**: `GEMINI_API_KEY` đặt trong `local.properties` (`BuildConfig`) để thử nghiệm nhanh cục bộ, **không hardcode hay đẩy key lên GitHub**.
  - Tới **Lượt 3.4**: Chuyển `GEMINI_API_KEY` sang document `appConfig/ai` trên **Cloud Firestore** (kèm Rule chỉ cho `request.auth != null` đọc, cấm ghi) để mọi bản APK tự đọc key khi chạy online.

### 2. Quy tắc Đặt tên Chuỗi, File Chung & Giữ Lịch sử Git Sạch
- **Quy ước đặt tên chuỗi & ID để không đụng nhau khi Merge:**
  - Khi thêm text song ngữ vào **cả `res/values/strings.xml` lẫn `res/values-en/strings.xml`**, mỗi bạn tự nhóm ở **cuối file** theo tiền tố **`tab1_*` (Minh)**, **`tab2_*` (Nam)**, **`tab3_*` (Long)**.
  - ID trong XML đặt rõ theo chức năng (`android:id="@+id/tab1_btn_sort"`, `tab2_seek_bass`, `tab3_rv_folders`...) để ViewBinding không bị trùng và dễ thay áo ở Lượt 4.
- **Bảo vệ file giao ước chung:** Không tự ý sửa `MainActivity.kt`, `activity_main.xml`, `Models.kt`, `EqStateHolder.kt` khi chưa thống nhất với cả nhóm.
- **Giữ lịch sử Git sạch (không spam commit):** Chỉ `git commit` khi xong **trọn một mốc trong Lượt** (hoặc squash/gộp các commit sửa vặt trước khi `git push`), tuyệt đối không đẩy commit nhỏ lẻ hay để lộ code Lượt sau trước thời điểm ghép nhánh.

### 3. Tại sao phải đi từng Lượt thay vì làm đẹp ngay theo HTML?
- **Tách lỗi Giao diện khỏi lỗi Logic:** Lượt 1 chỉ kéo element XML mặc định (`Button`, `SwitchCompat`, `SeekBar`, `EditText`, `RecyclerView`) + nút ma -> Lượt 2 nối logic chạy thật trên điện thoại -> Lượt 3 biến nút ma (`Đo gu A/B`, `AI & Preset`) thành tính năng thật -> Lượt 4 giữ nguyên logic & `ViewBinding` ID đã ổn định để "thay áo" đẹp chuẩn `ui-mockup/soundiff-interactive.html`.
- **An toàn khi bảo vệ đồ án 30 giây:** Làm từng bước nhỏ giúp **Minh, Nam, Long** đọc hiểu tường tận từng dòng code trong nhánh mình, chỉ vào nút nào sửa được ngay trong 30 giây, và không bị AI sinh đè 1 lần hàng nghìn dòng gây rối.

### 4. Mẫu Prompt Chuẩn Dán Đầu Mỗi Lần Nhờ AI Code
```text
[QUY TẮC BẮT BUỘC KHI CODE SOUNDIFF]
1. Đích đến thiết kế cuối cùng là `ui-mockup/soundiff-interactive.html` và `docs/APP_SPEC_SMART_AUTO_EQ.md`, TUY NHIÊN KHÔNG được làm đẹp hay làm gộp tất cả ngay lúc này.
2. Bắt buộc viết bằng Kotlin + Android XML + ViewBinding, tuyệt đối KHÔNG dùng Jetpack Compose (`compileSdk 34`, `minSdk 26`, `targetSdk 34`, `Gradle JVM 21`).
3. Tuân thủ đúng ranh giới thư mục trong `docs/CODE_DIVISION.md`. Không tự ý sửa `MainActivity.kt`, `activity_main.xml`, `Models.kt`, `EqStateHolder.kt` trừ khi được yêu cầu. Khi thêm chuỗi vào `res/values/strings.xml` & `res/values-en/strings.xml`, luôn đặt ở cuối file với tiền tố `tab1_` (Minh) / `tab2_` (Nam) / `tab3_` (Long).
4. Chỉ làm ĐÚNG phạm vi LƯỢT HIỆN TẠI, tách UI trong XML + đặt `android:id` rõ ràng để Lượt 4 dễ thay áo giao diện mà không đụng logic:
   - Lượt 1: Chỉ dựng XML thô bằng thành phần mặc định của Android (`TextView`, `Button`, `SwitchCompat`, `SeekBar`, `EditText`, `RecyclerView`) + nút ma (bấm chỉ hiện Toast hoặc chưa xử lý). Chưa nối AudioFX, JSON thật hay Firebase.
   - Lượt 2: Chỉ lắp logic cốt lõi của Tab hiện tại trên nền XML thô Lượt 1 (giữ nguyên các nút ma thuộc Lượt 3; chỉ Long mới thêm dependency/plugin Firebase vào `build.gradle.kts`).
   - Lượt 2.5: Sửa các lỗi đồng bộ giữa 3 Tab trên nhánh riêng (`fix(...)`) rồi merge chốt `main` mốc Lượt 2 trước khi sang Lượt 3.
   - Lượt 3.1: Biến nút ma thành tính năng thật chạy 100% offline (`SoundTestActivity` cho Nam; `PresetCatalog` + `dialog_ai_preset` + `AiPresetDialog` + bộ từ khóa Offline `AiEqAdvisor` cho Long; `AiPromptContext` ngữ cảnh tai nghe & chip gợi ý VI/EN cho Minh).
   - Lượt 3.2: Tích hợp Gemini REST API (`GeminiEqClient` + `AiEqAdvisor` cho Long đọc `GEMINI_API_KEY` từ `local.properties`, fallback Offline; nâng cấp UI `dialog_ai_preset` + `AiPresetDialog` hiển thị chip động, badge `Gemini AI`/`Offline` & bảng dB Trước -> Sau cho Minh; nâng cấp Đo gu A/B 10 bước phổ rộng + tách nguồn phát & đồng bộ Cơ bản/Nâng cao cho Nam).
   - Lượt 3.4: Mở rộng kho tai nghe AutoEq + 3 profile theo graph gốc `bandsForContext` (`Models.kt` + `autoeq_headphones.json` cho Minh); tách `Tùy chỉnh` với Profile Auto + banner khóa thanh trượt Tab 2 (`EqStateHolder` + `EqFragment` cho Nam); đọc `GEMINI_API_KEY` từ Cloud Firestore `appConfig/ai` (`GeminiEqClient` cho Long).
   - Lượt 3.6: Hoàn thiện DSP (`DspSessionEffects` Limiter `-0.1 dB / ratio 10` + Auto Makeup Gain `setInputGainAllChannelsTo`, `EqStateHolder` `withAutoNegativeEq` + nạp thẳng đường cong tai nghe không cộng ngầm, `AudioEngine` bypass Session 0 khi A/B cho Nam); nối `withSelectedHeadphone` ở `DeviceFragment` + thêm `HardwareModTag` & chip phần cứng ở `AiPromptContext` / `dialog_ai_preset.xml` (Minh); dùng `gemini-4-hydrogen` fallback `gemini-3.5-flash-lite` + sửa đồng nhất mốc bảng Trước–Sau `baselineGainsDb` ở `GeminiEqClient` / `AiEqAdvisor` / `AiPresetDialog` (Long).
   - Lượt 4: Giữ nguyên logic & ViewBinding ID, chỉ nâng cấp XML/Drawable/Animation khớp `ui-mockup/soundiff-interactive.html`.
```
