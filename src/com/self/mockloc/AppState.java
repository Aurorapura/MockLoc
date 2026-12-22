package com.self.mockloc;

/** 极简的前台状态：主界面可见时不必显示悬浮条。 */
public final class AppState {
    public static volatile boolean mainVisible = false;

    private AppState() {
    }
}
