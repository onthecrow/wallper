package com.onthecrow.wallper.settings

import com.onthecrow.wallper.core.navigation.Destination
import kotlinx.serialization.Serializable

/** The form that sends a message to the author, opened from the settings. */
@Serializable
data object FeedbackDestination : Destination
