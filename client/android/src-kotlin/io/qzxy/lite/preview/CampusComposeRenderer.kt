// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview

import android.os.Build
import android.os.Bundle
import android.view.View
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/** Supplies Compose's owners without changing the legacy Page or taking over its back callback. */
internal class CampusComposeRenderer(
    activity: Page,
    saved: Bundle?,
    viewId: Int,
    private val stateKey: String,
    content: @Composable (Int) -> Unit,
) : SettingsPage.Renderer, SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val state = SavedStateRegistryController.create(this)
    private val view = ComposeView(activity)
    private var revision by mutableIntStateOf(0)

    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = state.savedStateRegistry

    init {
        state.performAttach()
        state.performRestore(saved?.getBundle(stateKey))
        registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        if (Build.VERSION.SDK_INT >= 30) activity.window.setDecorFitsSystemWindows(false)
        view.id = viewId
        // Page may insert a CardLayer between the ComposeView and the window recomposer.
        activity.window.decorView.setViewTreeLifecycleOwner(this)
        activity.window.decorView.setViewTreeSavedStateRegistryOwner(this)
        view.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        val source = CampusAnchor.take(activity).takeIf { saved == null }
        view.setContent { CampusContainer(source) { content(revision) } }
    }

    override fun refresh() { revision++ }

    override fun view(): View = view
    override fun start() = registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
    override fun resume() = registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    override fun pause() = registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
    override fun stop() = registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
    override fun destroy() = registry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)

    override fun save(state: Bundle) {
        val contents = Bundle()
        this.state.performSave(contents)
        state.putBundle(stateKey, contents)
    }

}
