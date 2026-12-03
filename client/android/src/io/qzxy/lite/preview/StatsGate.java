// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview;

import android.os.SystemClock;

/**
 * 账号页版本号上的隐藏入口：短时间连点五次才放行。
 *
 * <p>汇总页本身还要输入只读令牌才能看到数字，所以即使有人猜到这个手势，也拿不到任何数据。
 * 计数只在内存里，离开应用即失效；两条渲染路径（Compose 与原生 View）共用同一份状态。</p>
 */
final class StatsGate {
    private static final long WINDOW_MS = 1500L;
    private static final int TAPS = 5;
    private static int count;
    private static long last;

    private StatsGate() {}

    static synchronized boolean tap() {
        long now = SystemClock.elapsedRealtime();
        count = now - last > WINDOW_MS ? 1 : count + 1;
        last = now;
        if (count < TAPS) return false;
        count = 0;
        return true;
    }
}
