package com.misgastos

import com.misgastos.notif.PaymentParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Correos reales que llegaron por Gmail (registro de notificaciones, 9–21 nov 2026). */
class EmailTest {
    private val gm = "com.google.android.gm"

    @Test fun rappiCardReceipt() {
        val text = "RappiCard - Resumen de transacción\n \n¡Hola, MARÍA!\nRealizaste una compra con tu RappiCard.\n" +
            "Detalle de tu transacción:\nMonto\n\$10.550\n________________________________\nMétodo de pago\n*1234\n" +
            "________________________________\nNo. de autorización\n123456\n________________________________\n" +
            "Comercio\nFARMATODO QUINTAS DE DON\n________________________________\nFecha de la transacción\n" +
            "2026-11-21 18:12:20\n¿Necesitas ayuda?\nEscríbenos desde tu app, estamos 24/7.\nProducto de Davivienda S.A."
        val p = PaymentParser.parse(gm, "RappiCard", text)!!
        assertEquals(10550L, p.amount)
        assertEquals("FARMATODO QUINTAS DE DON", p.merchant)
        assertEquals("RappiCard", p.cardName)
    }

    @Test fun didiReceiptUsesSender() {
        val text = "Tu solicitud Pon Tu Precio del martes en la mañana\nmar, 17 nov, 2026\nMaría, gracias por usar Pon Tu Precio.\n" +
            "Total \$4.646\nDetalles de la tarifa\nTarifa \$4.603\nDuración de la solicitud 9min\n" +
            "Monto adicional por costo de combustible \$288\nBeneficio de DiDi Club -\$245\nMétodo de pago\nEn efectivo -\$4.646\n" +
            "Duda sobre la tarifa\nPara que todos los usuarios tengan una buena experiencia, los socios pueden esperar en el punto de encuentro.\n" +
            "Este un mensaje automático. No es necesario responder a este correo."
        val p = PaymentParser.parse(gm, "DiDi", text)!!
        assertEquals(4646L, p.amount)
        assertEquals("DiDi", p.merchant) // antes: "este correo" / "el punto de encuentro"
        assertEquals("Efectivo", p.cardName)
    }

    @Test fun didiCardPayment() {
        val p = PaymentParser.parse(gm, "DiDi", "Gracias por usar Pon Tu Precio.\nTotal \$6.800\nCupón -\$1.100\nMétodo de pago\nTarjeta de crédito/débito -\$6.800")!!
        assertEquals(6800L, p.amount)
        assertNull(p.cardName)
    }

    @Test fun pseReceipt() {
        val text = "PSE - Transacción Aprobada ✅ CUS 100000000\n¡Hola, María!\nLos siguientes son los datos de tu transacción:\n" +
            "Valor: \$ 566.000,00\nEmpresa: SIMPLE OI\nDescripción: Pago de Seguridad Social\nFecha de la transacción: 19/11/2026\n" +
            "Gracias por utilizar nuestro servicio. Cambia tus contraseñas con regularidad."
        val p = PaymentParser.parse(gm, "serviciopse", text)!!
        assertEquals(566000L, p.amount)
        assertEquals("SIMPLE OI", p.merchant)
        assertNull(p.cardName) // antes: "regularidad"
    }

    @Test fun promosAndStatementsAreIgnored() {
        assertNull(PaymentParser.parse(gm, "Temu", "¡amigo, ya tienes una recompensa de \$127.000 en Créditos! ¡Obtén tu recompensa de Black Friday con tu compra y disfrútala!"))
        assertNull(PaymentParser.parse(gm, "Temu", "¡Has recibido una oferta de Black Friday! Puedes obtener \$127.000 en Créditos después de tu compra."))
        assertNull(PaymentParser.parse(gm, "Temu", "Acepta tu retiro de regalo diario. Realiza tu compra \$300.000 créditos listo."))
        assertNull(PaymentParser.parse(gm, "Nu", "Llegó el extracto de tu tarjeta de crédito Nu. Pago mínimo \$711.790,14 Período facturado"))
        assertNull(PaymentParser.parse(gm, "LinkedIn", "You appeared in 1 searches this week"))
    }

    @Test fun nonEmailStrictCard() {
        assertNull(PaymentParser.cardName("Paga con regularidad", strict = true))
        assertEquals("RappiCard", PaymentParser.cardName("Compraste en D1 con tu RappiCard.", strict = true))
    }

    @Test fun temuOrderConfirmation() {
        val text = "Confirmación de tus pedidos de Temu del 29 nov 5:50 pm\nHola,\n¡Tu compra está confirmada! Estamos preparando tus pedidos.\n" +
            "Pedido 1 de 2\nObtén \$3.489 en crédito (igual a USD1.00 en crédito) si se entrega después del 7 ene.\nTotal del pedido\n\$311.390\nVe tu pedido"
        val p = PaymentParser.parse(gm, "Temu", text)!!
        assertEquals(311390L, p.amount)
        assertEquals("Temu", p.merchant)
    }
}
