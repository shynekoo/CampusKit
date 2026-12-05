// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;

/**
 * 使用统计汇总页：只读取云端的汇总数字，不做任何采样或上报。
 *
 * <p>没有可见入口——账号页版本号连点五次才打开（{@link StatsGate}）。页面本身还要求一个
 * 只读令牌，令牌由使用者在本机填写，存在应用私有偏好里：换版本覆盖安装不会丢，也不会写进
 * 安装包。没有令牌时页面只有一个输入框，看不到任何数字。</p>
 */
public final class StatisticsActivity extends SettingsPage {
    private static final String PREFS = "stats-read";
    private static final String TOKEN = "token";

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        if (showCompose(saved)) return;
        LegalView.Screen screen = LegalView.screen(this, "使用统计", "本机只读");
        LegalView.section(this, screen.content,
            new String[] {"", "当前设备未启用 Compose 渲染，统计页不可用。"});
        setContentView(screen.root);
        screen.root.requestApplyInsets();
    }

    /** 空字符串表示还没填过令牌；页面据此决定是否显示输入框。 */
    String storedToken() {
        return prefs().getString(TOKEN, "");
    }

    void saveToken(String token) {
        prefs().edit().putString(TOKEN, token.trim()).apply();
    }

    void clearToken() {
        prefs().edit().remove(TOKEN).apply();
    }

    private SharedPreferences prefs() {
        return getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
