package com.onthecrow.wallper.core.navigation.impl

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import androidx.savedstate.serialization.SavedStateConfiguration
import com.onthecrow.wallper.core.navigation.Destination
import com.onthecrow.wallper.core.navigation.FeatureEntry
import com.onthecrow.wallper.core.navigation.NavigationProvider
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import timber.log.Timber
import javax.inject.Inject

/**
 * Navigation3 host. Unlike NomadRates it uses the official per-entry ViewModelStore decorator instead of
 * a hand-written scope controller: Hilt needs an owner with a default factory to create `@HiltViewModel`s.
 */
internal class NavigationProviderImpl @Inject constructor(
    private val navigator: NavigatorImpl,
    private val entries: Set<@JvmSuppressWildcards FeatureEntry<*>>,
    @param:StartDestination private val startDestination: Destination,
) : NavigationProvider {

    @Composable
    override fun Navigation(modifier: Modifier) {
        val entryMap = remember(entries) { entries.associateBy { it.keyClass } }
        val config = remember(entries) {
            SavedStateConfiguration {
                serializersModule = SerializersModule {
                    polymorphic(NavKey::class) {
                        entries.forEach { entry ->
                            @Suppress("UNCHECKED_CAST")
                            val typedEntry = entry as FeatureEntry<NavKey>
                            subclass(typedEntry.keyClass, typedEntry.serializer)
                        }
                    }
                }
            }
        }
        val backStack = rememberNavBackStack(config, startDestination)
        val direction = remember { LastChange() }
        val goBack = remember(backStack) {
            {
                if (backStack.size > 1) {
                    direction.wentBack = true
                    backStack.removeLastOrNull()
                }
            }
        }

        LaunchedEffect(navigator) {
            navigator.commands.collect { command ->
                when (command) {
                    is NavigationCommand.To -> {
                        direction.wentBack = false
                        backStack.add(command.destination)
                    }
                    is NavigationCommand.Back -> goBack()
                }
            }
        }

        LaunchedEffect(backStack) {
            // By the serializer's name: a release build calls the classes something else. Without what is in the
            // destination, which may be the address of the user's media.
            snapshotFlow { backStack.lastOrNull() }.collect { key ->
                val name = key?.let { entryMap[it::class] }?.serializer?.descriptor?.serialName
                Timber.i("Screen: %s", name?.removePrefix("com.onthecrow.wallper."))
            }
        }

        // The same instances at every recomposition: NavDisplay compares its entries, their content too, to
        // tell a screen that closes from one that opens.
        val saveableStateDecorator = rememberSaveableStateHolderNavEntryDecorator<NavKey>()
        val viewModelStoreDecorator = rememberViewModelStoreNavEntryDecorator<NavKey>()
        val entryDecorators = remember(saveableStateDecorator, viewModelStoreDecorator) {
            listOf(saveableStateDecorator, viewModelStoreDecorator)
        }
        val entryProvider = remember(entryMap) {
            { key: NavKey ->
                NavEntry(key) {
                    @Suppress("UNCHECKED_CAST")
                    val entry = entryMap[key::class] as? FeatureEntry<NavKey>
                        ?: error("No screen registered for ${key::class.simpleName}")
                    entry.content(key, Modifier.fillMaxSize())
                }
            }
        }

        NavDisplay(
            modifier = modifier,
            backStack = backStack,
            onBack = goBack,
            entryDecorators = entryDecorators,
            // NavDisplay tells a closing screen by comparing the stack with the one before, at every new list
            // of entries: asked again while a screen is still closing, it takes it for one that opens. Which
            // way the stack last went is known here, so the screens never slide the other way.
            transitionSpec = { if (direction.wentBack) closing() else opening() },
            popTransitionSpec = { closing() },
            predictivePopTransitionSpec = { closing() },
            entryProvider = entryProvider,
        )
    }
}

/** Which way the back stack last changed. Touched only on the main thread. */
private class LastChange {
    var wentBack = false
}

/** A screen opens: it comes from the right, over the one that leaves to the left. */
private fun opening(): ContentTransform =
    slideInHorizontally(initialOffsetX = { it }) togetherWith slideOutHorizontally(targetOffsetX = { -it })

/** A screen closes: it leaves to the right, and the one under it comes back from the left. */
private fun closing(): ContentTransform =
    slideInHorizontally(initialOffsetX = { -it }) togetherWith slideOutHorizontally(targetOffsetX = { it })
