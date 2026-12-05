package com.example.spendly.data.transaction

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** Tạo/nâng cấp cơ sở dữ liệu SQLite lưu giao dịch (chỉ nằm trên thiết bị). */
class TransactionDbHelper(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(CREATE_TABLE)
        db.execSQL(CREATE_INDEX)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Chưa có phiên bản nào cũ hơn; khi đổi cấu trúc bảng thì viết ALTER TABLE ở đây.
    }

    companion object {
        const val DB_NAME = "spendly_transactions.db"
        const val DB_VERSION = 1

        const val TABLE = "transactions"
        const val COL_ID = "id"
        const val COL_USER = "user_id"
        const val COL_TYPE = "type"
        const val COL_AMOUNT = "amount"
        const val COL_CATEGORY = "category_id"
        const val COL_TITLE = "title"
        const val COL_NOTE = "note"
        const val COL_DATE = "date_epoch_day"
        const val COL_CREATED = "created_at"

        const val CREATE_TABLE = """
            CREATE TABLE $TABLE (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_USER TEXT NOT NULL,
                $COL_TYPE TEXT NOT NULL,
                $COL_AMOUNT INTEGER NOT NULL CHECK ($COL_AMOUNT > 0),
                $COL_CATEGORY TEXT NOT NULL,
                $COL_TITLE TEXT NOT NULL,
                $COL_NOTE TEXT NOT NULL DEFAULT '',
                $COL_DATE INTEGER NOT NULL,
                $COL_CREATED INTEGER NOT NULL
            )
        """
        const val CREATE_INDEX =
            "CREATE INDEX idx_tx_user_date ON $TABLE ($COL_USER, $COL_DATE)"
    }
}
