package com.onthecrow.wallper.wallpapers.view

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.graphics.ExperimentalAnimationGraphicsApi
import androidx.compose.animation.graphics.res.animatedVectorResource
import androidx.compose.animation.graphics.res.rememberAnimatedVectorPainter
import androidx.compose.animation.graphics.vector.AnimatedImageVector
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.onthecrow.wallper.wallpapers.domain.model.CatalogDownload
import com.onthecrow.wallper.wallpapers.ui.R
import kotlinx.coroutines.delay

/**
 * The middle of a catalog video's card while it isn't downloaded: the download icon on a dark disc, so that it
 * reads on a bright picture. While it downloads a wavy ring shows how far it got (spinning while that isn't
 * known: waiting for the network or another try), and the icon's arrow goes down and up while bytes come.
 *
 * The icon is still on every card but one that downloads: a still vector is parsed once for the whole list,
 * the animated one for each card that shows it, while the card comes into the list as it scrolls.
 */
@Composable
internal fun BoxScope.CatalogDownloadMark(download: CatalogDownload?) {
    val isDownloading = download is CatalogDownload.Waiting || download is CatalogDownload.Running
    Box(modifier = Modifier.align(Alignment.Center).size(RingSize), contentAlignment = Alignment.Center) {
        Box(modifier = Modifier.size(DiscSize).background(DiscColor, CircleShape))
        if (isDownloading) {
            val progress = download?.progress
            if (progress != null) {
                val shown by animateFloatAsState(targetValue = progress, label = "download progress")
                CircularWavyProgressIndicator(
                    progress = { shown },
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = TrackColor,
                )
            } else {
                CircularWavyProgressIndicator(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = TrackColor,
                )
            }
        }
        Icon(
            painter = if (download is CatalogDownload.Running) {
                bouncingDownloadIcon()
            } else {
                painterResource(R.drawable.ic_catalog_download)
            },
            contentDescription = stringResource(if (isDownloading) R.string.catalog_downloading else R.string.catalog_download),
            modifier = Modifier.size(IconSize),
            tint = IconColor,
        )
    }
}

/**
 * The download icon whose arrow goes down and back up for as long as it is shown: the animation played forwards,
 * then backwards, in turn. It starts and ends where the still icon is.
 */
@OptIn(ExperimentalAnimationGraphicsApi::class)
@Composable
private fun bouncingDownloadIcon(): Painter {
    val icon = AnimatedImageVector.animatedVectorResource(R.drawable.avd_catalog_download)
    var atEnd by remember { mutableStateOf(false) }
    LaunchedEffect(icon) {
        while (true) {
            atEnd = !atEnd
            delay(icon.totalDuration.toLong())
        }
    }
    return rememberAnimatedVectorPainter(icon, atEnd)
}

private val RingSize = 64.dp
private val DiscSize = 52.dp
private val IconSize = 28.dp

/** As the card's corner shades and labels: black under, Material's grey 100 over. */
private val DiscColor = Color.Black.copy(alpha = 0.55f)
private val IconColor = Color(0xFFF5F5F5)
private val TrackColor = Color.White.copy(alpha = 0.3f)
