-- =====================================================================
-- Spendly - Cơ sở dữ liệu SQLite (Nhóm T3, lớp 126LTTD01)
-- Tệp CSDL trên thiết bị : spendly_transactions.db  (phiên bản 2)
-- Nguồn                   : app/src/main/java/com/example/spendly/data/transaction/TransactionDbHelper.kt
-- Ứng dụng tự tạo CSDL này ở lần chạy đầu (SQLiteOpenHelper.onCreate),
-- không cần chạy tay. Tệp này dùng để xem cấu trúc hoặc dựng lại CSDL
-- bằng công cụ SQLite (DB Browser for SQLite, sqlite3...).
-- =====================================================================

-- Bảng giao dịch: mỗi dòng là một khoản thu hoặc chi của một người dùng.
CREATE TABLE transactions (
    id             INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id        TEXT    NOT NULL,                      -- id tài khoản (tài khoản lưu trong SharedPreferences, xem ghi chú cuối tệp)
    type           TEXT    NOT NULL,                      -- 'EXPENSE' (chi) hoặc 'INCOME' (thu)
    amount         INTEGER NOT NULL CHECK (amount > 0),   -- số tiền, đơn vị đồng
    category_id    TEXT    NOT NULL,                      -- vd: food, shopping, bills, transport, entertainment, other, salary...
    title          TEXT    NOT NULL,                      -- tên khoản
    note           TEXT    NOT NULL DEFAULT '',           -- ghi chú
    date_epoch_day INTEGER NOT NULL,                      -- ngày giao dịch, số ngày tính từ 1970-01-01
    created_at     INTEGER NOT NULL,                      -- thời điểm tạo, mili giây từ 1970-01-01
    worth          TEXT    NOT NULL DEFAULT '',           -- đánh giá khoản chi: '' chưa đánh giá, 'GOOD' đáng, 'OKAY' tạm được, 'REGRET' hối tiếc
    worth_reasons  TEXT    NOT NULL DEFAULT ''            -- lý do đánh giá, nhiều lý do ngăn bằng '|'
);

-- Chỉ mục: lọc giao dịch theo người dùng và ngày (Trang chủ, Lịch sử, Thống kê).
CREATE INDEX idx_tx_user_date ON transactions (user_id, date_epoch_day);

-- Nâng cấp từ phiên bản 1 lên 2 (thiết bị đã cài bản cũ): thêm 2 cột đánh giá, dữ liệu cũ giữ nguyên.
-- ALTER TABLE transactions ADD COLUMN worth TEXT NOT NULL DEFAULT '';
-- ALTER TABLE transactions ADD COLUMN worth_reasons TEXT NOT NULL DEFAULT '';

-- ---------------------------------------------------------------------
-- Ghi chú: các dữ liệu sau KHÔNG nằm trong SQLite mà lưu bằng SharedPreferences
-- (tệp XML riêng của ứng dụng trên thiết bị):
--   spendly_auth_prefs      : tài khoản người dùng (mật khẩu đã băm PBKDF2, không lưu mật khẩu gốc)
--   spendly_category_prefs  : danh mục tự tạo / chỉnh sửa
--   spendly_budget_prefs    : hạn mức chi theo danh mục
--   spendly_recurring_prefs : giao dịch định kỳ
--   spendly_reminder_prefs  : cài đặt nhắc nhở
--   spendly_theme_prefs     : giao diện sáng/tối, màu nhấn
-- ---------------------------------------------------------------------
