# Context dự án Android Spendly

Tài liệu này mô tả mã nguồn trong working tree hiện tại tại thời điểm đọc ngày 2026-12-07. Đây là bản handoff để người khác hoặc model khác có thể hiểu cấu trúc, chức năng, dữ liệu và giới hạn của ứng dụng trước khi chỉnh sửa.

## Phạm vi và trạng thái nhánh

- Folder dự án: `D:\Projects\Androids\Spendly1\Spendly`.
- Nhánh đang được đọc: `feature/xuat_du_lieu`.
- Không chuyển nhánh trong lúc đọc. `main` và nhánh hiện tại đã phân kỳ (3 commit chỉ có ở `main`, 7 commit chỉ có ở nhánh hiện tại). Context này phản ánh đúng source trong folder đang mở.
- Working tree hiện có nhiều file mã nguồn, giao diện và tài nguyên đã sửa nhưng chưa commit, cùng các file AI mới thêm. Nội dung bên dưới phản ánh các sửa đổi đó; không nên coi tất cả đã được build/chạy xác nhận.
- Có file `Bro-AI_handoff.md` chưa được Git theo dõi ở root; file đó là export lịch sử Bro-AI trước đây, không thuộc ứng dụng Spendly và không được dùng làm source mô tả app.
- `README.md` hiện chỉ có nội dung mẫu “Android App Development”. Mô tả tính năng chi tiết hơn nằm trong `GHI_CHU_THONG_KE_GHI_CHI_TIEU.md`, nhưng một số ghi chú trong đó không còn khớp hoàn toàn với các màn hình hiện tại; các khác biệt đã được nêu ở cuối tài liệu này.

## Tổng quan

Spendly là ứng dụng Android quản lý thu chi cá nhân, giao diện tiếng Việt, lưu dữ liệu trên thiết bị và phân tách theo tài khoản nội bộ. Người dùng có thể ghi khoản thu/chi, xem lịch sử, ngân sách, thống kê, ghi bằng giọng nói và hỏi trợ lý dựa trên dữ liệu giao dịch.

Ứng dụng hiện là bản native Kotlin dùng XML và View Binding. Không thấy Compose, Room, Retrofit hay Firebase. Phần lớn dữ liệu và nghiệp vụ vẫn xử lý cục bộ, nhưng Trợ lý Báo cáo hiện có client HTTP gọi AI server từ xa; màn hình vẫn có parser tạo bản nháp và chế độ trả lời offline.

## Công nghệ và cấu hình build

| Thành phần | Cấu hình trong source |
| --- | --- |
| Module | Một Android application module: `:app` |
| Namespace / application ID | `com.example.spendly` |
| Ngôn ngữ | Kotlin; tương thích Java source/target 11 |
| UI | Android Views, XML layouts, View Binding, Fragments |
| Android | `minSdk 26`, `targetSdk 37`, `compileSdk 37` |
| Phiên bản app | `versionCode 1`, `versionName 1.0` |
| Android Gradle Plugin | 9.3.3 theo version catalog |
| Thư viện chính | AndroidX Activity/AppCompat/Core/ConstraintLayout, Material Components; gọi HTTP bằng `HttpURLConnection` |
| Unit test | JUnit 4.13.2 |
| Instrumentation test | AndroidX JUnit 1.3.0, Espresso 3.7.0 |
| View Binding | Bật trong `app/build.gradle.kts` |

Build release hiện tắt optimization/minification. Manifest khai báo quyền `RECORD_AUDIO`, `INTERNET` và truy vấn dịch vụ Android Speech Recognition. Không có quyền Camera; quét hóa đơn vẫn chưa có OCR.

## Cấu trúc mã nguồn

