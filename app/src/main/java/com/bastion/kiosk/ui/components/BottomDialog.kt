package com.bastion.kiosk.ui.components

import android.app.Activity
import androidx.activity.compose.LocalActivity
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import android.view.Gravity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.bastion.kiosk.ui.theme.BastionShapes

/**
 * A choice or confirmation dialog that rises from the bottom, within thumb reach (FR-016,
 * research R3). [buttons] sit side by side under the content; use [DialogButton] in them.
 * Set [scrollable] to false when the content scrolls by itself (a lazy list).
 */
@Composable
fun BottomDialog(
    onDismiss: () -> Unit,
    title: String? = null,
    dismissible: Boolean = true,
    scrollable: Boolean = true,
    buttons: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) = DialogFrame(onDismiss, title, dismissible, scrollable, bottom = true, buttons, content)

/** The same shell centred on screen, for progress and information. */
@Composable
fun CenterDialog(
    onDismiss: () -> Unit,
    title: String? = null,
    dismissible: Boolean = true,
    scrollable: Boolean = true,
    buttons: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) = DialogFrame(onDismiss, title, dismissible, scrollable, bottom = false, buttons, content)

/** A dialog text button that shares the row equally with the others. */
@Composable
fun RowScope.DialogButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    destructive: Boolean = false,
) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        shape = BastionShapes.Pill,
        colors = ButtonDefaults.textButtonColors(
            contentColor = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        ),
        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    }
}

/**
 * Tells [activity] about every touch and key press, without consuming it. Android reports only
 * those in the activity's own window, and the admin session must not run out while a dialog is in use.
 */
private fun Modifier.reportUseTo(activity: Activity?): Modifier = this
    .onPreviewKeyEvent { activity?.onUserInteraction(); false }
    .pointerInput(activity) {
        awaitPointerEventScope {
            while (true) {
                awaitPointerEvent(PointerEventPass.Initial)
                activity?.onUserInteraction()
            }
        }
    }

@Composable
private fun DialogFrame(
    onDismiss: () -> Unit,
    title: String?,
    dismissible: Boolean,
    scrollable: Boolean,
    bottom: Boolean,
    buttons: (@Composable RowScope.() -> Unit)?,
    content: @Composable ColumnScope.() -> Unit,
) {
    // Read from the activity window, outside the dialog: inside, the window is the dialog itself.
    val maxHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() } * 0.8f
    val activity = LocalActivity.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = dismissible,
            dismissOnClickOutside = dismissible,
        ),
    ) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            window?.setGravity(if (bottom) Gravity.BOTTOM else Gravity.CENTER)
            if (bottom) window?.setWindowAnimations(android.R.style.Animation_InputMethod)
        }
        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
            Surface(
                shape = BastionShapes.Dialog,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .reportUseTo(activity)
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .heightIn(max = maxHeight)
                    .semantics { if (title != null) paneTitle = title },
            ) {
                Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = if (buttons != null) 12.dp else 24.dp)) {
                    if (title != null) {
                        Text(
                            title,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(bottom = 16.dp).semantics { heading() },
                        )
                    }
                    Column(
                        Modifier
                            .weight(1f, fill = false)
                            .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        content = content,
                    )
                    if (buttons != null) {
                        Box(Modifier.padding(top = 12.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), content = buttons)
                        }
                    }
                }
            }
        }
    }
}
