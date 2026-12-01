// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview;

/** Keeps the legacy Java compile-time switches available in Gradle builds. */
final class BuildFlags {
    static final boolean WATER_CONTROL = BuildConfig.WATER_CONTROL;
    static final boolean DEVICE_TESTS = BuildConfig.DEVICE_TESTS;
    static final boolean DIAG_BASIC = true;
    static final boolean DIAGNOSTICS = BuildConfig.DIAGNOSTICS;

    private BuildFlags() { }
}
