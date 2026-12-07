package com.bastion.kiosk.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.bastion.kiosk.R

/** The in-app rook, drawn from the same path as the launcher icon (data-model.md RookMark). */
@Composable
fun RookMark(
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    tint: Color = MaterialTheme.colorScheme.primary,
    contentDescription: String? = null,
) {
    Icon(
        painterResource(R.drawable.ic_rook),
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier.size(size),
    )
}
