package com.misgastos

import com.misgastos.notif.PaymentParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** SMS reales (dic 2026) que se registraban como gasto sin serlo. */
class PromoSmsTest {
    private val sms = "com.google.android.apps.messaging"

    @Test fun addiCupoIsNotAPurchase() {
        assertNull(PaymentParser.parse(sms, "87136", "Addi: Por tu compra, desbloqueaste \$600.000! Usalos y paga en hasta 6 cuotas. https://shop.addi.com/xxxx Aplican T&C"))
        assertNull(PaymentParser.parse(sms, "87136", "Addi: Felicidades! Tu compra activo un cupo de \$600.000. Paga en hasta 6 cuotas. https://shop.addi.com/xxxx Aplican T&C"))
        assertNull(PaymentParser.parse(sms, "87136", "Addi: Gracias por tu compra! Ahora tienes \$600.000 disponibles para pagar en hasta 6 cuotas. https://shop.addi.com/xxxx Aplican T&C"))
    }

    @Test fun claroPlanIsNotAPurchase() {
        assertNull(PaymentParser.parse(sms, "85415", "¡Una velita por estrenar plan! Trae tu número a Claro postpago con 55 GB x \$53.900. ¡Cumple tu deseo! Bit.ly/xxxx Aplican TyC"))
    }

    @Test fun bankSmsStillWorks() {
        val p = PaymentParser.parse(sms, "85224", "Banco de Occidente informa que realizaste Compra en ADOBE por \$29374 el 03/12/2026 a las 08:35")!!
        assertEquals(29374L, p.amount)
        assertEquals("ADOBE", p.merchant)
    }
}
