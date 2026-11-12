package com.misgastos

import com.misgastos.notif.PaymentParser
import org.junit.Assert.assertEquals
import org.junit.Test

class NuTest {
    @Test fun nuPurchase() {
        for (pkg in listOf("com.nu.production", "com.desconocida.app")) {
            val p = PaymentParser.parse(
                pkg, "Compra aprobada por \$4.300,00",
                "Tu compra en NOVAVENTA por \$4.300,00 con tu tarjeta terminada en 2677 ha sido APROBADA.",
            )
            println("$pkg -> $p")
            assertEquals(4300L, p!!.amount)
            assertEquals("NOVAVENTA", p.merchant)
        }
    }
}
