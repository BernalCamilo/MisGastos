package com.misgastos.notif

import kotlin.math.roundToLong

data class ParsedPayment(
    val amount: Long,
    val merchant: String,
    /** Nombre de la tarjeta o medio de pago que menciona la notificación (ej. "RappiCard"). */
    val cardName: String? = null,
    /** Banco que envía el aviso, si lo dice (ej. "Banco de Occidente informa…"). */
    val issuer: String? = null,
)

/**
 * Extrae valor y comercio del texto de una notificación de pago.
 *
 * Formatos que reconoce (ejemplos):
 *  - Google Wallet: título "Éxito Unicentro", texto "$45.900 con Visa ••1234"
 *  - Banco: "Compraste $45.900 en EXITO UNICENTRO con tu tarjeta *1234"
 *  - SMS/Banco: "Compra por $45.900,00 en EXITO UNICENTRO 14:22. 03/11/2026 T.Cred *1234"
 *  - "Pagaste $12.000 a RAPPI"
 *  - SMS Occidente: "Banco de Occidente informa que realizaste Compra en DFRITOS por $33400 el 09/11/2026 a las 21:47…"
 *  - App de Rappi: "RappiCard | Compra exitosa / Tu compra en Novaventa por $ 1.500 fue exitosa."
 *  - Correos (Gmail, Outlook): recibos con etiquetas, ej. "Monto $10.550 … Comercio FARMATODO",
 *    "Total $4.646" (DiDi), "Valor: $ 566.000,00 Empresa: SIMPLE OI" (PSE).
 */
object PaymentParser {
    const val GOOGLE_WALLET = "com.google.android.apps.walletnfcrel"
    const val SAMSUNG_WALLET = "com.samsung.android.spay"
    const val UNKNOWN_MERCHANT = "Pago sin contacto"

    /** Apps monitoreadas por defecto. Se pueden agregar más desde Ajustes. */
    val DEFAULT_PACKAGES = setOf(
        GOOGLE_WALLET,
        SAMSUNG_WALLET,
        "com.todo1.mobile",      // Bancolombia
        "com.nequi.MobileApp",   // Nequi
        "com.nu.production",     // Nu
        "com.grability.rappi",   // Rappi (RappiCard)
    )

    val KNOWN_APPS = mapOf(
        GOOGLE_WALLET to "Google Wallet",
        SAMSUNG_WALLET to "Samsung Wallet",
        "com.todo1.mobile" to "Bancolombia",
        "com.nequi.MobileApp" to "Nequi",
        "com.nu.production" to "Nu",
        "com.grability.rappi" to "Rappi",
        "com.google.android.apps.messaging" to "Mensajes (SMS)",
        "com.samsung.android.messaging" to "Mensajes Samsung (SMS)",
        "com.google.android.gm" to "Gmail",
        "com.microsoft.office.outlook" to "Outlook",
        "com.samsung.android.email.provider" to "Correo Samsung",
    )

    /** Apps de correo: se leen solo los recibos, con reglas propias. */
    val EMAIL_APPS = setOf("com.google.android.gm", "com.microsoft.office.outlook", "com.samsung.android.email.provider")

    /** Correos que mencionan dinero pero no son una compra: publicidad, créditos, extractos, facturas por pagar. */
    private val emailNotPurchaseKw = Regex(
        """en\s+cr[eé]ditos|recompensa|black\s*friday|oferta|de\s+regalo|regalo\s+diario|\bgana\b|cashback|""" +
            """extracto|pago\s+m[ií]nimo|tu\s+factura|l[ií]mite\s+de\s+pago|fue\s+entregado|entrega\s+de\s+tu\s+pedido|""" +
            """cr[eé]dito\s+de\s+\$|desde\s+\$|aprovecha|suscr[ií]bete""",
        RegexOption.IGNORE_CASE,
    )
    /** "Total $4.646", "Monto" y en la línea siguiente "$10.550", "Valor: $ 566.000,00". */
    private val labeledAmount = Regex(
        """\b(?:total(?:\s+(?:pagado|del\s+pedido|de\s+(?:la|tu)\s+compra|a\s+pagar))?|monto|valor(?:\s+(?:total|pagado|de\s+la\s+compra))?|importe)\s*:?\s*(?:COP\s*)?\$\s?([0-9](?:[0-9.,]*[0-9])?)""",
        RegexOption.IGNORE_CASE,
    )
    /** "Comercio" y en la línea siguiente "FARMATODO QUINTAS", "Empresa: SIMPLE OI", "Establecimiento: D1". */
    private val labeledMerchant = Regex(
        """(?:^|\n|\s)(?:comercio|establecimiento|empresa|tienda)\s*:?[ \t]*\n?[ \t]*([^\n_]+?)\s*(?=\n|_{3,}|\s{2,}|\s+(?:descripci[oó]n|fecha|no\.|m[eé]todo|valor|cus)\b|$)""",
        RegexOption.IGNORE_CASE,
    )
    private val cashKw = Regex("""m[eé]todo\s+de\s+pago\s*:?\s*(?:en\s+)?efectivo""", RegexOption.IGNORE_CASE)
    /** El título de un correo es el remitente; estos no sirven como comercio. */
    private val genericSender = Regex("""^(gmail|outlook|correo|\d+\s+mensajes?\s+nuevos?|.*@.*)$""", RegexOption.IGNORE_CASE)

