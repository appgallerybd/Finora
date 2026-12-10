package com.example.data.local

enum class AccountType(val displayKey: String) {
    CASH("Cash"),
    BANK("Bank Account"),
    MOBILE_BANKING("Mobile Banking"),
    SAVINGS("Savings Account"),
    CREDIT_CARD("Credit Card"),
    OTHER("Other Wallet");

    companion object {
        fun safeValueOf(raw: String?): AccountType =
            entries.firstOrNull { it.name == raw } ?: OTHER
    }
}

enum class CategoryType {
    INCOME,
    EXPENSE;

    companion object {
        fun safeValueOf(raw: String?): CategoryType =
            entries.firstOrNull { it.name == raw } ?: EXPENSE
    }
}

enum class TransactionType {
    INCOME,
    EXPENSE,
    TRANSFER;

    companion object {
        fun safeValueOf(raw: String?): TransactionType =
            entries.firstOrNull { it.name == raw } ?: EXPENSE
    }
}

enum class BudgetPeriod {
    WEEKLY,
    MONTHLY,
    CUSTOM;

    companion object {
        fun safeValueOf(raw: String?): BudgetPeriod =
            entries.firstOrNull { it.name == raw } ?: MONTHLY
    }
}

enum class ContributionType {
    DEPOSIT,
    WITHDRAWAL;

    companion object {
        fun safeValueOf(raw: String?): ContributionType =
            entries.firstOrNull { it.name == raw } ?: DEPOSIT
    }
}

enum class RecurringFrequency(val defaultDays: Int) {
    DAILY(1),
    WEEKLY(7),
    MONTHLY(30),
    YEARLY(365),
    CUSTOM_DAYS(14);

    companion object {
        fun safeValueOf(raw: String?): RecurringFrequency =
            entries.firstOrNull { it.name == raw } ?: MONTHLY
    }
}

enum class DebtType {
    LENT,
    BORROWED;

    companion object {
        fun safeValueOf(raw: String?): DebtType =
            entries.firstOrNull { it.name == raw } ?: LENT
    }
}

enum class SyncStatus {
    SYNCED,
    PENDING_UPSERT,
    PENDING_DELETE;

    companion object {
        fun safeValueOf(raw: String?): SyncStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING_UPSERT
    }
}

enum class SyncHealth {
    SYNCED,
    SYNCING,
    OFFLINE,
    SYNC_FAILED
}

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK;

    companion object {
        fun safeValueOf(raw: String?): ThemeMode =
            entries.firstOrNull { it.name == raw } ?: SYSTEM
    }
}

enum class AppLanguage(val code: String, val nativeLabel: String) {
    ENGLISH("en", "English"),
    BENGALI("bn", "বাংলা");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code == code } ?: ENGLISH
    }
}

enum class SupportedCurrency(
    val code: String,
    val symbol: String,
    val displayName: String,
    val usdRate: Double, // Units per 1 USD (offline reference rate)
    val decimals: Int = 2
) {
    USD("USD", "$", "US Dollar", 1.0, 2),
    EUR("EUR", "€", "Euro", 0.92, 2),
    GBP("GBP", "£", "British Pound", 0.79, 2),
    BDT("BDT", "৳", "Bangladeshi Taka", 119.50, 2),
    INR("INR", "₹", "Indian Rupee", 84.40, 2),
    SAR("SAR", "﷼", "Saudi Riyal", 3.75, 2),
    AED("AED", "د.إ", "UAE Dirham", 3.67, 2),
    MYR("MYR", "RM", "Malaysian Ringgit", 4.42, 2),
    PKR("PKR", "₨", "Pakistani Rupee", 278.00, 2);

    companion object {
        fun fromCode(code: String?): SupportedCurrency =
            entries.firstOrNull { it.code == code } ?: USD

        fun convertRate(fromCode: String, toCode: String): Double {
            if (fromCode == toCode) return 1.0
            val from = fromCode(fromCode)
            val to = fromCode(toCode)
            return to.usdRate / from.usdRate
        }
    }
}
