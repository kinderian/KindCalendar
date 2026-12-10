package com.kinderian;

import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.c.function.CEntryPoint;

// for macOS launcher
public class NativeEntry {
    @CEntryPoint(name = "kindcalendar_main")
    public static void run(IsolateThread thread) {
        Main.main(new String[0]);
    }
}