    private val amountRegex = Regex(
        """(?:COP|\$|USD)\s?([0-9](?:[0-9.,]*[0-9])?)|([0-9](?:[0-9.,]*[0-9])?)\s?(?:COP|pesos)""",
        RegexOption.IGNORE_CASE,
    )
    private val purchaseKw = Regex(
        """compra|pagaste|\bpago|pagó|transacci|débito|debito|purchase|paid|spent|cargo""", // \bpago: "postpago" no cuenta
        RegexOption.IGNORE_CASE,
    )
    private val incomeKw = Regex(
        """recibiste|te envi|te consign|abono|reembolso|devoluci|revers|received|refund|ingreso|""" +
            // Pagos a la tarjeta o al crédito: mueven plata entre tus cuentas, no son un gasto.
            """gracias\s+por\s+(?:tu|su)\s+pago|pago\s+(?:de|a)\s+(?:tu|su)\s+(?:tarjeta|cr[eé]dito|obligaci)|""" +
            """pago\s+recibido|recibimos\s+(?:tu|su)\s+pago|aplicamos\s+(?:tu|su)\s+pago""",
        RegexOption.IGNORE_CASE,
    )
    /** Compras que NO se hicieron: rechazadas, declinadas, fallidas, canceladas. */
    private val rejectedKw = Regex(
        """rechaz|declinad|denegad|no aprobad|no (?:fue |ha sido )?exitos|fallid|no se pudo|no pudimos|""" +
            """fondos insuficientes|l[ií]mite insuficiente|cancelad|anulad|declined|rejected|failed""",
        RegexOption.IGNORE_CASE,
    )

    /**
     * Publicidad con valores en dinero ("Compra hoy y gana $50.000"): no es un gasto. También los
     * cupos que ofrecen ("Addi: tu compra activó un cupo de $600.000… Aplican T&C") y los planes
     * ("Trae tu número a Claro postpago… $53.900").
     */
    private val promoKw = Regex(
        """aprovecha|descuento|promoci|oferta|\bgana\b|ganar|cashback|cup[oó]n|sorteo|participa|beneficio|""" +
            """\bcupo\b|desbloque|disponibles?\s+para|aplican\s+(?:t\s*[&y]\s*c|t[eé]rminos|condiciones)|\bt\s*[&y]\s*c\b|""" +
            """trae\s+tu|estrena""",
        RegexOption.IGNORE_CASE,
    )

    /** "Compra en DFRITOS por $33400", "Tu compra en Novaventa por $ 1.500": el comercio va antes del valor. */
    private val buyAtForRegex = Regex(
        """\b(?:compra(?:ste)?|pag(?:aste|o)|cargo)\s+(?:realizada\s+|aprobada\s+)?(?:en|a)\s+(.+?)\s+por\s+(?:\$|COP)""",
        RegexOption.IGNORE_CASE,
    )

    /** "Banco de Occidente informa…", "Bancolombia le informa…": el banco que envía el aviso. */
    private val issuerRegex = Regex(
        """\b(Banco\s+(?:de\s+|del\s+)?[A-Za-zÁÉÍÓÚáéíóúÑñ]+(?:\s+[A-Za-zÁÉÍÓÚáéíóúÑñ]+)?|Bancolombia|Davivienda|BBVA|""" +
            """Scotiabank Colpatria|Colpatria|AV Villas|Ita[uú]|Falabella|Lulo Bank)\s+(?:le\s+|te\s+)?inform""",
        RegexOption.IGNORE_CASE,
    )

    fun issuer(full: String): String? = issuerRegex.find(full)?.groupValues?.get(1)?.trim()

    /** "USD 15,99", "US$ 20", "EUR 9,99": el valor no está en pesos. */
    private val foreignRegex = Regex("""\b(?:USD|US\$|EUR|€)\s?[0-9]""", RegexOption.IGNORE_CASE)

