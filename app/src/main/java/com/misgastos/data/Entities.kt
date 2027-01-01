package com.misgastos.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Un "bolsillo": dinero destinado a algo con su propio presupuesto mensual
 * (ej. General 1.000.000, Almuerzos 240.000). El presupuesto total del mes es la
 * suma de los bolsillos activos ese mes.
 *
 * Los meses se guardan como texto "yyyy-MM", que se puede comparar alfabéticamente.
 */
@Entity(tableName = "pockets")
data class Pocket(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val color: Long,
    /** Presupuesto usado cuando no hay ningún valor definido para un mes. */
    val defaultBudget: Long,
    /** Primer mes en que existe el bolsillo. */
    val startMonth: String,
    /** Mes (exclusivo) desde el cual el bolsillo deja de existir; null = sigue activo. */
    val endMonth: String? = null,
    /** El bolsillo por defecto recibe los gastos sin bolsillo asignado. */
    val isDefault: Boolean = false,
)

/**
 * Presupuesto de un bolsillo a partir de un mes. Se arrastra a los meses siguientes
 * hasta que haya otra fila más reciente.
 */
@Entity(tableName = "pocket_budgets", primaryKeys = ["pocketId", "month"])
data class PocketBudget(
    val pocketId: Long,
    val month: String,
    val amount: Long,
)

@Entity(tableName = "categories")
data class Category(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val color: Long,
    /** Cuánto quieres gastar como máximo al mes en esta categoría (todos los bolsillos). null = sin límite. */
    val monthlyLimit: Long? = null,
)

@Entity(tableName = "transactions", indices = [Index("timestamp")])
data class Txn(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Valor en pesos (sin decimales). */
    val amount: Long,
    val merchant: String,
    val timestamp: Long,
    val categoryId: Long? = null,
    /** null = bolsillo por defecto. */
    val pocketId: Long? = null,
    /** "manual", "auto" o "extracto". */
    val source: String = SOURCE_MANUAL,
    val sourcePackage: String? = null,
    val rawText: String? = null,
    val note: String = "",
    val paymentMethodId: Long? = null,
) {
    companion object {
        const val SOURCE_MANUAL = "manual"
        const val SOURCE_AUTO = "auto"
        /** Agregado al comparar con un extracto del banco. */
        const val SOURCE_STATEMENT = "extracto"
    }
}

/**
 * Parte de un gasto que pagaste por otra persona y que te debe (ej. pagaste la comida de dos).
 * Esa parte no cuenta como gasto tuyo desde que se crea; cuando [paidAt] tiene valor, ya te pagó
 * y pasa al historial.
 */
@Entity(tableName = "loans", indices = [Index("txnId")])
data class Loan(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val txnId: Long,
    /** Nombre de la persona (copia del nombre en [Person], para mostrar). */
    val person: String,
    val amount: Long,
    val createdAt: Long,
    val paidAt: Long? = null,
    /** Persona que debe ([Person.id]). Todos los préstamos de una persona se agrupan por aquí. */
    val personId: Long? = null,
)

/** Persona a la que le prestas. Se crea una sola vez y luego se elige de la lista. */
@Entity(tableName = "people")
data class Person(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
)

/**
 * Medio de pago: efectivo, una tarjeta, Nequi, etc. Si tiene [last4], los pagos automáticos
 * cuya notificación mencione esos 4 dígitos se le asignan solos.
 */
@Entity(tableName = "payment_methods")
data class PaymentMethod(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val color: Long,
    val last4: String? = null,
)

/** Si el comercio contiene [pattern], se asigna la categoría/bolsillo automáticamente. */
@Entity(tableName = "merchant_rules")
data class MerchantRule(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val pattern: String,
    val categoryId: Long?,
    val pocketId: Long?,
)

/**
 * Notificaciones de pago ya procesadas, con los campos que las identifican en Android.
 * Google Wallet usa un [tag] fijo por compra (el [notifId] es 1001 para todas) y vuelve a publicar
 * compras viejas con hora nueva; con esta tabla una notificación ya vista nunca se registra dos veces.
 */
@Entity(tableName = "seen_notifications")
data class SeenNotification(
    /** Identificador completo de Android: usuario|app|id|tag|uid. */
    @PrimaryKey val key: String,
    /** Gasto al que corresponde (null si no generó gasto). */
    val txnId: Long?,
    /** Cuándo se procesó. */
    val timestamp: Long,
    val packageName: String? = null,
    val notifId: Int? = null,
    /** En Google Wallet, el identificador de la compra (ej. "1509371464"). */
    val tag: String? = null,
)

/** Registro de notificaciones que parecían pagos, para revisar qué se capturó y qué no. */
@Entity(tableName = "notification_log")
data class NotificationLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val title: String?,
    val text: String?,
    val timestamp: Long,
    val result: String,
)
