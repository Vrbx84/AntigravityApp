package com.agy.core;

import com.agy.runtime.RuntimeManager;

import java.io.File;
import java.io.IOException;

/** Installs (phase 1 + phase 2) then launches the patched core process. */
public final class CoreLauncher {

    private CoreLauncher() {
    }

    public static Process launch(RuntimeManager runtime, File filesDir) throws IOException {
        // Phase 1 only: extract + verify the core (fail-closed, throws on
        // corruption) and return. Never wait on the ~90 MB bionic env here.
        runtime.installCore();
        // Phase 2: env toolchain + bridges on a daemon thread, in parallel
        // with core startup. Best-effort; the core boots without it.
        runtime.installEnvInBackground();
        // Start embedded agy-byom loopback gateway (127.0.0.1:24181) before core
        // boots so custom BYOK providers populate the native model picker.
        // Snapshot the result once so CLI flags and env vars never diverge if the
        // gateway flickers between calls.
        boolean useByom = ByomGatewaySupervisor.ensureStarted(runtime, filesDir);
        ProcessBuilder pb = new ProcessBuilder(runtime.coreCommand(useByom));
        pb.directory(filesDir);
        pb.redirectErrorStream(true);
        runtime.applyEnvironment(pb, useByom);
        return pb.start();
    }
}