    /** Compra en otra moneda: no se registra, porque el valor en pesos lo da el banco después (extracto). */
    fun isForeign(title: String?, text: String?): Boolean =
        foreignRegex.containsMatchIn(listOfNotNull(title, text).joinToString(" "))

    /** La notificación habla de una compra que no se completó (no debe registrarse). */
    fun isRejected(title: String?, text: String?): Boolean =
        rejectedKw.containsMatchIn(listOfNotNull(title, text).joinToString(" "))

    private val merchantRegex = Regex(
        """(?:^|\s)(?:en|a|at)\s+(?!las?\s|los\s|tus?\s|sus?\s)(.+?)(?=\s+(?:con|el|desde|por|a las|with|on|tarjeta|T\.?\s?Cred|T\.?\s?Deb|(?:en|a)\s+\d+\s+cuotas?)\b|\s+\d{1,2}:\d{2}|\s+\d{1,2}/\d{1,2}|[.;,](?:\s|$)|$)""",
        RegexOption.IGNORE_CASE,
    )

    /**
     * "... con tu RappiCard", "... con RappiCard Visa ••1234", "... con tu tarjeta Rappi".
     * "con tu tarjeta terminada en 1178" no trae nombre: el nombre no puede empezar por "terminada".
     */
    private val cardRegex = Regex(
        """\b(?:con|with|usando)\s+(?:(?:tu|la|su|your)\s+)?(?:tarjeta(?:\s+de)?(?:\s+cr[eé]dito|\s+d[eé]bito)?\s+)?(?!termina|final|que\s+termina)(.+?)(?=\s*(?:[*•·]|[xX]{2,}|\.{3}|termina|final|\d{3,}|[.,;:(]|\s-\s|$))""",
        RegexOption.IGNORE_CASE,
    )
    /**
     * Fuera de las wallets solo cuenta un nombre que venga después de "con tu/su/la" o "con tarjeta"
     * ("con tu RappiCard", "con tu tarjeta Rappi"). Así frases como "con regularidad" no se toman
     * como medio de pago.
     */
    private val strictCardRegex = Regex(
        """\b(?:con|with|usando)\s+(?:(?:tu|la|su|your)\s+(?:tarjeta(?:\s+de)?(?:\s+cr[eé]dito|\s+d[eé]bito)?\s+)?|tarjeta(?:\s+de)?(?:\s+cr[eé]dito|\s+d[eé]bito)?\s+)(?!termina|final|que\s+termina|compra|cuenta|app\b)(.+?)(?=\s*(?:[*•·]|[xX]{2,}|\.{3}|termina|final|\d{3,}|[.,;:(!]|\s-\s|\n|$))""",
        RegexOption.IGNORE_CASE,
    )
    private val networkWord = Regex("""\b(visa|master\s?card|amex|american express|diners)\b""", RegexOption.IGNORE_CASE)
    private val genericCard = Regex("""^(tarjeta|t\.?\s?cr[eé]d|cr[eé]dito|d[eé]bito|tu tarjeta|la tarjeta)$""", RegexOption.IGNORE_CASE)

    /** Nombre de la tarjeta: "RappiCard Visa" -> "RappiCard"; si solo dice "Visa", queda "Visa". */
    fun cardName(full: String, strict: Boolean = false): String? {
        val raw = (if (strict) strictCardRegex else cardRegex).find(full)?.groupValues?.get(1)?.trim()?.trim('*', '•', '·', '-', ' ') ?: return null
        if (raw.length < 2 || genericCard.matches(raw)) return null
        if (strict && raw.split(Regex("""\s+""")).size > 3) return null
        val withoutNetwork = networkWord.replace(raw, "").replace(Regex("""\s+"""), " ").trim()
        return (withoutNetwork.ifEmpty { raw }).take(30)
    }

    /** Filtro barato antes de hacer cualquier trabajo. */
    fun containsAmount(text: String): Boolean = amountRegex.containsMatchIn(text)

