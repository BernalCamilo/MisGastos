package com.misgastos

import com.misgastos.notif.PaymentParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PaymentParserTest {
    private val bank = "com.todo1.mobile"

    @Test fun amounts() {
        assertEquals(45900L, PaymentParser.parseAmount("45.900"))
        assertEquals(45901L, PaymentParser.parseAmount("45.900,50"))
        assertEquals(1235L, PaymentParser.parseAmount("1,234.56"))
        assertEquals(1240000L, PaymentParser.parseAmount("1.240.000"))
        assertEquals(12000L, PaymentParser.parseAmount("12000"))
        assertEquals(5L, PaymentParser.parseAmount("5"))
    }

    @Test fun googleWallet() {
        val p = PaymentParser.parse(PaymentParser.GOOGLE_WALLET, "Éxito Unicentro", "$45.900 con Visa ••1234")!!
        assertEquals(45900L, p.amount)
        assertEquals("Éxito Unicentro", p.merchant)
    }

    @Test fun googleWalletWithoutMerchant() {
        val p = PaymentParser.parse(PaymentParser.GOOGLE_WALLET, "COP 8.500", "Visa ••1234")!!
        assertEquals(8500L, p.amount)
        assertEquals(PaymentParser.UNKNOWN_MERCHANT, p.merchant)
    }

    @Test fun bankPush() {
        val p = PaymentParser.parse(bank, "Bancolombia", "Compraste $45.900 en EXITO UNICENTRO con tu tarjeta *1234")!!
        assertEquals(45900L, p.amount)
        assertEquals("EXITO UNICENTRO", p.merchant)
    }

    @Test fun bankSms() {
        val p = PaymentParser.parse(bank, null,
            "Bancolombia le informa Compra por $45.900,00 en EXITO UNICENTRO 14:22. 03/11/2026 T.Cred *1234.")!!
        assertEquals(45900L, p.amount)
        assertEquals("EXITO UNICENTRO", p.merchant)
    }

    @Test fun payTo() {
        val p = PaymentParser.parse(bank, "Nequi", "Pagaste $12.000 a RAPPI COLOMBIA.")!!
        assertEquals(12000L, p.amount)
        assertEquals("RAPPI COLOMBIA", p.merchant)
    }

    @Test fun cardName() {
        val wallet = PaymentParser.parse(PaymentParser.GOOGLE_WALLET, "Éxito Unicentro", "$45.900 con RappiCard Visa ••1234")!!
        assertEquals("RappiCard", wallet.cardName)
        assertEquals("Visa", PaymentParser.parse(PaymentParser.GOOGLE_WALLET, "D1", "$8.500 con Visa ••1234")!!.cardName)
        val push = PaymentParser.parse(bank, "Compra", "Compraste $20.000 en D1 con tu RappiCard")!!
        assertEquals("RappiCard", push.cardName)
        assertEquals("D1", push.merchant)
        assertEquals("Rappi", PaymentParser.parse(bank, null, "Compraste $20.000 en D1 con tu tarjeta Rappi terminada en 9012")!!.cardName)
        // Sin nombre de tarjeta
        assertNull(PaymentParser.parse(bank, null, "Compraste $45.900 en EXITO UNICENTRO con tu tarjeta *1234")!!.cardName)
        assertNull(PaymentParser.parse(bank, null,
            "Bancolombia le informa Compra por $45.900,00 en EXITO UNICENTRO 14:22. 03/11/2026 T.Cred *5678.")!!.cardName)
        assertNull(PaymentParser.parse(bank, "Nequi", "Pagaste $12.000 a RAPPI COLOMBIA.")!!.cardName)
    }

    @Test fun ignoresIncome() {
        assertNull(PaymentParser.parse(bank, "Nequi", "Recibiste $50.000 de JUAN PEREZ"))
    }

    @Test fun ignoresNonPayments() {
        assertNull(PaymentParser.parse(bank, "Promo", "Aprovecha descuentos de hasta 50% en tiendas"))
    }
}
