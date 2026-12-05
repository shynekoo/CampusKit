// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview;

import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Hosts the Compose presentation while the existing Activity owns every operation. */
abstract class K5Page extends SettingsPage {
    private Bundle initialState;
    private boolean installing, mounted;
    private View presentation;
    private String heading = "";
    private Button toolbarRefresh;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        initialState = saved;
    }

    @Override public void setContentView(View view) {
        if (installing) {
            super.setContentView(view);
            return;
        }
        presentation = view;
        if (mounted) {
            refreshCompose();
            return;
        }
        installing = true;
        try {
            mounted = showCompose(initialState);
            if (!mounted) super.setContentView(view);
        } finally {
            installing = false;
            initialState = null;
        }
    }

    final View presentation() { return presentation; }
    final String k5Heading() { return heading; }
    final void k5Heading(String value) { heading = value; }
    final Button k5ToolbarRefresh() { return toolbarRefresh; }
    final void k5ToolbarRefresh(Button control) { toolbarRefresh = control; }

    final TextView k5Text() {
        return new TextView(this) {
            @Override protected void onTextChanged(CharSequence text, int start, int before, int count) {
                super.onTextChanged(text, start, before, count);
                refreshCompose();
            }

            @Override public void setVisibility(int value) {
                if (getVisibility() == value) return;
                super.setVisibility(value);
                refreshCompose();
            }
        };
    }

    final Button k5Button() {
        return new Button(this) {
            @Override protected void onTextChanged(CharSequence text, int start, int before, int count) {
                super.onTextChanged(text, start, before, count);
                refreshCompose();
            }

            @Override public void setEnabled(boolean value) {
                if (isEnabled() == value) return;
                super.setEnabled(value);
                refreshCompose();
            }

            @Override public void setVisibility(int value) {
                if (getVisibility() == value) return;
                super.setVisibility(value);
                refreshCompose();
            }
        };
    }

    final LinearLayout k5Section() {
        return new LinearLayout(this) {
            @Override public void setVisibility(int value) {
                if (getVisibility() == value) return;
                super.setVisibility(value);
                refreshCompose();
            }
        };
    }
}