    fun parse(pkg: String, title: String?, text: String?): ParsedPayment? {
        val full = listOfNotNull(title, text).joinToString(" ")
        if (incomeKw.containsMatchIn(full)) return null
        if (rejectedKw.containsMatchIn(full)) return null
        // El valor se busca primero en el texto y después en el título: en Wallet el título es el
        // comercio y puede traer números ("CARULLA CALLE 85" + "COP22,053.00" daba "85 COP").
        val textStart = if (title != null && text != null) title.length + 1 else 0
        val match = (if (text != null) amountRegex.find(full, textStart) else null) ?: amountRegex.find(full) ?: return null
        val amount = parseAmount(match.groupValues[1].ifEmpty { match.groupValues[2] }) ?: return null
        if (amount <= 0) return null

        if (pkg == GOOGLE_WALLET || pkg == SAMSUNG_WALLET) {
            // En las wallets el título suele ser el comercio y el texto el valor.
            val fromTitle = title?.trim()?.takeIf { it.isNotEmpty() && !containsAmount(it) }
            val merchant = fromTitle ?: merchantFrom(full.substring(match.range.last + 1)) ?: UNKNOWN_MERCHANT
            return ParsedPayment(amount, clean(merchant), cardName(full))
        }

        if (pkg in EMAIL_APPS) return parseEmail(title, full)

        if (foreignRegex.containsMatchIn(full)) return null
        if (!purchaseKw.containsMatchIn(full)) return null
        if (promoKw.containsMatchIn(full)) return null
        // Primero "compra en X por $" (Occidente, Rappi, Nu); luego el comercio después del valor.
        val merchant = buyAtForRegex.find(full)?.groupValues?.get(1)?.trim()?.takeIf { it.length >= 2 }
            ?: merchantFrom(full.substring(match.range.last + 1))
            ?: merchantFrom(full)
            ?: title?.trim()?.takeIf { it.isNotEmpty() && !containsAmount(it) && !purchaseKw.containsMatchIn(it) }
            ?: UNKNOWN_MERCHANT
        return ParsedPayment(amount, clean(merchant), cardName(full, strict = true), issuer(full))
    }

    /**
     * Correos: solo recibos. Deben traer el valor con etiqueta ("Total", "Monto", "Valor") o la frase
     * "compra en X por $", y no ser publicidad ni extractos. El comercio sale de la etiqueta
     * ("Comercio", "Empresa"), de "compra en X por" o, si no, del remitente (ej. DiDi).
     */
    private fun parseEmail(title: String?, full: String): ParsedPayment? {
        if (emailNotPurchaseKw.containsMatchIn(full)) return null
        if (!purchaseKw.containsMatchIn(full)) return null
        val buyAt = buyAtForRegex.find(full)
        val raw = labeledAmount.find(full)?.groupValues?.get(1)
            ?: buyAt?.let { amountRegex.find(full, it.range.last - 4) }?.let { it.groupValues[1].ifEmpty { it.groupValues[2] } }
            ?: return null
        val amount = parseAmount(raw)?.takeIf { it > 0 } ?: return null
        val sender = title?.trim()?.takeIf { it.isNotEmpty() && !containsAmount(it) && !genericSender.matches(it) }
        val merchant = labeledMerchant.find(full)?.groupValues?.get(1)?.trim()?.takeIf { it.length >= 2 && !containsAmount(it) }
            ?: buyAt?.groupValues?.get(1)?.trim()?.takeIf { it.length >= 2 }
            ?: sender
            ?: UNKNOWN_MERCHANT
        val card = if (cashKw.containsMatchIn(full)) "Efectivo" else cardName(full, strict = true)
        return ParsedPayment(amount, clean(merchant), card, issuer(full))
    }

    private fun merchantFrom(s: String): String? =
        merchantRegex.find(s)?.groupValues?.get(1)?.trim()?.takeIf { it.length >= 2 && !containsAmount(it) }

    private fun clean(m: String) = m.trim().trim('*', '-', ':', ' ').take(40)

    /** "45.900" -> 45900, "45.900,50" -> 45901, "1,234.56" -> 1235, "12000" -> 12000 */
    fun parseAmount(raw: String): Long? {
        val s = raw.trim().trimEnd('.', ',')
        val lastDot = s.lastIndexOf('.')
        val lastComma = s.lastIndexOf(',')
        val decimalIdx = when {
            lastDot >= 0 && lastComma >= 0 -> maxOf(lastDot, lastComma)
            lastComma >= 0 && s.length - lastComma - 1 in 1..2 -> lastComma
            lastDot >= 0 && s.length - lastDot - 1 in 1..2 -> lastDot
            else -> -1
        }
        val intDigits = (if (decimalIdx >= 0) s.substring(0, decimalIdx) else s).filter { it.isDigit() }
        val decDigits = if (decimalIdx >= 0) s.substring(decimalIdx + 1).filter { it.isDigit() } else ""
        val intPart = intDigits.toLongOrNull() ?: return null
        val dec = if (decDigits.isEmpty()) 0.0 else ("0.$decDigits").toDouble()
        return (intPart + dec).roundToLong()
    }
}
