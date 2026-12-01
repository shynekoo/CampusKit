// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview;

/** UI state shared with the Compose renderer. Request ownership stays in each Activity. */
abstract class K4Page extends SettingsPage {
    String message = "";
    boolean screenLoading;

    final void publishLoading(boolean value) {
        screenLoading = value;
        refreshCompose();
    }

    final void publishMessage(String value) {
        message = value;
        refreshCompose();
    }
}