```text
app/src/main/java/com/example/spendly/
├── MainActivity.kt                 # host Fragment và điều hướng cấp ứng dụng
├── data/
│   ├── auth/                       # tài khoản, phiên đăng nhập, băm mật khẩu
│   └── transaction/                # SQLite và SharedPreferences repositories
├── domain/
│   ├── auth/                       # kiểm tra/chuẩn hóa dữ liệu đăng nhập
│   ├── nlp/                        # phân tích câu chi tiêu và trợ lý quy tắc
│   └── transaction/                # mô hình và logic thu chi/thống kê/ngân sách
├── presentation/                   # các Fragment, ViewModel, adapter và biểu đồ
└── utils/                          # điều hướng, theme, nạp dữ liệu mẫu

app/src/main/res/
├── layout/                        # màn hình và các view/card dùng chung
├── drawable/, color/               # vector icons, nền, selectors
└── values/, values-night/          # strings, theme, màu, typography, dimens
```

### Điều hướng

- `MainActivity` là Activity duy nhất, chứa `fragment_container` và tự hiển thị `LoginFragment` nếu chưa có session; nếu có session “Lưu đăng nhập” thì vào `HomeFragment`.
- Điều hướng được thực hiện thủ công bằng `FragmentManager`, không dùng Navigation Component.
- Home, Lịch sử, Thống kê, Cài đặt, Đăng nhập và Đăng ký là các màn hình cấp cao: thay fragment và xóa back stack.
- Form nhập giao dịch, danh mục, ngân sách, giọng nói, quét hóa đơn, trợ lý, đánh giá và nhật ký được mở như màn hình phụ, thêm vào back stack.
- `NavigationHelper` kết nối thanh điều hướng dưới với Home, Lịch sử, Thêm, Thống kê và Cài đặt. Nút Thêm mở lựa chọn nhập tay, giọng nói hoặc quét hóa đơn.

## Các chức năng hiện có

### Tài khoản và đăng nhập

- Đăng ký tên, email, số điện thoại tùy chọn, mật khẩu và xác nhận mật khẩu.
- Email được chuẩn hóa chữ thường; số điện thoại Việt Nam được chuẩn hóa; email và số điện thoại không được trùng.
- Mật khẩu mới tối thiểu 8 ký tự, phải có chữ và số; giới hạn 128 ký tự.
- Mật khẩu được băm PBKDF2-HMAC-SHA256 với salt ngẫu nhiên riêng cho từng tài khoản, 100.000 vòng mặc định.
- Account JSON và tùy chọn session ID nằm trong private `SharedPreferences` (`spendly_auth_prefs`), key `accounts_json` và `session_user_id`. Trên thiết bị, file tương ứng là `shared_prefs/spendly_auth_prefs.xml` trong app-private internal storage của package `com.example.spendly`.
- JSON tài khoản có ID, họ tên, email, điện thoại, password hash, salt, số vòng PBKDF2 và thời điểm tạo; mật khẩu thô không được lưu. Session ID chỉ được ghi xuống khi người dùng bật “Lưu đăng nhập”; session chưa lưu chỉ tồn tại trong bộ nhớ tiến trình.
- Backup rules loại trừ file tài khoản/session cùng database giao dịch và prefs ngân sách/danh mục khỏi cloud backup và device transfer. Vì vậy đây là tài khoản cục bộ theo thiết bị, không phải tài khoản server.
- Đăng ký xong không tự đăng nhập; màn hình đăng nhập được điền sẵn email.
- Đăng nhập nhận email hoặc số điện thoại. Checkbox “Lưu đăng nhập” quyết định có ghi session ID để mở app lần sau hay không.
- Đây là cơ chế tài khoản cục bộ trên một thiết bị, không phải xác thực server hay đồng bộ nhiều thiết bị.

### Giao dịch và lưu trữ

