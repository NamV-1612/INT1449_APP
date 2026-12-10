# Kiểm thử Tab 3 — Lượt 2, mốc 2.1

Mốc 2.1 chỉ dùng SharedPreferences, không cần Firebase hoặc google-services.json.
Mở thư mục android/ trong Android Studio để chạy. Chưa có chức năng cloud của mốc 2.2.

## Các bước thử trên máy

1. Mở Kho lưu lần đầu: danh sách trống, không còn ba cấu hình giả của Lượt 1.
2. Bấm + Lưu cấu hình hiện tại, nhập tên rồi Lưu. Tên trống phải báo lỗi.
3. Khi Tab 1 chưa triển khai chọn tai nghe, cấu hình được lưu vào thư mục
   “Chưa chọn tai nghe”. Đây là trạng thái hợp lệ, không tự tạo tai nghe mẫu.
4. Lưu thêm một cấu hình: hai mục nằm chung thư mục. Bấm tiêu đề để thu gọn/xổ.
5. Bấm Áp dụng: hiện nhãn đang áp dụng, vẫn ở Tab 3. EqStateHolder nhận lại
   tai nghe, context, bật/tắt EQ, chế độ cơ bản/nâng cao, cả 3/5 dải,
   BassBoost và Virtualizer. Trạng thái phát nhạc và mã đồng bộ được giữ nguyên.
6. Đóng hẳn ứng dụng rồi mở lại: các cấu hình vẫn còn. Việc tự áp dụng lại EQ
   sau khi khởi động không thuộc mốc này; bấm Áp dụng để chọn cấu hình.
7. Bấm Xóa rồi Hủy: cấu hình vẫn còn. Xác nhận Xóa: cấu hình biến mất và
   không trở lại sau khi mở lại ứng dụng. Xóa cấu hình không reset EQ đang nghe.
8. Đổi VI/EN và Sáng/Tối: tên cấu hình người dùng giữ nguyên, nhãn giao diện đổi ngôn ngữ.
9. Thử tên dài 60 ký tự, màn hình nhỏ và xoay màn hình: nội dung vẫn cuộn được,
   tên dài rút gọn bằng dấu ba chấm trong danh sách.
10. Sau khi ghép Tab 1/2: lưu với hai tai nghe khác nhau để kiểm tra tách thư mục;
    thay đổi thanh EQ rồi áp dụng lại để kiểm tra đầy đủ thông số.

## Kiểm thử tự động

Trong android/:

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```

PresetCodecTest kiểm tra JSON, snapshot độc lập với mảng mutable, chế độ cơ bản/
nâng cao, không cộng Auto-EQ hai lần, giữ trạng thái phát nhạc, nhóm theo ID tai nghe
và từ chối dữ liệu lỗi. Kho lưu lỗi được giữ nguyên, không tự xóa/ghi đè.

Dữ liệu máy nằm trong SharedPreferences tab3_preset_vault, khóa presets_v1.
Gỡ ứng dụng hoặc xóa dữ liệu ứng dụng sẽ xóa kho máy.
