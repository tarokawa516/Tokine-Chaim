package com.example.ui.components

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.R
import com.example.model.ChimeTone

@StringRes
fun ChimeTone.nameResId(): Int = when (this) {
    ChimeTone.FURIN -> R.string.tone_furin_name
    ChimeTone.MOKKIN -> R.string.tone_mokkin_name
    ChimeTone.ORIN -> R.string.tone_orin_name
    ChimeTone.SHIZUKU -> R.string.tone_shizuku_name
}

@StringRes
fun ChimeTone.descriptionResId(): Int = when (this) {
    ChimeTone.FURIN -> R.string.tone_furin_desc
    ChimeTone.MOKKIN -> R.string.tone_mokkin_desc
    ChimeTone.ORIN -> R.string.tone_orin_desc
    ChimeTone.SHIZUKU -> R.string.tone_shizuku_desc
}

fun ChimeTone.iconVector(): ImageVector = when (this) {
    ChimeTone.FURIN -> Icons.Rounded.NotificationsActive
    ChimeTone.MOKKIN -> Icons.Rounded.MusicNote
    ChimeTone.ORIN -> Icons.Rounded.AutoAwesome
    ChimeTone.SHIZUKU -> Icons.Rounded.WaterDrop
}
