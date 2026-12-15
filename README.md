# Spendly – Ứng dụng quản lý chi tiêu cá nhân

Đồ án môn Lập trình thiết bị di động – Nhóm T3, lớp 126LTTD01.
Ứng dụng Android viết bằng Kotlin + XML (ViewBinding), một Activity chứa các Fragment.

## Chức năng chính

- Đăng ký, đăng nhập, ghi nhớ đăng nhập, quên mật khẩu, đổi mật khẩu và sửa thông tin tài khoản
- Ghi khoản thu/chi theo 3 cách: nhập tay, nói bằng giọng nói, quét hóa đơn bằng camera (ML Kit, chạy trên máy)
- Lịch sử giao dịch: tìm kiếm, lọc thu/chi, sửa, xóa
- Thống kê theo tháng, theo danh mục (biểu đồ cột, biểu đồ tròn)
- Hạn mức chi theo danh mục, cảnh báo khi gần hoặc vượt hạn mức
- Quản lý danh mục, giao dịch định kỳ hằng tháng, nhắc nhở bằng thông báo
- Đánh giá khoản chi (đáng / tạm được / hối tiếc), trợ lý trò chuyện, xuất CSV
- Giao diện sáng/tối, đổi màu nhấn, nạp/xóa dữ liệu mẫu để demo

## Lưu trữ dữ liệu – không có server, không có trang admin

Toàn bộ dữ liệu nằm trên điện thoại của người dùng:

- **SQLite** `spendly_transactions.db`: bảng `transactions`. Cấu trúc xem tại [`docs/spendly_schema.sql`](docs/spendly_schema.sql).
  Ứng dụng tự tạo CSDL ở lần chạy đầu, không cần chạy tệp SQL.
- **SharedPreferences**: tài khoản (mật khẩu đã băm PBKDF2), danh mục, hạn mức, giao dịch định kỳ, nhắc nhở, giao diện.

Vì dữ liệu không gửi lên máy chủ nên dự án **không có phần quản trị (admin)**: mỗi tài khoản chỉ xem dữ liệu của chính mình trên máy đó.

## Yêu cầu

- Android Studio bản hỗ trợ Android Gradle Plugin 9.3 (dùng JDK đi kèm Android Studio)
- Android SDK Platform 37 (compileSdk và targetSdk = 37)
- Máy ảo hoặc điện thoại Android 8.0 (API 26) trở lên
- Internet ở lần mở dự án đầu tiên để Gradle tải thư viện

Quyền ứng dụng xin khi dùng: micro (ghi bằng giọng nói), camera (quét hóa đơn), thông báo (nhắc nhở, Android 13+).
Trên máy ảo không có micro/camera vẫn dùng được: gõ câu ở màn Ghi bằng giọng nói, chọn ảnh hóa đơn từ thư viện.

## Cài đặt và chạy

1. Giải nén tệp mã nguồn (hoặc `git clone https://github.com/Kinh0904/Spendly.git`).
2. Mở Android Studio → **Open** → chọn thư mục `Spendly`.
3. Chờ **Gradle Sync** chạy xong.
4. Chọn cấu hình `app`, chọn máy ảo hoặc điện thoại, bấm **Run**.

Tệp `.aab` nộp kèm dùng để phát hành (Google Play), không cài trực tiếp lên máy được; muốn chạy thử thì dùng bước 4.

## Dùng thử nhanh

1. Màn hình đầu tiên → **Đăng ký** một tài khoản (lưu trên máy) → đăng nhập.
2. Vào **Cài đặt** → **Nạp dữ liệu mẫu (3 tháng)** để có sẵn giao dịch, thống kê, cảnh báo hạn mức.
3. Thử thêm khoản chi bằng nút **+** ở giữa thanh điều hướng (nhập tay / giọng nói / quét hóa đơn).
4. Xóa dữ liệu mẫu: **Cài đặt** → **Xóa dữ liệu mẫu**.

## Kiểm thử

Unit test cho phần logic (phân tích câu nói, đọc hóa đơn, ngân sách, định kỳ, tài khoản...) nằm trong `app/src/test`.

```
gradlew test
```

(PowerShell: `.\gradlew test`) hoặc trong Android Studio: chuột phải thư mục `app/src/test` → **Run Tests**.

## Cấu trúc mã nguồn

```
app/src/main/java/com/example/spendly/
├── data/          lưu trữ: SQLite, SharedPreferences, việc chạy nền (WorkManager)
├── domain/        logic thuần Kotlin: giao dịch, ngân sách, thống kê, phân tích câu nói, đọc hóa đơn, định kỳ
├── presentation/  giao diện: các Fragment theo từng màn hình
└── utils/         điều hướng, giao diện (màu, sáng/tối), dữ liệu mẫu
```
