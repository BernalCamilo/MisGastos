package com.misgastos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.Coffee
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.Fastfood
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Flight
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LocalGasStation
import androidx.compose.material.icons.outlined.LocalHospital
import androidx.compose.material.icons.outlined.LunchDining
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Pets
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.SportsBar
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.text.Normalizer

/**
 * Ícono de cada categoría, deducido del nombre (Comida → plato, Transporte → bus...).
 * Así la categoría se reconoce por su forma y no solo por el color.
 */
object CategoryIcons {
    private val RULES: List<Pair<List<String>, ImageVector>> = listOf(
        listOf("almuerzo", "corrientazo", "restaurante") to Icons.Outlined.LunchDining,
        listOf("hormiga", "cafe", "tinto", "snack", "antojo") to Icons.Outlined.Coffee,
        listOf("comida", "domicilio", "rappi", "comer") to Icons.Outlined.Fastfood,
        listOf("mercado", "supermercado", "tienda", "despensa") to Icons.Outlined.ShoppingCart,
        listOf("transporte", "taxi", "uber", "didi", "bus", "transmilenio", "metro", "moto") to Icons.Outlined.DirectionsBus,
        listOf("gasolina", "carro", "parqueadero", "peaje") to Icons.Outlined.LocalGasStation,
        listOf("suscrip", "netflix", "spotify", "streaming") to Icons.Outlined.Subscriptions,
        listOf("entreten", "cine", "ocio", "salida", "plan") to Icons.Outlined.Movie,
        listOf("rumba", "bar", "trago", "cerveza") to Icons.Outlined.SportsBar,
        listOf("servicio", "factura", "luz", "agua", "gas", "internet", "recibo") to Icons.Outlined.Receipt,
        listOf("celular", "plan de datos", "telefon") to Icons.Outlined.Smartphone,
        listOf("salud", "droguer", "farmac", "medic", "eps") to Icons.Outlined.LocalHospital,
        listOf("gimnasio", "gym", "deporte") to Icons.Outlined.FitnessCenter,
        listOf("belleza", "peluquer", "cuidado") to Icons.Outlined.Spa,
        listOf("ropa", "vestuario", "zapato") to Icons.Outlined.Checkroom,
        listOf("compra", "shopping", "temu", "amazon") to Icons.Outlined.ShoppingBag,
        listOf("arriendo", "hogar", "casa", "administracion") to Icons.Outlined.Home,
        listOf("educa", "curso", "universidad", "colegio", "libro") to Icons.Outlined.School,
        listOf("viaje", "vuelo", "hotel") to Icons.Outlined.Flight,
        listOf("mascota", "perro", "gato") to Icons.Outlined.Pets,
        listOf("regalo") to Icons.Outlined.CardGiftcard,
        listOf("sin categoria") to Icons.Outlined.HelpOutline,
    )

    private fun norm(s: String) = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}"), "")

    fun forName(name: String?): ImageVector {
        val n = norm(name ?: return Icons.Outlined.HelpOutline)
        return RULES.firstOrNull { (keys, _) -> keys.any { n.contains(it) } }?.second ?: Icons.Outlined.Category
    }
}

/** Cuadro con el color "billete" de la categoría y su ícono en blanco. */
@Composable
fun CategoryBadge(name: String?, color: Long, size: Dp = 34.dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).background(billColor(color), RoundedCornerShape(size * 0.3f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(CategoryIcons.forName(name), contentDescription = null, Modifier.size(size * 0.56f), tint = Color.White)
    }
}
