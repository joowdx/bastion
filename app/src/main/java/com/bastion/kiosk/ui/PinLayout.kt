package com.bastion.kiosk.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import com.bastion.kiosk.ui.admin.TwoPaneWidth

/** SHORT is side by side with Unlock under the PIN text, for phones in landscape. */
enum class PinArrangement { STACKED, SIDE_BY_SIDE, SHORT }

data class PinLayout(val arrangement: PinArrangement, val key: Dp)

val PinKeySize = 72.dp
val PinKeyGap = 12.dp
val PinColumnGap = 20.dp
/** Three key columns. Smaller keys keep this width, so Cancel still fits its column. */
val PinKeypadWidth = PinKeySize * 3 + PinColumnGap * 2
val ShortPinPadding = 12.dp

/** How the PIN screen fits a window of [width] by [height] (005 research R10). Pure. */
fun pinLayout(width: Dp, height: Dp): PinLayout = when {
    // The same limit as a short window's title bar (005 research R2).
    width > height && height < 480.dp && width >= PinKeypadWidth * 2 -> PinLayout(
        PinArrangement.SHORT,
        ((height - ShortPinPadding * 2 - PinKeyGap * 3) / 4).coerceIn(48.dp, PinKeySize),
    )
    width >= TwoPaneWidth -> PinLayout(PinArrangement.SIDE_BY_SIDE, PinKeySize)
    else -> PinLayout(PinArrangement.STACKED, PinKeySize)
}
