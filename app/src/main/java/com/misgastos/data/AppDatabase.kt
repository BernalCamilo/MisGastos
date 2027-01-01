package com.misgastos.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        Pocket::class, PocketBudget::class, Category::class, Txn::class, MerchantRule::class,
        NotificationLog::class, PaymentMethod::class, SeenNotification::class, Loan::class, Person::class,
    ],
    version = 7,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): AppDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "misgastos.db")
                .addCallback(Seed)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
                .build()

        private const val CASH = "INSERT INTO payment_methods (name, color, last4) VALUES ('Efectivo', ${0xFF4DAB7A}, NULL)"

        /** v1 -> v2: medios de pago. Conserva todos los datos existentes. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `payment_methods` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, `color` INTEGER NOT NULL, `last4` TEXT)"
                )
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `paymentMethodId` INTEGER")
                db.execSQL(CASH)
            }
        }

        /** v2 -> v3: identificadores de notificaciones ya procesadas. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `seen_notifications` (`key` TEXT NOT NULL, `txnId` INTEGER, " +
                        "`timestamp` INTEGER NOT NULL, PRIMARY KEY(`key`))"
                )
            }
        }

        /** v3 -> v4: campos que identifican la notificación (app, id y tag). */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `seen_notifications` ADD COLUMN `packageName` TEXT")
                db.execSQL("ALTER TABLE `seen_notifications` ADD COLUMN `notifId` INTEGER")
                db.execSQL("ALTER TABLE `seen_notifications` ADD COLUMN `tag` TEXT")
            }
        }

        /** v4 -> v5: préstamos (partes de un gasto que te deben). */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `loans` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`txnId` INTEGER NOT NULL, `person` TEXT NOT NULL, `amount` INTEGER NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, `paidAt` INTEGER)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_loans_txnId` ON `loans` (`txnId`)")
            }
        }

        /**
         * v5 -> v6: lista de personas. Las personas se crean a partir de los nombres que ya había en
         * los préstamos (sin distinguir mayúsculas) y cada préstamo queda enlazado a su persona.
         */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `people` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL)"
                )
                db.execSQL("INSERT INTO people (name) SELECT TRIM(person) FROM loans GROUP BY LOWER(TRIM(person))")
                db.execSQL("ALTER TABLE `loans` ADD COLUMN `personId` INTEGER")
                db.execSQL(
                    "UPDATE loans SET personId = (SELECT p.id FROM people p WHERE LOWER(p.name) = LOWER(TRIM(loans.person))), " +
                        "person = (SELECT p.name FROM people p WHERE LOWER(p.name) = LOWER(TRIM(loans.person)))"
                )
            }
        }

        /** v6 -> v7: límite mensual por categoría. */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `categories` ADD COLUMN `monthlyLimit` INTEGER")
            }
        }
    }

    /** Datos iniciales: bolsillos General y Almuerzos, categorías comunes y Efectivo. */
    private object Seed : Callback() {
        override fun onCreate(db: SupportSQLiteDatabase) {
            // Activos desde siempre, para poder consultar y registrar meses anteriores.
            val month = "2000-01"
            db.execSQL(
                "INSERT INTO pockets (name, color, defaultBudget, startMonth, endMonth, isDefault) VALUES " +
                    "('General', ${0xFF2383E2}, 1000000, '$month', NULL, 1), " +
                    "('Almuerzos', ${0xFF4DAB7A}, 240000, '$month', NULL, 0)"
            )
            val cats = listOf(
                "Comida" to 0xFFEB7564,
                "Almuerzos" to 0xFF4DAB7A,
                "Gasto hormiga" to 0xFFB98CE0,
                "Mercado" to 0xFFE07B9B,
                "Transporte" to 0xFF5A9BD5,
                "Servicios" to 0xFFE0A84E,
                "Entretenimiento" to 0xFF6CC5C0,
                "Salud" to 0xFFD9D26A,
                "Otros" to 0xFF9B9A97,
            )
            cats.forEach { (name, color) ->
                db.execSQL("INSERT INTO categories (name, color) VALUES ('$name', $color)")
            }
            db.execSQL(CASH)
        }
    }
}
