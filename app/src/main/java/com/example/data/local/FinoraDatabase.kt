package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        AccountEntity::class,
        CategoryEntity::class,
        TransactionEntity::class,
        BudgetEntity::class,
        SavingsGoalEntity::class,
        SavingsContributionEntity::class,
        RecurringRuleEntity::class,
        DebtEntity::class,
        DebtPaymentEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class FinoraDatabase : RoomDatabase() {
    abstract fun finoraDao(): FinoraDao

    companion object {
        @Volatile
        private var INSTANCE: FinoraDatabase? = null

        fun getInstance(context: Context): FinoraDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    FinoraDatabase::class.java,
                    "finora_offline.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
