package com.misgastos

import com.misgastos.notif.PaymentParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Casos encontrados en la revisión de QA (ene 2027). */
class QaNotificationsTest {
    private val sms = "com.google.android.apps.messaging"

    @Test fun cardPaymentsAreNotExpenses() {
        assertNull(PaymentParser.parse(sms, "Banco", "Gracias por tu pago de \$706.000 a tu tarjeta de credito"))
        assertNull(PaymentParser.parse(sms, "Banco", "Pago de tu tarjeta por \$350.000 recibido. Gracias"))
        assertNull(PaymentParser.parse(sms, "Banco", "Recibimos tu pago por \$120.000"))
        assertNull(PaymentParser.parse(sms, "Banco", "Pago a tu credito por \$80.000 aplicado"))
    }

    @Test fun reversalIsNotAnExpense() {
        assertNull(PaymentParser.parse(sms, "Banco", "Reverso de compra por \$45.000 en EXITO"))
    }

    @Test fun foreignCurrencyIsNotRegisteredAsPesos() {
        assertNull(PaymentParser.parse(sms, "Banco", "Compra internacional por USD 15,99 en NETFLIX.COM"))
        assertTrue(PaymentParser.isForeign("Banco", "Compra por US$ 20 en STEAM"))
    }

    @Test fun installmentsAreNotPartOfTheMerchant() {
        val p = PaymentParser.parse(sms, "Banco", "Compra aprobada por \$1.250.000 en ALKOSTO en 3 cuotas")!!
        assertEquals(1_250_000L, p.amount)
        assertEquals("ALKOSTO", p.merchant)
    }

    @Test fun hiddenNoticeNamesTheAppAndTime() {
        assertEquals("Nu", com.misgastos.notif.HiddenNotifier.appName("com.nu.production", "Datos ocultos"))
        assertEquals("Mi Banco", com.misgastos.notif.HiddenNotifier.appName("com.banco.x", "Mi Banco"))
        val text = com.misgastos.notif.HiddenNotifier.text(1_798_838_000_000L)
        assertTrue(text.startsWith("Llegó a las "))
        assertTrue(!text.contains(".."))
    }

    @Test fun thankYouForYourPurchaseIsStillAPurchase() {
        val p = PaymentParser.parse(sms, "Banco", "Gracias por tu compra de \$32.000 en FARMATODO")!!
        assertEquals(32_000L, p.amount)
    }
}

/** Revisión de ChatGPT (ene 2027): dos apps solo se unen si el comercio se parece. */
class SameMerchantTest {
    @Test fun sameBrandIsTheSamePurchase() {
        assertTrue(com.misgastos.data.sameMerchant("RAPPI RESTAURANTES", "Rappi"))
        assertTrue(com.misgastos.data.sameMerchant("DIDI*RIDES", "DiDi"))
        assertTrue(com.misgastos.data.sameMerchant("Pago sin contacto", "Éxito"))
    }

    @Test fun differentStoresAreDifferentPurchases() {
        assertTrue(!com.misgastos.data.sameMerchant("SPOTIFY", "FARMATODO"))
        assertTrue(!com.misgastos.data.sameMerchant("Tienda D1", "Éxito Unicentro"))
    }
}