- Mô hình `Transaction` gồm ID, `userId`, loại `EXPENSE`/`INCOME`, số tiền dương tính theo VND, category ID, tiêu đề, ghi chú, ngày, cảm nhận `Worth` và lý do đánh giá.
- SQLite database `spendly_transactions.db`, hiện schema version 2. Bảng `transactions` có index theo user và ngày; migration 1→2 thêm cột đánh giá mà giữ dữ liệu cũ.
- `TransactionRepository` lọc thao tác theo `userId`; hỗ trợ thêm một/nhiều giao dịch, sửa, xóa theo ID, xóa theo ghi chú, đọc một giao dịch và đọc toàn bộ mới nhất trước.
- Danh mục, ngân sách và hạn mức lưu trong SharedPreferences riêng, key gắn với user ID. Mỗi lần đọc/ghi giao dịch ở UI hiện gọi trực tiếp, không có lớp async/coroutine.
- Form thu/chi dùng chung cho thêm/sửa/xóa; hỗ trợ ngày đến tối đa 366 ngày trong tương lai, nhập số tiền có định dạng, ghi chú, chọn danh mục và giữ nguyên đánh giá cũ khi sửa.
- Nếu để trống tiêu đề, tên danh mục được dùng làm tiêu đề. Sau khi lưu chi tiêu, app nhắc nếu hạn mức danh mục đã đạt 80% hoặc vượt.

### Danh mục

- Có danh mục mặc định cho ăn uống, mua sắm, hóa đơn, đi lại, giải trí, khác; và lương, thưởng, được tặng, thu khác.
- Mỗi tài khoản có thể thêm/sửa tên, emoji, màu và xóa danh mục. Tên được kiểm tra rỗng, độ dài, trùng không phân biệt hoa thường/dấu.
- Không thể xóa danh mục “Khác” dự phòng; mỗi loại thu/chi phải còn ít nhất một danh mục.
- Khi xóa danh mục, người dùng chọn danh mục cùng loại để chuyển toàn bộ giao dịch sang đó; hạn mức của danh mục cũ cũng bị xóa.

### Home và lịch sử

- Home tổng hợp chi tháng này, so sánh tháng trước, biểu đồ cột 6 tháng, chi hôm nay, 4 giao dịch gần nhất, các danh mục chi lớn và banner vượt hạn mức.
- Home nhắc người dùng đánh giá các khoản chi chưa đánh giá có tuổi từ 1 đến 7 ngày.
- Lịch sử có lọc Tất cả/Chi/Thu, tìm theo tiêu đề/ghi chú/danh mục không phân biệt dấu tiếng Việt, tổng chi và thu của kết quả hiện lọc; chạm dòng để sửa giao dịch.

### Thống kê và ngân sách

- Thống kê chọn tuần/tháng/năm và biểu đồ cột/tròn; tính tổng khoản chi, phân bổ danh mục, so sánh cùng số ngày đã trôi qua của kỳ hiện tại với kỳ trước, và trạng thái ngân sách.
- Tuần bắt đầu thứ Hai. Ngân sách tuần được quy ước bằng ngân sách tháng ÷ 4; ngân sách năm bằng tháng × 12.
- Ngân sách có tổng hạn mức tháng và hạn mức theo danh mục. Danh mục đạt 80% là “gần hạn mức”; đạt 100% là “vượt”. Tất cả được tính từ giao dịch tháng hiện tại.
- `StatisticsViewModel` phát `StatisticsUiState` qua LiveData; biểu đồ cột và tròn được vẽ bởi custom Android Views.

### Nhập bằng giọng nói và phân tích câu

- `VoiceExpenseFragment` dùng `SpeechRecognizer` của hệ thống với locale `vi-VN`; cần quyền micro và dịch vụ nhận giọng nói trên máy.
- Có thể gõ câu thay cho nói. `ExpenseParser` dựa trên quy tắc để tách số tiền (chữ số hoặc chữ tiếng Việt), ngày, tiêu đề, loại thu/chi và danh mục.
- Kết quả luôn qua màn hình xem lại/chỉnh sửa trước khi lưu; số tiền từ 1.000.000 VND trở lên cần xác nhận thêm. App không lưu bản ghi âm.
- Parser có confidence HIGH/MEDIUM/LOW để cảnh báo khi đoán tiền chưa rõ hoặc nhiều số tiền.

### Trợ lý Spendly

