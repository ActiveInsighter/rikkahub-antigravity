package me.rerere.rikkahub.ui.components.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import me.rerere.rikkahub.ui.theme.LocalWarmTheme

@Composable
internal fun RikkaSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        enabled = enabled,
        colors = if (LocalWarmTheme.current) {
            SwitchDefaults.colors(
                checkedTrackColor = scheme.secondary,
                checkedThumbColor = scheme.onSecondary,
            )
        } else {
            SwitchDefaults.colors()
        },
    )
}
