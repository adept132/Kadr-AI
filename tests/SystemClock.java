// SPDX-License-Identifier: GPL-3.0-only
package android.os;

// JVM-only replacement for the SDK stub. Never included in the APK.
public final class SystemClock {
    public static long elapsedRealtime() { return System.nanoTime() / 1000000L; }
}
