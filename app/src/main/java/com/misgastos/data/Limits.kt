package com.misgastos.data

import java.time.YearMonth

/** Límite mensual de una categoría y lo que llevas gastado en ella ese mes (todos los bolsillos). */
data class LimitRow(val category: Category, val limit: Long, val spent: Long) {
    val remaining get() = limit - spent
    val ratio get() = if (limit > 0) spent.toFloat() / limit else 0f
    val level get() = Limits.levelOf(spent, limit)
}

/** Aviso que se manda cuando un gasto hace cruzar el 80 % o el 100 % del límite. */
data class LimitAlert(val category: Category, val month: YearMonth, val limit: Long, val spent: Long, val threshold: Int)

object Limits {
    const val WARN = 80
    const val OVER = 100

    /** 0 = bien, 80 = cerca del límite, 100 = límite alcanzado o superado. */
    fun levelOf(spent: Long, limit: Long): Int = when {
        limit <= 0 -> 0
        spent * 100 >= limit * OVER -> OVER
        spent * 100 >= limit * WARN -> WARN
        else -> 0
    }

    /**
     * Umbral que se acaba de cruzar al pasar de [before] a [after] gastado (el más alto), o null.
     * Solo avisa al subir: editar un gasto que baja el total, o uno que ya estaba por encima, no avisa.
     */
    fun crossed(limit: Long, before: Long, after: Long): Int? {
        val a = levelOf(after, limit)
        return if (a > levelOf(before, limit)) a else null
    }

    /** Filas de las categorías con límite, las más cerca de pasarse primero. */
    fun rows(categories: List<Category>, txns: List<Txn>, lent: Map<Long, Long>): List<LimitRow> {
        val spentByCat = txns.groupBy { it.categoryId }.mapValues { e -> e.value.sumOf { myAmount(it, lent) } }
        return categories.filter { (it.monthlyLimit ?: 0L) > 0 }
            .map { LimitRow(it, it.monthlyLimit!!, spentByCat[it.id] ?: 0L) }
            .sortedByDescending { it.ratio }
    }
}
