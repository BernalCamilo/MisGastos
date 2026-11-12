package com.misgastos.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AppDao {
    // Bolsillos
    @Query("SELECT * FROM pockets ORDER BY isDefault DESC, id")
    fun pockets(): Flow<List<Pocket>>

    @Query("SELECT * FROM pockets ORDER BY isDefault DESC, id")
    suspend fun pocketsOnce(): List<Pocket>

    @Insert
    suspend fun insertPocket(p: Pocket): Long

    @Update
    suspend fun updatePocket(p: Pocket)

    @Query("SELECT * FROM pocket_budgets")
    fun budgets(): Flow<List<PocketBudget>>

    @Query("SELECT * FROM pocket_budgets")
    suspend fun budgetsOnce(): List<PocketBudget>

    @Query("SELECT * FROM categories")
    suspend fun categoriesOnce(): List<Category>

    @Query("SELECT * FROM transactions WHERE timestamp >= :from ORDER BY timestamp DESC")
    suspend fun txnsSince(from: Long): List<Txn>

    @Query("SELECT * FROM transactions ORDER BY timestamp DESC LIMIT :limit")
    suspend fun recentTxns(limit: Int): List<Txn>

    @Query("SELECT * FROM pocket_budgets WHERE pocketId = :pocketId")
    suspend fun budgetsFor(pocketId: Long): List<PocketBudget>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBudget(b: PocketBudget)

    @Query("DELETE FROM pocket_budgets WHERE pocketId = :pocketId AND month > :month")
    suspend fun deleteBudgetsAfter(pocketId: Long, month: String)

    @Query("UPDATE transactions SET pocketId = NULL WHERE pocketId = :pocketId AND timestamp >= :from")
    suspend fun movePocketTxnsToDefault(pocketId: Long, from: Long)

    // Categorías
    @Query("SELECT * FROM categories ORDER BY name COLLATE NOCASE")
    fun categories(): Flow<List<Category>>

    @Insert
    suspend fun insertCategory(c: Category): Long

    @Update
    suspend fun updateCategory(c: Category)

    @Delete
    suspend fun deleteCategory(c: Category)

    @Query("UPDATE transactions SET categoryId = NULL WHERE categoryId = :id")
    suspend fun clearCategory(id: Long)

    @Query("UPDATE merchant_rules SET categoryId = NULL WHERE categoryId = :id")
    suspend fun clearRuleCategory(id: Long)

    // Medios de pago
    @Query("SELECT * FROM payment_methods ORDER BY name COLLATE NOCASE")
    fun paymentMethods(): Flow<List<PaymentMethod>>

    @Query("SELECT * FROM payment_methods")
    suspend fun paymentMethodsOnce(): List<PaymentMethod>

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun txnById(id: Long): Txn?

    @Query("SELECT * FROM payment_methods WHERE last4 = :last4 LIMIT 1")
    suspend fun methodByLast4(last4: String): PaymentMethod?

    @Query("SELECT * FROM payment_methods WHERE name = :name COLLATE NOCASE LIMIT 1")
    suspend fun methodByName(name: String): PaymentMethod?

    @Insert
    suspend fun insertMethod(m: PaymentMethod): Long

    @Update
    suspend fun updateMethod(m: PaymentMethod)

    @Delete
    suspend fun deleteMethod(m: PaymentMethod)

    @Query("UPDATE transactions SET paymentMethodId = NULL WHERE paymentMethodId = :id")
    suspend fun clearMethod(id: Long)

    // Personas
    @Query("SELECT * FROM people ORDER BY name COLLATE NOCASE")
    fun people(): Flow<List<Person>>

    @Query("SELECT * FROM people")
    suspend fun peopleOnce(): List<Person>

    @Insert
    suspend fun insertPerson(p: Person): Long

    @Update
    suspend fun updatePerson(p: Person)

    @Query("DELETE FROM people WHERE id = :id")
    suspend fun deletePerson(id: Long)

    @Query("UPDATE loans SET personId = :toId, person = :toName WHERE personId = :fromId")
    suspend fun moveLoans(fromId: Long, toId: Long, toName: String)

    @Query("UPDATE loans SET person = :name WHERE personId = :personId")
    suspend fun renameLoans(personId: Long, name: String)

    @Query("SELECT COUNT(*) FROM loans WHERE personId = :personId")
    suspend fun loanCount(personId: Long): Int

    // Préstamos
    @Query("SELECT * FROM loans ORDER BY createdAt DESC")
    fun loans(): Flow<List<Loan>>

    @Query("SELECT * FROM loans")
    suspend fun loansOnce(): List<Loan>

    @Query("SELECT * FROM loans WHERE txnId = :txnId")
    suspend fun loansForTxn(txnId: Long): List<Loan>

    @Insert
    suspend fun insertLoan(l: Loan): Long

    @Update
    suspend fun updateLoan(l: Loan)

    @Query("DELETE FROM loans WHERE id = :id")
    suspend fun deleteLoan(id: Long)

    @Query("DELETE FROM loans WHERE txnId = :txnId")
    suspend fun deleteLoansForTxn(txnId: Long)

    @Query("UPDATE loans SET paidAt = :paidAt WHERE id IN (:ids)")
    suspend fun setLoansPaid(ids: List<Long>, paidAt: Long?)

    // Movimientos
    @Query("SELECT * FROM transactions ORDER BY timestamp DESC")
    fun txns(): Flow<List<Txn>>

    @Query(
        "SELECT * FROM transactions WHERE amount = :amount AND timestamp BETWEEN :from AND :to " +
            "AND source = 'auto' ORDER BY timestamp DESC"
    )
    suspend fun autoTxnsInWindow(amount: Long, from: Long, to: Long): List<Txn>

    @Insert
    suspend fun insertTxn(t: Txn): Long

    @Update
    suspend fun updateTxn(t: Txn)

    @Delete
    suspend fun deleteTxn(t: Txn)

    // Reglas
    @Query("SELECT * FROM merchant_rules ORDER BY pattern COLLATE NOCASE")
    fun rules(): Flow<List<MerchantRule>>

    @Query("SELECT * FROM merchant_rules")
    suspend fun rulesOnce(): List<MerchantRule>

    @Query("SELECT * FROM merchant_rules WHERE pattern = :pattern COLLATE NOCASE LIMIT 1")
    suspend fun ruleByPattern(pattern: String): MerchantRule?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRule(r: MerchantRule): Long

    @Delete
    suspend fun deleteRule(r: MerchantRule)

    // Notificaciones ya procesadas
    @Query("SELECT * FROM seen_notifications WHERE `key` = :key LIMIT 1")
    suspend fun seenNotification(key: String): SeenNotification?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSeen(s: SeenNotification)

    @Query("DELETE FROM seen_notifications WHERE timestamp < :before")
    suspend fun trimSeen(before: Long)

    // Registro de notificaciones
    @Query("SELECT * FROM notification_log ORDER BY timestamp DESC LIMIT 200")
    fun log(): Flow<List<NotificationLog>>

    @Insert
    suspend fun insertLog(l: NotificationLog)

    @Query(
        "DELETE FROM notification_log WHERE id NOT IN " +
            "(SELECT id FROM notification_log ORDER BY timestamp DESC LIMIT 200)"
    )
    suspend fun trimLog()

    @Query("DELETE FROM notification_log")
    suspend fun clearLog()

    @Query("SELECT * FROM notification_log WHERE packageName = :pkg AND result = :result")
    suspend fun logFor(pkg: String, result: String): List<NotificationLog>

    @Query("DELETE FROM notification_log WHERE id = :id")
    suspend fun deleteLog(id: Long)
}
