package com.misgastos

import com.misgastos.data.methodKey
import com.misgastos.notif.PaymentParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Textos reales recibidos en el teléfono (registro de notificaciones, 8–10 nov 2026). */
class RealNotificationsTest {
    private val sms = "com.google.android.apps.messaging"
    private val rappi = "com.grability.rappi"

    @Test fun occidenteSms() {
        val p = PaymentParser.parse(
            sms, "85224",
            "Banco de Occidente informa que realizaste Compra en DFRITOS por \$33400 el 09/11/2026 a las 21:47 " +
                "desde terminada en #0773. Si NO Reconoces el movimiento, llama a la linea 018000514652 - Bogota (601)3902058.",
        )!!
        assertEquals(33400L, p.amount)
        assertEquals("DFRITOS", p.merchant) // antes salía "las" (de "a las 21:47")
        assertEquals("Banco de Occidente", p.issuer)
        assertNull(p.cardName)
    }

    @Test fun occidenteSmsTwoWordMerchant() {
        val p = PaymentParser.parse(
            sms, "85224",
            "Banco de Occidente informa que realizaste Compra en HURTADO SOLARI por \$41400 el 10/11/2026 a las 12:25 " +
                "desde terminada en #0773. Si NO Reconoces el movimiento, llama a la linea 018000514652 - Bogota (601)3902058.",
        )!!
        assertEquals(41400L, p.amount)
        assertEquals("HURTADO SOLARI", p.merchant)
    }

    @Test fun rappiApp() {
        val p = PaymentParser.parse(
            rappi, "RappiCard | Compra exitosa",
            "Tu compra en Carulla por \$ 22.053 fue exitosa. Consulta los detalles de tu compra en tus transacciones.",
        )!!
        assertEquals(22053L, p.amount)
        assertEquals("Carulla", p.merchant) // antes salía "tus transacciones"
        assertNull(p.issuer)
    }

    @Test fun rappiPromoIsIgnored() {
        assertNull(PaymentParser.parse(rappi, "Te pillamos antojado", "Pide hoy lo que te provoco con \$9.000 de regalo en toda la app."))
        assertNull(PaymentParser.parse(sms, "Banco", "Aprovecha: compra hoy y gana \$50.000 de descuento"))
    }

    @Test fun walletStillWorks() {
        val p = PaymentParser.parse(PaymentParser.GOOGLE_WALLET, "DOLLARCITY ALAMEDA", "COP28,000.00 con Rappi")!!
        assertEquals(28000L, p.amount)
        assertEquals("DOLLARCITY ALAMEDA", p.merchant)
        assertEquals("Rappi", p.cardName)
    }

    @Test fun methodNamesMatchWrittenDifferently() {
        assertEquals(methodKey("Banco occidente"), methodKey("Banco de Occidente"))
        assertEquals(methodKey("rappi"), methodKey("Rappi"))
    }
}
