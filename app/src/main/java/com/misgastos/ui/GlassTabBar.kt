package com.misgastos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Barra de pestañas flotante de vidrio (cápsula) que solo navega, y el botón + como botón flotante
 * aparte, encima de la barra y alineado a la derecha: la acción principal no le quita espacio a las
 * pestañas. El vidrio de la barra es más opaco que en las tarjetas porque el contenido pasa por
 * debajo al hacer scroll y los íconos deben seguir leyéndose.
 */
@Composable
fun GlassTabBar(
    tab: Int,
    onSelect: (Int) -> Unit,
    showAdd: Boolean,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.End,
    ) {
        if (showAdd) {
            Box(
                Modifier.padding(end = 6.dp, bottom = 12.dp).size(58.dp)
                    .shadow(14.dp, RoundedCornerShape(20.dp))
                    .clip(RoundedCornerShape(20.dp)).background(Blue)
                    .border(1.dp, Color.White.copy(alpha = 0.30f), RoundedCornerShape(20.dp))
                    .clickable(role = Role.Button, onClick = onAdd),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Add, "Agregar gasto", Modifier.size(28.dp), tint = Color.White)
            }
        }
        Row(
            Modifier.fillMaxWidth().height(62.dp)
                .clip(RoundedCornerShape(50)).background(Night.copy(alpha = 0.93f))
                .glass(RoundedCornerShape(50), tint = 0.10f, edge = 0.35f)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TABS.forEachIndexed { i, t ->
                val selected = i == tab
                Column(
                    Modifier.weight(1f).padding(horizontal = 2.dp).clip(RoundedCornerShape(22.dp))
                        .background(if (selected) Color.White.copy(alpha = 0.16f) else Color.Transparent)
                        .clickable(role = Role.Tab) { onSelect(i) }
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        t.icon, contentDescription = t.title, Modifier.size(22.dp),
                        tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        t.title, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
