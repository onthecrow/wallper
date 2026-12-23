package com.onthecrow.wallper.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.onthecrow.wallper.core.designsystem.R
import com.onthecrow.wallper.core.designsystem.theme.WallperTheme

/**
 * Where a picture is to be, until it is made or loaded: the theme's colours and a picture's icon in the middle.
 * Without the icon ([showsIcon]) where something else is in the middle.
 */
@Composable
fun PicturePlaceholder(modifier: Modifier = Modifier, showsIcon: Boolean = true) {
    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        if (showsIcon) {
            Icon(
                painter = painterResource(R.drawable.ic_picture),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(IconSize),
            )
        }
    }
}

private val IconSize = 40.dp

@Preview(widthDp = 200, heightDp = 200)
@Composable
private fun PicturePlaceholderPreview() {
    WallperTheme {
        PicturePlaceholder()
    }
}
