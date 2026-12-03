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
- `feat/m1-device`: Nhánh làm việc của **Thành viên 1** (`member1_device/`).
- `feat/m2-eq`: Nhánh làm việc của **Thành viên 2** (`member2_eq/`).
- `feat/m3-cloud`: Nhánh làm việc của **Thành viên 3** (`member3_community/`).

**Luồng thao tác hằng ngày:**
```bash
# Trước khi bắt đầu code, luôn kéo code mới nhất từ main về nhánh mình
git checkout feat/m2-eq
git pull origin main

# Sau khi làm xong 1 chức năng nhỏ -> commit và push lên nhánh riêng
git add .
git commit -m "feat(m2): add basic/pro eq mode toggle"
git push origin feat/m2-eq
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
- **Đúng thư mục & tiền tố:**
  - TV1 chỉ sửa trong `member1_device/` và layout `m1_*.xml`.
  - TV2 chỉ sửa trong `member2_eq/` và layout `m2_*.xml`.
  - TV3 chỉ sửa trong `member3_community/` và layout `m3_*.xml`.
- **Bảo vệ file dùng chung (`common/`):** Không tự ý đổi tên trường hoặc chữ ký hàm trong `Models.kt`, `EqStateHolder.kt`, `FirebaseHelper.kt` khi chưa báo và thống nhất với 2 bạn còn lại.
- **ViewBinding bắt buộc:** Không dùng `findViewById`; đặt `android:id` rõ ràng theo mẫu `<prefix>_<loại>_<tên>` (ví dụ: `m2_btn_toggle_eq`, `m1_rv_headphones`).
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
