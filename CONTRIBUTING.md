# HƯỚNG DẪN ĐÓNG GÓP & QUY TRÌNH LÀM VIỆC NHÓM (`CONTRIBUTING`)

Tài liệu này quy định quy tắc làm việc trên GitHub cho nhóm **3 thành viên** trong suốt 12 ngày phát triển ứng dụng **Smart Auto-EQ (INT1449)** nhằm tránh xung đột code và đảm bảo cả 3 thành viên đều nắm vững phần code của mình khi bảo vệ.

---

## 1. Thiết lập Môi trường (Environment Setup)
- Thống nhất dùng cùng phiên bản **Android Studio**, **JDK 17** và **compileSdk / targetSdk** do TV1 cấu hình ở bước dựng khung đầu tiên.
- Bật sẵn `viewBinding = true` trong `app/build.gradle.kts`.
- Các file nhạy cảm (`local.properties`, `app/google-services.json`, `*.jks` / `*.keystore`) **không bao giờ** commit lên Git (đã được chặn trong `.gitignore`). Mỗi thành viên tự chép file cấu hình vào máy khi clone repo.

---

## 2. Quy tắc Đặt tên Nhánh & Luồng Git (Branch Naming & Git Workflow)
Nhóm sử dụng **1 nhánh chính** và **3 nhánh tính năng cố định**:
- `main`: Chứa code ổn định, luôn build và chạy được trên máy thật.
- `feat/ui-minh`: Nhánh của **Minh (TV1)** (`MainActivity`, Theme/Song ngữ, `ui/device/`, `HeadphoneRepository`, `AiPromptContext` & UI `AiPresetDialog`, Báo cáo/Slide).
- `feat/audio-nam`: Nhánh của **Nam (TV2)** (`audio/` Session 0, `ui/eq/`, `ui/soundtest/`).
- `feat/cloud-long`: Nhánh của **Long (TV3)** (`ui/presets/`, `data/PresetCatalog.kt`, `AiEqAdvisor.kt`, `GeminiEqClient.kt`).

**Luồng thao tác hằng ngày:**
```bash
# Trước khi bắt đầu code, luôn kéo code mới nhất từ main về nhánh mình
git checkout feat/audio-nam
git pull origin main

# Sau khi làm xong 1 chức năng nhỏ -> commit và push lên nhánh riêng
git add .
git commit -m "feat(eq): add session 0 foreground service"
git push origin feat/audio-nam
```

---

## 3. Quy ước Commit (Commit Convention)
Viết ngắn gọn bằng tiếng Anh hoặc tiếng Việt không dấu theo cấu trúc `<loại>(<phạm vi>): <nội dung>`:
- `feat(m1): ...` — Thêm tính năng mới (phạm vi `m1`, `m2`, `m3`, `common`, `docs`).
- `fix(m2): ...` — Sửa lỗi logic hoặc UI.
- `ui(m3): ...` — Chỉnh sửa giao diện XML, màu sắc, khoảng cách.
- `docs: ...` — Cập nhật `README.md`, tài liệu đặc tả, báo cáo.

---

## 4. Tiêu chuẩn Code & Ranh giới File (Coding Standards)
- **Đúng thư mục & phạm vi:**
  - **Minh (TV1)** phụ trách `MainActivity.kt`, `res/values*`, `ui/device/`, `HeadphoneRepository.kt`, `data/AiPromptContext.kt` (`activity_main.xml`, `fragment_device.xml`, `item_headphone.xml`, nâng cấp UI `dialog_ai_preset.xml`/`AiPresetDialog.kt` ở Lượt 3.2) và Báo cáo/Slide.
  - **Nam (TV2)** phụ trách `audio/` (`AudioEngine.kt`, `EqForegroundService.kt`), `ui/eq/` và `ui/soundtest/` (`fragment_eq.xml`, `EqFragment.kt`, `EqCurveView.kt`, `activity_sound_test.xml`, `SoundTestActivity.kt`).
  - **Long (TV3)** phụ trách `ui/presets/`, `data/PresetCatalog.kt` (`fragment_presets.xml`, `dialog_save_sync.xml`, khung `dialog_ai_preset.xml`/`AiPresetDialog.kt` Lượt 3.1, `AiEqAdvisor.kt`, `GeminiEqClient.kt`).
- **Bảo vệ file giao ước (`data/Models.kt`, `audio/EqStateHolder.kt`):** Không tự ý đổi tên trường hoặc chữ ký hàm khi chưa thống nhất với 2 bạn còn lại.
- **ViewBinding bắt buộc:** Không dùng `findViewById`; đặt `android:id` rõ ràng theo chức năng (ví dụ: `switchMasterEq`, `rvHeadphones`, `sliderBassBoost`).
- **Viết code phẳng, dễ đọc:** Khi nhờ AI hỗ trợ sinh code, luôn kiểm tra lại để loại bỏ các lớp trừu tượng dư thừa — đảm bảo người sở hữu module hiểu từng dòng.

---

## 5. Quy tắc Merge / Pull Request & Kiểm thử Tối thiểu
Trước khi merge nhánh cá nhân vào `main`, bắt buộc tự kiểm tra 3 điều:
1. Đã `git pull origin main` về nhánh mình và xử lý hết conflict (nếu có).
2. Project **Build thành công (0 error)** trong Android Studio.
3. Đã chạy thử tính năng vừa làm trên **điện thoại Android thật** (không test chay trên máy ảo rồi push thẳng).

*(Khi có lỗi phát sinh trong lúc làm việc, trao đổi trực tiếp trong nhóm chat để sửa nhanh theo nhánh phụ trách, không cần tạo Issue thủ công).*

---

## 6. Tiêu chí Hoàn thành (Definition of Done)
Một chức năng chỉ được đánh dấu hoàn thành khi:
- [ ] Giao diện `.xml` bám sát bản thiết kế Figma đã chốt.
- [ ] Không crash khi mất mạng, rút tai nghe đột ngột, hoặc từ chối quyền `RECORD_AUDIO`.
- [ ] Thành viên phụ trách nắm rõ vị trí file `.xml` và `.kt`, có thể **tự sửa màu / text / tham số logic trong 30 giây** khi giảng viên yêu cầu kiểm tra tại chỗ.
