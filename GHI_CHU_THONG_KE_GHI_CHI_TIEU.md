# Spendly – Các chức năng chính đã hoàn thiện (báo cáo lần 1)

## Đã làm (dữ liệu thật, theo từng tài khoản)
- **Ghi giao dịch**: thêm / sửa / xóa; khoản chi & khoản thu; ngày (tối đa +1 năm); số tiền tự thêm dấu chấm; kiểm tra dữ liệu. Sau khi lưu khoản chi, nếu danh mục đã gần (≥80%) hoặc vượt hạn mức tháng thì báo ngay.
- **Lịch sử**: lọc Tất cả / Chi / Thu, tìm kiếm không dấu, chạm để sửa; khoản đã đánh giá có nhãn "Đáng / Tạm được / Hối tiếc".
- **Thống kê**: Tuần / Tháng / Năm × biểu đồ Cột / Tròn, so sánh cùng kỳ, chi tiết theo danh mục (kể cả danh mục tự tạo), thẻ ngân sách.
- **Trang chủ**: số liệu thật, ngày/buổi thật, thẻ "Chi hôm nay" thật, banner cảnh báo vượt hạn mức, nhắc đánh giá các khoản chi 1–7 ngày trước chưa đánh giá.
- **Danh mục**: thêm / sửa (tên, biểu tượng, màu) / xóa (giao dịch được chuyển sang danh mục bạn chọn, không mất dữ liệu); không trùng tên (không phân biệt hoa thường, dấu); luôn còn ít nhất 1 danh mục mỗi loại; "Khác" không xóa được (dự phòng).
- **Ngân sách**: ngân sách tháng + hạn mức theo từng danh mục, tính từ giao dịch tháng này (An toàn < 80% · Gần hạn mức ≥ 80% · Vượt ≥ 100%).
- **Ghi bằng giọng nói**: dùng nhận giọng nói của hệ thống (tiếng Việt) → tách số tiền / tên / danh mục / ngày → thẻ xem lại (sửa được) → Lưu. Có ô gõ câu thay cho giọng nói. Số tiền ≥ 1.000.000 đ phải xác nhận lại.
- **Trợ lý**: trả lời bằng quy tắc trên dữ liệu của bạn (chi nhiều nhất, còn bao nhiêu ngân sách, hạn mức, tuần/tháng này, giao dịch gần đây, hối tiếc, gợi ý tiết kiệm); câu có số tiền → bản nháp khoản chi, chỉ lưu khi bấm "Lưu" (hoặc "Sửa" để mở form đầy đủ).
- **Đánh giá khoản chi & Nhật ký hối tiếc**: đánh giá Đáng / Tạm được / Hối tiếc + lý do; nhật ký thống kê tiền hối tiếc tháng này, % tổng chi, lý do hay gặp, danh mục tốn nhất.
- **Cài đặt**: xuất toàn bộ giao dịch ra CSV (hộp thoại "Lưu thành…" của hệ thống, không cần cấp quyền, mở được bằng Excel), xóa toàn bộ dữ liệu giao dịch (có xác nhận), lối tắt tới nhật ký.
- **Giao diện & màu sắc (bản mới)**: toàn bộ màu đi qua một bộ "token" (`spendly_*`) có bản sáng/tối + màu nhấn (Tím / Xanh dương / Xanh lá / Cam) lấy từ `?attr/colorPrimary`; đổi màu nhấn trong Cài đặt thì cả app, kể cả thanh điều hướng, đổi theo ngay. Sáng/Tối/Hệ thống cũng áp dụng ngay.
- **Thanh điều hướng**: tab đang chọn có nền "viên thuốc" + icon/chữ đổi màu + chữ đậm; nút "+" tròn nổi ở giữa; màu theo màu nhấn.
- **Bong bóng chat AI**: nút tròn nổi phía trên thanh điều hướng ở Trang chủ / Lịch sử / Thống kê / Cài đặt, chạm để mở Trợ lý. (Thiết kế Figma của bong bóng chưa được xem nên hình dáng có thể khác.)
- **Dữ liệu mẫu**: Cài đặt → "Nạp dữ liệu mẫu (3 tháng)" (hoặc chạm banner trên Trang chủ khi tài khoản trống). Mọi giao dịch mẫu có ghi chú "Dữ liệu mẫu", xóa riêng được bằng "Xóa dữ liệu mẫu"; ngân sách/hạn mức chỉ được đặt nếu bạn chưa tự đặt.
- **Trang chủ – điều hướng**: Tiện ích: Ngân sách → Ngân sách, Quét hóa đơn → màn quét (chưa có OCR), Báo cáo chi tiêu → Thống kê, Cài đặt → Cài đặt; nút tìm kiếm → Lịch sử; ảnh hồ sơ → Cài đặt; 4 lối tắt danh mục → form thêm chi tiêu với danh mục chọn sẵn. Trợ lý AI mở bằng bong bóng chat.
- **Điều hướng**: nút mũi tên "‹" và nút Back của hệ thống quay về đúng màn hình trước.

## Quy ước (có thể đổi)
- Ngân sách tuần = tháng ÷ 4; năm = tháng × 12. Tuần bắt đầu thứ Hai. Thống kê chỉ tính khoản chi.
- Cơ sở dữ liệu SQLite nâng từ phiên bản 1 lên 2 (thêm cột đánh giá); dữ liệu cũ giữ nguyên. Dữ liệu và danh mục không đưa vào sao lưu đám mây.

## Giới hạn thật của bản này (không giả vờ)
- **Quét hóa đơn**: CHƯA làm. Cần camera + thư viện OCR (vd. ML Kit), em chưa thêm dependency. Màn hình chỉ giải thích và chuyển sang nhập tay, không lưu giao dịch giả.
- **Giọng nói**: phụ thuộc dịch vụ nhận giọng nói của máy (thường là Google, nhiều máy cần mạng). Máy ảo thường không có → dùng ô gõ câu. Bộ phân tích là quy tắc (không phải AI) nên có thể nhận sai → luôn có bước xem lại.
- **Trợ lý**: không phải AI/LLM; chỉ hiểu một số dạng câu, câu khác trả về hướng dẫn.
- Danh mục tự tạo dùng biểu tượng chung (màu riêng); emoji chỉ hiện ở màn Danh mục / Ngân sách / Đánh giá.
- Chưa có: nhắc nhở (notification), đồng bộ đám mây, đổi thứ tự danh mục, ảnh hóa đơn.

## Kiểm thử
- 115 unit test JVM đều qua: giao dịch, thống kê, danh mục, hạn mức, hối tiếc, CSV, bộ phân tích câu tiếng Việt, trợ lý, dữ liệu mẫu, đăng ký/đăng nhập.
- Phần giao diện chỉ được kiểm tra kiểu (type-check) với bộ stub tự viết, kiểm tra tài nguyên (id/drawable/string) và XML hợp lệ; câu lệnh nâng cấp SQLite chạy thử bằng SQLite trên máy tính.
- **Chưa build bằng Gradle/Android Studio và chưa chạy trên máy ảo/máy thật** – cần Sync + Run để xác nhận giao diện, nhận giọng nói và xuất CSV.
