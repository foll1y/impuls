package com.impuls.app.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.impuls.app.data.model.CardType

data class CardTypeVisual(
    val icon: ImageVector,
    val accent: Color,
    val container: Color,
)

fun CardType.visual(): CardTypeVisual = when (this) {
    CardType.TASK -> CardTypeVisual(
        icon = Icons.Rounded.CheckCircle,
        accent = Color(0xFF0F8B6C),
        container = Color(0x220F8B6C),
    )
    CardType.IDEA -> CardTypeVisual(
        icon = Icons.Rounded.Lightbulb,
        accent = Color(0xFFD9820B),
        container = Color(0x22D9820B),
    )
    CardType.PLAN -> CardTypeVisual(
        icon = Icons.Rounded.Event,
        accent = Color(0xFF3965D6),
        container = Color(0x223965D6),
    )
    CardType.NOTE -> CardTypeVisual(
        icon = Icons.Rounded.Description,
        accent = Color(0xFF7B52AB),
        container = Color(0x227B52AB),
    )
}
