package com.onthecrow.wallper.core.designsystem.component.tint

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.onthecrow.wallper.core.designsystem.R
import com.onthecrow.wallper.core.designsystem.component.colorpicker.ColorPicker
import com.onthecrow.wallper.core.designsystem.component.colorpicker.ColorPickerDefaults
import com.onthecrow.wallper.core.designsystem.component.colorpicker.HsvColor

/**
 * Opens [TintControls]. A plain icon button, without a container. It says whether the wallpaper has a tint: with one
 * ([isOn]) the icon is filled and in the accent.
 *
 * @param isOpen where the same button closes them again; null where it only opens them.
 */
@Composable
fun TintButton(isOn: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, isOpen: Boolean? = null) {
    val iconColor by animateColorAsState(
        targetValue = if (isOn) MaterialTheme.colorScheme.primary else LocalContentColor.current,
        label = "tint button",
    )
    val state = stringResource(if (isOn) R.string.tint_enabled else R.string.tint_disabled)
    IconButton(
        onClick = onClick,
        modifier = modifier.semantics {
            if (isOpen != null) selected = isOpen
            stateDescription = state
        },
    ) {
        Icon(
            painter = painterResource(if (isOn) R.drawable.ic_tint_filled else R.drawable.ic_tint),
            contentDescription = stringResource(R.string.tint),
            tint = iconColor,
        )
    }
}

/**
 * A tint's colour and its switch, whose row says «Tint enabled» or «Tint disabled». A touch on the picker changes
 * only the colour: the switch alone switches the tint.
 *
 * @param sidePadding from the sides to the picker's card and the switch's row.
 */
@Composable
fun TintControls(
    tint: TintChoice,
    onColorChange: (HsvColor) -> Unit,
    onToggle: () -> Unit,
    sidePadding: Dp,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth()) {
        ColorPicker(
            color = tint.color,
            onColorChange = onColorChange,
            modifier = Modifier.padding(horizontal = sidePadding - ColorPickerDefaults.EdgeInset),
        )
        // The row toggles as a whole, like the settings' switches, and says which way it is.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(value = tint.isOn, role = Role.Switch, onValueChange = { onToggle() })
                .padding(horizontal = sidePadding, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // One fades into the other, like the label of original / optimised.
            AnimatedContent(
                targetState = tint.isOn,
                modifier = Modifier.weight(1f),
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                contentAlignment = Alignment.CenterStart,
                label = "tint switch label",
            ) { isOn ->
                Text(
                    text = stringResource(if (isOn) R.string.tint_enabled else R.string.tint_disabled),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            Switch(checked = tint.isOn, onCheckedChange = null)
        }
    }
}

@Preview
@Composable
private fun TintControlsPreview() {
    Surface {
        TintControls(tint = TintChoice(isOn = true), onColorChange = {}, onToggle = {}, sidePadding = 24.dp)
    }
}
