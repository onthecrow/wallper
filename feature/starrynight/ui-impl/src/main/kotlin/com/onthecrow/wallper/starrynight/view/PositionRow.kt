package com.onthecrow.wallper.starrynight.view

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.onthecrow.wallper.starrynight.ui.R

/**
 * Where the screen is on its way over the painting's width: a slider with a button at each end of it for the
 * smallest step, and the number.
 */
@Composable
internal fun PositionRow(
    position: Float,
    onPositionChange: (Float) -> Unit,
    onStep: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val label = stringResource(R.string.starry_night_position, position * 100)
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        StepButton(
            icon = R.drawable.ic_position_left,
            description = R.string.starry_night_position_left,
            enabled = enabled && position > 0f,
            onClick = { onStep(-1) },
        )
        Slider(
            value = position,
            onValueChange = onPositionChange,
            enabled = enabled,
            modifier = Modifier
                .weight(1f)
                .semantics { contentDescription = label },
        )
        StepButton(
            icon = R.drawable.ic_position_right,
            description = R.string.starry_night_position_right,
            enabled = enabled && position < 1f,
            onClick = { onStep(1) },
        )
        // As wide as it gets, so that the slider keeps still under the finger.
        Text(
            text = stringResource(R.string.starry_night_percent, position * 100),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.widthIn(min = 56.dp),
        )
    }
}

@Composable
private fun StepButton(@DrawableRes icon: Int, @StringRes description: Int, enabled: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled) {
        Icon(painter = painterResource(icon), contentDescription = stringResource(description))
    }
}