- `AssistantEngine` trả lời một tập câu hỏi định trước về tổng chi, danh mục chi nhiều, so sánh kỳ, ngân sách, hạn mức, giao dịch gần đây, hối tiếc và gợi ý tiết kiệm.
- Câu có số tiền có thể thành bản nháp khoản chi. Người dùng phải bấm Lưu hoặc mở form Sửa; assistant không tự ghi giao dịch.
- Câu nhập khoản chi tạo bản nháp bằng `ExpenseParser` tại máy, không cần gọi server. Các câu hỏi báo cáo khác tạo payload tóm tắt rồi gửi POST tới `/v1/report/ask` bằng `ReportAiClient`; payload có `user_id`, tên hiển thị, câu hỏi, tổng thu/chi, ngân sách, phân bổ danh mục, thói quen và tối đa 15 giao dịch gần nhất (ngày, loại, danh mục, tiêu đề, số tiền, cảm nhận), cùng tối đa 6 lượt hội thoại gần nhất.
- Nếu không kết nối được server, giao diện dùng nội dung trả lời từ `AssistantEngine` làm fallback offline. Hội thoại AI đang được giữ trong bộ nhớ Fragment, không thấy lưu thành lịch sử bền vững.
- Endpoint và API key mặc định được khai báo trong `ReportAiConfig`; API key mặc định nằm trong source app. Có hàm lưu cấu hình vào `spendly_ai_prefs`, nhưng không thấy màn hình gọi hàm này. SharedPreferences này cũng chưa được liệt kê trong backup exclusions. Không gửi email, số điện thoại hay password trong payload AI ở source đã rà soát.
- Cần lưu ý cách ánh xạ đánh giá hiện dùng `Worth.name` (ví dụ `REGRET`) trong khi payload builder so sánh nhãn tiếng Việt “Hối tiếc”; do đó số liệu hối tiếc gửi lên AI có thể bị tính sai. Lý do đánh giá cũng chưa được gán vào payload ở `AssistantFragment`.

### Đánh giá khoản chi và nhật ký hối tiếc

- Khoản chi có thể được đánh giá “Đáng”, “Tạm được” hoặc “Hối tiếc”, kèm các lý do tùy chọn.
- Home nhắc đánh giá khoản chi gần đây chưa đánh giá.
- Nhật ký hối tiếc tính trong tháng: tổng tiền hối tiếc, phần trăm tổng chi, lý do thường gặp và danh mục có tổng tiền hối tiếc cao nhất.

### Cài đặt, xuất dữ liệu và giao diện

- Cài đặt cung cấp giao diện sáng/tối/theo hệ thống, lối tắt quản lý danh mục/ngân sách/nhật ký, xuất CSV, xóa dữ liệu giao dịch/ngân sách/hạn mức/danh mục tự tạo và đăng xuất.
- Cài đặt cho nạp/xóa dữ liệu mẫu. Home hiện banner nạp dữ liệu mẫu khi tài khoản chưa có giao dịch.
- CSV được lưu qua system document picker (không xin quyền bộ nhớ), có BOM UTF-8 để Excel đọc tiếng Việt; có escape dấu phẩy/quote và chặn nội dung có thể bị Excel hiểu là công thức.
- Xóa dữ liệu không xóa tài khoản/session; có dialog xác nhận.
- Theme sử dụng XML resources và `values-night`. Theme mode và accent tím/xanh dương/xanh lá/cam được lưu riêng; accent áp dụng bằng ThemeOverlay khi Activity tạo lại.
- Bong bóng trợ lý nổi trên các tab chính và được ẩn tại màn hình đăng nhập/màn hình phụ.

### Dữ liệu mẫu

- `SampleData.generate` tạo giao dịch mẫu có ngày trong ba tháng gần nhất, kèm ghi chú “Dữ liệu mẫu”; có một số khoản thu/chi và đánh giá mẫu.
- `SampleDataLoader.load` xóa dữ liệu mẫu cũ cùng user trước khi nạp lại, đồng thời chỉ tạo ngân sách/hạn mức nếu người dùng chưa đặt. `remove` chỉ xóa các giao dịch có ghi chú mẫu.
- Helper này được gọi từ Cài đặt và banner Home khi tài khoản trống. Nạp lại xóa bộ mẫu cũ theo ghi chú trước, không xóa giao dịch thật.

