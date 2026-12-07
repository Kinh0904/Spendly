# Notes
Android App Development


Dự án báo cáo cuối kỳ môn Lập trình trên Điện thoại di động.

Tổng quan về đề tài:

Tên đề:  Xây dựng ứng dụng quản lý chi tiêu cho cá nhân.
  Mục đích: Hoàn thành yêu cầu báo cáo bộ môn chuyên ngành, phù hợp với thực tiễn, công nghệ hiện tại.
  Cấu trúc dự án:
  IDE: Xây dựng hoàn toàn bằng Android Studio.
  NNLT: Kotlin + XMLViews, sql.
  
  Yêu cầu kỹ thuật:
    Đồng bộ trên các thiết bị Android từ Android 11 (API30) trở lên.
    Sử dụng hầu hết các views, constrants,... đã được học trên lớp lý thuyết.
  Phương pháp xây dựng:
    Thông tin về nhánh hoạt động:
      Nhánh chính:
          main: Chứa bản hoàn thiện cuối cùng.
          develop: Xây dựng, thử nghiệm chức năng.
          hotfix: Sửa lỗi xuất hiện trong bản release.
          release: Bản đóng gói (apk).
      nhánh xây dựng tính năng:
        feature/tinh-nang_ten-thanh-vien: Tên đặt bắt buộc, nghiêm cấm push thẳng lên main.
    Lưu ý:   mỗi thành viên được giao phần nào, chỉ được thành viên đó thực hiện merge phần của mình vào develop, chỉ có trưởng nhóm merge lên main.
            Không tùy biến, chỉnh sửa file không thuộc tính năng, nếu bắt buộc, phải comment trong source code.
  Cuối cùng, tất cả commit sẽ được phân loại theo từng thành viên để đánh giá hiệu suất làm bài.
  --Hết--
