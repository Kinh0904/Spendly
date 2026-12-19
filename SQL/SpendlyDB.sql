IF DB_ID(N'SpendlyDB') IS NULL
BEGIN
    CREATE DATABASE SpendlyDB;
END
GO

USE SpendlyDB;
GO

-- 1. Bảng tài khoản người dùng
IF OBJECT_ID(N'dbo.users', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.users (
        id VARCHAR(36) NOT NULL PRIMARY KEY,
        full_name NVARCHAR(100) NOT NULL,
        email VARCHAR(191) NOT NULL UNIQUE,
        phone VARCHAR(20) NULL,
        password_hash VARCHAR(255) NOT NULL,
        salt VARCHAR(128) NOT NULL,
        iterations INT NOT NULL DEFAULT 100000,
        created_at BIGINT NOT NULL
    );

    -- Filtered unique index: cho phép nhiều tài khoản để trống SĐT (NULL), nhưng SĐT đã nhập thì không được trùng
    CREATE UNIQUE INDEX UX_users_phone
        ON dbo.users(phone)
        WHERE phone IS NOT NULL;
END
GO

-- 2. Bảng giao dịch thu chi (khớp 1-1 với Transaction.kt và SQLite hiện tại)
IF OBJECT_ID(N'dbo.transactions', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.transactions (
        id BIGINT IDENTITY(1,1) NOT NULL PRIMARY KEY,
        user_id VARCHAR(36) NOT NULL,
        type VARCHAR(20) NOT NULL,           -- 'expense' / 'income'
        amount BIGINT NOT NULL,
        category_id VARCHAR(64) NOT NULL,
        title NVARCHAR(100) NOT NULL,
        note NVARCHAR(255) NOT NULL DEFAULT N'',
        date_epoch_day BIGINT NOT NULL,      -- khớp LocalDate.toEpochDay() của Android
        worth VARCHAR(20) NOT NULL DEFAULT 'none',
        worth_reasons NVARCHAR(255) NOT NULL DEFAULT N'',
        created_at BIGINT NOT NULL,
        updated_at BIGINT NOT NULL,
        CONSTRAINT FK_transactions_user FOREIGN KEY (user_id)
            REFERENCES dbo.users(id) ON DELETE CASCADE
    );

    CREATE INDEX IX_transactions_user_date
        ON dbo.transactions(user_id, date_epoch_day DESC, id DESC);
END
GO


IF OBJECT_ID(N'dbo.budgets', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.budgets (
        user_id VARCHAR(36) NOT NULL PRIMARY KEY,
        monthly_budget BIGINT NULL,
        updated_at BIGINT NOT NULL,
        CONSTRAINT FK_budgets_user FOREIGN KEY (user_id)
            REFERENCES dbo.users(id) ON DELETE CASCADE
    );
END
GO

IF OBJECT_ID(N'dbo.category_limits', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.category_limits (
        user_id VARCHAR(36) NOT NULL,
        category_id VARCHAR(64) NOT NULL,
        limit_amount BIGINT NOT NULL,
        updated_at BIGINT NOT NULL,
        CONSTRAINT PK_category_limits PRIMARY KEY (user_id, category_id),
        CONSTRAINT FK_category_limits_user FOREIGN KEY (user_id)
            REFERENCES dbo.users(id) ON DELETE CASCADE
    );
END
GO
CREATE TABLE dbo.user_categories (
    user_id     VARCHAR(36)  NOT NULL,
    category_id NVARCHAR(64)  NOT NULL,
    name        NVARCHAR(100) NOT NULL,
    type        NVARCHAR(20)  NOT NULL,
    color_hex   NVARCHAR(16)  NOT NULL,
    emoji       NVARCHAR(32)  NOT NULL DEFAULT N'',
    sort_order  INT           NOT NULL DEFAULT 0,
    updated_at  DATETIME2     NOT NULL DEFAULT SYSUTCDATETIME(),
    CONSTRAINT PK_user_categories PRIMARY KEY (user_id, category_id),
    CONSTRAINT FK_user_categories_user FOREIGN KEY (user_id)
        REFERENCES dbo.users(id) ON DELETE CASCADE
);