### Quét hóa đơn

- `ReceiptFragment` là màn hình placeholder. Không có quyền camera hay thư viện OCR trong manifest/dependencies; các nút chụp/ảnh/AI đều giải thích giới hạn rồi chuyển sang nhập tay.
- Không đọc hóa đơn tự động và không tạo giao dịch giả.

## Dữ liệu và quy tắc miền đáng chú ý

- `MoneyFormat` định dạng/đọc tiền VND; `TransactionValidator` giới hạn tiêu đề 60 ký tự, ghi chú 200 ký tự, tiền dương hợp lệ và ngày tương lai tối đa 366 ngày.
- `TransactionFilter` chuẩn hóa chữ thường, bỏ dấu và thay `đ` thành `d` để hỗ trợ tìm kiếm tiếng Việt không dấu.
- `StatisticsCalculator` chỉ tính khoản chi cho tổng chi và biểu đồ; giao dịch thu vẫn xuất hiện trong lịch sử và CSV.
- `BudgetCalculator` xếp hạng hạn mức theo tỷ lệ đã dùng; ngưỡng gần hạn mức 80%, vượt từ 100%.
- `CsvExporter` sắp xếp giao dịch theo ngày rồi ID tăng dần.

## Test và độ tin cậy của thông tin

Source có unit test cho xác thực, băm mật khẩu, parser, assistant, thống kê, lọc lịch sử, danh mục/ngân sách/hối tiếc/CSV, format tiền, dữ liệu mẫu và StatisticsPresenter; có thêm test instrumentation mẫu.

`GHI_CHU_THONG_KE_GHI_CHI_TIEU.md` ghi rằng 115 JVM unit tests từng qua, nhưng cũng ghi chưa build bằng Gradle/Android Studio và chưa chạy trên máy ảo/máy thật. Trạng thái đó là nội dung tài liệu có sẵn, không phải kết quả được chạy lại trong lần đọc này.

## Khác biệt giữa ghi chú và source hiện tại

Khi cần quyết định cách ứng dụng hoạt động, ưu tiên mã nguồn trên nhánh hiện tại hơn mô tả cũ trong `GHI_CHU_THONG_KE_GHI_CHI_TIEU.md`:

1. `GHI_CHU_THONG_KE_GHI_CHI_TIEU.md` mô tả Trợ lý là hoàn toàn rule-based/offline; working tree hiện tại đã thêm HTTP client AI và gửi report payload ra server.
2. Các hướng dẫn kiểm thử/build trong ghi chú là trạng thái lịch sử; các thay đổi chưa commit hiện tại chưa được kiểm chứng trong lần đọc này.
3. Màn “Quét hóa đơn” có mặt trong điều hướng nhưng hiện chỉ là placeholder, chưa có camera/OCR.

## Gợi ý cho model hoặc người tiếp tục phát triển

- Dùng source hiện tại làm chuẩn; không giả định đã có server, cloud sync, LLM, camera/OCR, thông báo hay tích hợp ngân hàng.
- Giữ mọi truy vấn/sửa/xóa giao dịch trong phạm vi `userId`.
- Tôn trọng cấu trúc XML + View Binding + Fragment; chưa có Navigation Component, Compose, Room hay coroutine trong thiết lập module hiện tại.
- Khi thêm parser hoặc phép tính, đặt logic độc lập Android trong `domain/` và mở rộng unit tests tương ứng.
- Khi thay đổi schema SQLite, tăng `DB_VERSION` và bổ sung migration bảo toàn dữ liệu cũ.
- Dữ liệu người dùng hiện ở local storage; thay đổi đăng xuất/xóa dữ liệu cần giữ đúng ranh giới tài khoản.
