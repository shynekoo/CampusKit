// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview;

import android.os.Bundle;

/** Keeps the existing Page navigation while forwarding Activity events to Compose. */
abstract class SettingsPage extends Page {
    interface Renderer extends ChangelogActivity.Renderer {
        void refresh();
    }

    private Renderer renderer;

    final boolean showCompose(Bundle saved) {
        renderer = BuildFlags.settingsRenderer(this, saved);
        if (renderer == null) return false;
        setContentView(renderer.view());
        renderer.view().requestApplyInsets();
        return true;
    }

    final boolean refreshCompose() {
        if (renderer == null) return false;
        renderer.refresh();
        return true;
    }

    @Override protected void onStart() {
        super.onStart();
        if (renderer != null) renderer.start();
    }

    @Override protected void onResume() {
        super.onResume();
        if (renderer != null) renderer.resume();
    }

    @Override protected void onPause() {
        if (renderer != null) renderer.pause();
        super.onPause();
    }

    @Override protected void onStop() {
        if (renderer != null) renderer.stop();
        super.onStop();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        if (renderer != null) renderer.save(state);
    }

    @Override protected void onDestroy() {
        if (renderer != null) renderer.destroy();
        super.onDestroy();
    }
}
