// SPDX-License-Identifier: LicenseRef-UAVF-1.0
package com.example.winavf;

import android.content.Context;
import android.os.ParcelFileDescriptor;
import android.util.Log;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** Owns an experimental first boot independently of the Activity and its Surface. */
final class WindowsSetupRuntime {
    private static final String TAG = "UAVF-Windows-Setup";
    private static final String WRAPPER = "u-boot-wrapper-v24.Image";
    private static final String WRAPPER_SHA =
            "93EDA7C4BD54C33F85ADA6F05158C74EC6F5C3232F5CBA73846E5B442895F234";
    // Raw AVF DeathReason values verified against guest shutdown and reboot on Tab S11.
    private static final int AVF_REBOOT = 5;
    private static final int AVF_SHUTDOWN = 3;
    private static final String PROBE_VM = "uavf-windows-read-only-probe";
    private static final int PROBE_SERIAL_LIMIT = 1024 * 1024;
    private static final String POST_INSTALL_STARTS = "post_install_starts";

    enum Phase { VERIFYING, BOOTING, WAITING_DISPLAY, DISPLAYING, DISPLAY_UNAVAILABLE, STOPPING, STOPPED, FAILED }
    enum Boot { PREVIEW, READ_ONLY_SETUP, INSTALL, INSTALLED }

    enum BootMode { DEFAULT, V24, P5 }

    static BootMode bootMode(Context context) {
        String value = context.getSharedPreferences("windows_boot", Context.MODE_PRIVATE)
                .getString("mode", BootMode.DEFAULT.name());
        try {
            return BootMode.valueOf(value);
        } catch (IllegalArgumentException invalid) {
            return BootMode.DEFAULT;
        }
    }

    static void setBootMode(Context context, BootMode mode) {
        context.getSharedPreferences("windows_boot", Context.MODE_PRIVATE)
                .edit().putString("mode", mode.name()).apply();
    }

    private final Context context;
    private final Boot boot;
    private final boolean postInstallStart;
    private volatile Phase phase = Phase.VERIFYING;
    private volatile String error = "";
    private boolean stopRequested;
    private boolean started;
    private boolean exited;
    private boolean displayed;
    private boolean stateQueryFailed;
    private volatile boolean continueInstalled;
    private volatile boolean restarting;
    private boolean restartAfterStop;
    private final boolean rebootSuccessor;
    private volatile int deathReason = -1;
    private boolean observingDeath;
    private int deadPolls;
    private WindowsAvfOwner avf;
    private WindowsKdUart transport;
    private Object vm;
    private volatile Object retainedAfterStopFailure;

    WindowsSetupRuntime(Context context, Boot boot) {
        this(context, boot, false);
    }

    WindowsSetupRuntime(Context context, Boot boot, boolean rebootSuccessor) {
        this.context = context.getApplicationContext();
        this.boot = boot;
        this.rebootSuccessor = rebootSuccessor;
        this.postInstallStart = boot == Boot.INSTALLED && startupPreferences().getInt(POST_INSTALL_STARTS, 0) > 0;
    }

    static boolean available(Context context) {
        return WindowsSetupDisk.available()
                && WindowsSetupDisk.installToolsAvailable(context)
                && WindowsKdUart.available(new File(context.getApplicationInfo().nativeLibraryDir));
    }

    Phase phase() { return phase; }
    String error() { return error; }
    boolean active() { return phase != Phase.STOPPED && phase != Phase.FAILED; }
    boolean continueInstalled() { return continueInstalled; }
    boolean restarting() { return restarting; }
    boolean rebootSuccessor() { return rebootSuccessor; }
    boolean installing() { return boot == Boot.INSTALL; }
    boolean setupEnvironment() { return boot != Boot.INSTALLED; }
    boolean postInstallStart() { return postInstallStart; }
    boolean hasRetainedVm() { return retainedAfterStopFailure != null; }

    private android.content.SharedPreferences startupPreferences() {
        return context.getSharedPreferences("windows_startup", Context.MODE_PRIVATE);
    }

    synchronized void start(Runnable ended) {
        if (started) return;
        started = true;
        new Thread(() -> {
            run();
            ended.run();
        }, "U-AVF-Windows-Setup-owner").start();
    }

    private void run() {
        ScheduledExecutorService watchdog = Executors.newSingleThreadScheduledExecutor(
                task -> new Thread(task, "U-AVF-Windows-Setup-monitor"));
        try {
            File disk = WindowsSetupDisk.workspace(context).toFile();
            if (!Files.isRegularFile(disk.toPath(), LinkOption.NOFOLLOW_LINKS)) {
                throw new IOException("Prepared Windows Setup disk is missing");
            }
            if (boot == Boot.INSTALLED) {
                WindowsSetupDisk.verifyInstalledBcd(disk.toPath(), WindowsSetupLayout.inspect(disk.toPath()));
            } else {
                WindowsSetupDisk.verifyFreshGpt(disk.toPath());
            }
            var profile = WindowsSetupDisk.verifyBootFiles(context, disk.toPath());
            boolean guided = boot != Boot.INSTALLED && profile.guided();
            if (boot != Boot.INSTALLED) WindowsSetupDisk.verifyInstallTools(context, disk.toPath(), false);
            if (profile.matchHostCpus() && Runtime.getRuntime().availableProcessors() != 8)
                throw new IOException("The verified Windows SMP profile requires eight host CPUs");
            long available = context.getFilesDir().getUsableSpace();
            if (available <= WindowsSetupDisk.RESERVE_BYTES) {
                throw new IOException("Windows Setup is at the storage reserve");
            }
            if (boot == Boot.INSTALL && (!guided || available < WindowsSetupDisk.requiredInstallFreeBytes())) {
                throw new IOException("Automatic Windows Setup requires the guided WinPE and at least "
                        + (WindowsSetupDisk.requiredInstallFreeBytes() / (1024L * 1024 * 1024))
                        + " GiB free after preparation");
            }
            File directory = new File(context.getFilesDir(), "windows-setup-runtime");
            if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException("Cannot create Windows runtime");
            boolean preview = boot == Boot.PREVIEW;
            BootMode mode = boot == Boot.INSTALLED ? bootMode(context) : BootMode.DEFAULT;
            boolean useP5 = switch (mode) {
                case DEFAULT -> boot != Boot.INSTALLED;
                case V24 -> false;
                case P5 -> true;
            };
            File wrapper = verifiedWrapper(directory, useP5);
            Log.i(TAG, "Windows boot=" + boot + " mode=" + mode + " wrapper=" + wrapper.getName());
            if (boot == Boot.READ_ONLY_SETUP) {
                if (guided) WindowsSetupDisk.requireUnapprovedSetup(disk.toPath());
                runReadOnlyProbe(wrapper, disk, profile.matchHostCpus());
                return;
            }
            File nativeDir = new File(context.getApplicationInfo().nativeLibraryDir);
            avf = new WindowsAvfOwner(WindowsAvfOwner.rawConfig(context, wrapper, disk,
                    4L * 1024 * 1024 * 1024, profile.matchHostCpus(), preview));
            try (var uart = new WindowsKdUart(nativeDir, directory)) {
                synchronized (this) {
                    if (stopRequested) return;
                    if (guided) {
                        if (preview) {
                            WindowsSetupDisk.requireUnapprovedSetup(disk.toPath());
                        } else {
                            WindowsSetupDisk.setInstallApproval(disk.toPath(), false);
                            if (boot == Boot.INSTALL) WindowsSetupDisk.setInstallApproval(disk.toPath(), true);
                        }
                    }
                    transport = uart;
                    vm = uart.createVm(avf);
                    try {
                        avf.observeDeath(vm, reason -> {
                            deathReason = reason;
                            Log.i(TAG, "Windows AVF death reason=" + reason);
                        });
                        observingDeath = true;
                        Log.i(TAG, "Windows AVF death callback registered");
                    } catch (ReflectiveOperationException | RuntimeException | LinkageError absent) {
                        Log.w(TAG, "Windows AVF death callback unavailable", absent);
                    }
                    avf.start(vm);
                    phase = Phase.BOOTING;
                }
                watchdog.scheduleWithFixedDelay(this::checkGuest, 1, 1, TimeUnit.SECONDS);
                watchdog.schedule(this::checkBootDeadline,
                        postInstallStart ? 600_000 : WindowsKdUart.BOOT_TIMEOUT_MS, TimeUnit.MILLISECONDS);
                uart.serve(() -> {
                    synchronized (this) {
                        if (!stopRequested && error.isEmpty()) phase = Phase.WAITING_DISPLAY;
                    }
                }, profile.matchHostCpus());
                synchronized (this) {
                    if (!stopRequested && !exited && error.isEmpty()) throw new IOException("Windows Setup UART ended");
                }
            }
        } catch (Exception | LinkageError failure) {
            boolean unexpected;
            synchronized (this) {
                unexpected = !stopRequested && !exited && error.isEmpty();
                if (unexpected) error = rootMessage(failure);
            }
            if (unexpected) Log.w(TAG, "Windows Setup owner exited", failure);
        } finally {
            watchdog.shutdownNow();
            Object stoppingVm;
            boolean auditInstalled;
            synchronized (this) {
                stoppingVm = exited ? null : vm;
                auditInstalled = (boot == Boot.INSTALL || restarting) && exited && !stopRequested && error.isEmpty();
                vm = null;
                transport = null;
                phase = Phase.STOPPING;
            }
            if (stoppingVm != null) {
                try { avf.stop(stoppingVm); }
                catch (Exception failure) {
                    if (error.isEmpty()) error = rootMessage(failure);
                    Log.w(TAG, "Windows Setup VM stop failed", failure);
                    synchronized (this) { retainedAfterStopFailure = stoppingVm; }
                }
            }
            boolean installedVerified = false;
            if (auditInstalled) {
                try {
                    var disk = WindowsSetupDisk.workspace(context);
                    WindowsSetupDisk.verifyInstalledBcd(disk, WindowsSetupLayout.inspect(disk));
                    if (boot == Boot.INSTALL) startupPreferences().edit().putInt(POST_INSTALL_STARTS, 2).apply();
                    installedVerified = true;
                    Log.i(TAG, "Windows installed boot verified after " + (restarting ? "reboot" : "installation"));
                } catch (IOException | LinkageError failure) {
                    synchronized (this) {
                        if (!stopRequested) error = rootMessage(failure);
                    }
                    Log.w(TAG, "Windows Setup exited without a verified installed boot", failure);
                }
            }
            synchronized (this) {
                if (restartAfterStop && retainedAfterStopFailure == null && error.isEmpty()) {
                    restarting = true;
                    continueInstalled = true;
                } else {
                    continueInstalled = installedVerified && !stopRequested;
                }
                phase = error.isEmpty() ? Phase.STOPPED : Phase.FAILED;
            }
        }
    }

    private void runReadOnlyProbe(File wrapper, File disk, boolean matchHostCpus) throws Exception {
        File directory = context.getExternalFilesDir(null);
        if (directory == null) throw new IOException("Windows probe report directory is unavailable");
        File report = new File(directory, "windows-read-only-probe.log");
        try (var log = new java.io.PrintStream(report, java.nio.charset.StandardCharsets.UTF_8)) {
            Object probe = null;
            try {
                reportFrameworkInterfaces(log);
                log.println("WRAPPER=" + wrapper.getName());
                log.println("CONFIGURATION_BEGIN");
                Object config = WindowsAvfOwner.configuration(context, wrapper, disk,
                        4L * 1024 * 1024 * 1024, matchHostCpus, true, true);
                synchronized (this) {
                    if (stopRequested) return;
                }
                log.println("CREATE_BEGIN");
                probe = AvfGuest.replaceStopped(context, PROBE_VM, config);
                log.println("VM_CREATED");
                try {
                    AvfGuest.observe(probe, Runnable::run,
                            reason -> Log.i(TAG, "Read-only probe stopped: " + reason),
                            detail -> Log.w(TAG, "Read-only probe callback error: " + detail));
                    log.println("CALLBACK_REGISTERED");
                } catch (Exception | LinkageError unavailable) {
                    log.println("CALLBACK_UNAVAILABLE");
                    unavailable.printStackTrace(log);
                }
                try (var console = AvfGuest.consoleOutput(probe)) {
                    log.println("RUN_BEGIN");
                    AvfGuest.run(probe);
                    synchronized (this) {
                        if (!stopRequested) phase = Phase.BOOTING;
                    }
                    log.println("VM_RUNNING");
                    try (var serialInput = openProbeConsoleInput(probe, log)) {
                        captureProbeSerial(probe, console, log);
                    }
                }
            } catch (Exception | LinkageError failure) {
                failure.printStackTrace(log);
                throw failure;
            } finally {
                if (probe != null) {
                    try {
                        if ("RUNNING".equals(AvfGuest.state(probe))) AvfGuest.stop(probe);
                        AvfGuest.removeStopped(context, PROBE_VM);
                        log.println("VM_CLEANED_UP");
                    } catch (Exception cleanup) {
                        retainedAfterStopFailure = probe;
                        cleanup.printStackTrace(log);
                        throw cleanup;
                    }
                }
            }
        }
    }

    private static void reportFrameworkInterfaces(java.io.PrintStream log) {
        String api = "android.system.virtualmachine.";
        reportInterface(log, api + "VirtualMachineManager", "create", String.class,
                api + "VirtualMachineConfig");
        reportInterface(log, api + "VirtualMachine", "run");
        reportInterface(log, api + "VirtualMachine", "stop");
        reportInterface(log, api + "VirtualMachine", "getStatus");
        reportInterface(log, api + "VirtualMachine", "getConsoleOutput");
        reportInterface(log, api + "VirtualMachine", "getConsoleInput");
        reportInterface(log, api + "VirtualMachine", "connectVsock", long.class);
        reportInterface(log, api + "VirtualMachine", "setCallback",
                java.util.concurrent.Executor.class, api + "VirtualMachineCallback");
        String config = api + "VirtualMachineConfig$Builder";
        String image = api + "VirtualMachineCustomImageConfig";
        reportInterface(log, config, "setCustomImageConfig", image);
        reportInterface(log, config, "setConsoleInputDevice", String.class);
        reportInterface(log, config, "setVmOutputCaptured", boolean.class);
        reportInterface(log, config, "setProtectedVm", boolean.class);
        reportInterface(log, config, "setMemoryBytes", long.class);
        reportInterface(log, config, "setCpuTopology", int.class);
        reportInterface(log, config, "build");
        reportInterface(log, image + "$Builder", "setName", String.class);
        reportInterface(log, image + "$Builder", "setOsName", String.class);
        reportInterface(log, image + "$Builder", "setKernelPath", String.class);
        reportInterface(log, image + "$Builder", "useNetwork", boolean.class);
        reportInterface(log, image + "$Builder", "useAutoMemoryBalloon", boolean.class);
        reportInterface(log, image + "$Builder", "addDisk", image + "$Disk");
        reportInterface(log, image + "$Builder", "build");
        reportInterface(log, image + "$Disk", "RODisk", String.class);
    }

    private static void reportInterface(java.io.PrintStream log, String owner, String method,
                                        Object... parameterTypes) {
        try {
            Class<?>[] signature = new Class<?>[parameterTypes.length];
            for (int i = 0; i < signature.length; i++) {
                Object type = parameterTypes[i];
                signature[i] = type instanceof Class<?> known ? known : Class.forName((String) type);
            }
            Class.forName(owner).getMethod(method, signature);
            log.println("LOOKUP_OK " + owner + "." + method);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            log.println("LOOKUP_UNAVAILABLE " + owner + "." + method + " " + failure);
        }
    }

    private static java.io.OutputStream openProbeConsoleInput(Object probe, java.io.PrintStream log) {
        try {
            var serialInput = (java.io.OutputStream) probe.getClass()
                    .getMethod("getConsoleInput").invoke(probe);
            log.println("CONSOLE_INPUT_STREAM_AVAILABLE=" + (serialInput != null));
            return serialInput;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            log.println("CONSOLE_INPUT_UNAVAILABLE");
            unavailable.printStackTrace(log);
            return null;
        }
    }

    private void captureProbeSerial(Object probe, java.io.InputStream console,
                                    java.io.PrintStream log) throws Exception {
        long deadline = android.os.SystemClock.elapsedRealtime() + 95_000;
        byte[] buffer = new byte[4096];
        int recorded = 0;
        while (android.os.SystemClock.elapsedRealtime() < deadline) {
            synchronized (this) {
                if (stopRequested) break;
            }
            int available = console.available();
            if (available > 0) {
                int count = console.read(buffer, 0, Math.min(available, buffer.length));
                if (count < 0) break;
                int kept = Math.min(count, PROBE_SERIAL_LIMIT - recorded);
                if (kept > 0) log.write(buffer, 0, kept);
                recorded += kept;
            } else {
                if (!"RUNNING".equals(AvfGuest.state(probe))) break;
                Thread.sleep(100);
            }
        }
        log.println("\nSERIAL_BYTES_RECORDED=" + recorded);
    }

    private void checkBootDeadline() {
        if (phase == Phase.BOOTING) fail("Windows Setup did not reach the kernel within the boot deadline");
    }

    private void checkGuest() {
        Object current;
        synchronized (this) {
            if (!active() || stopRequested || exited || vm == null) return;
            current = vm;
        }
        try {
            if (avf.hasExited(current)) {
                synchronized (this) {
                    if (vm != current || stopRequested) return;
                    if (observingDeath && deathReason < 0 && deadPolls++ == 0) return;
                    exited = true;
                    restarting = boot == Boot.INSTALLED && deathReason == AVF_REBOOT
                            && (!rebootSuccessor || displayed);
                    if (!restarting && !displayed && boot != Boot.INSTALL && error.isEmpty())
                        error = "AVF exited before the first Windows frame";
                    else if (!restarting && displayed && boot == Boot.INSTALLED && error.isEmpty()
                            && deathReason >= 0 && deathReason != AVF_SHUTDOWN)
                        error = "Windows VM ended unexpectedly (AVF reason " + deathReason + ")";
                    phase = Phase.STOPPING;
                    if (transport != null) transport.close();
                }
                Log.i(TAG, "Windows AVF reached DEAD");
                return;
            }
            stateQueryFailed = false;
        } catch (ReflectiveOperationException failure) {
            if (!stateQueryFailed) Log.w(TAG, "Cannot verify Windows AVF state", failure);
            stateQueryFailed = true;
        }
        if (context.getFilesDir().getUsableSpace() < WindowsSetupDisk.RESERVE_BYTES) {
            fail("Windows Setup stopped at the storage reserve");
        }
    }

    private synchronized void fail(String detail) {
        if (stopRequested || !active()) return;
        error = detail;
        phase = Phase.STOPPING;
        if (transport != null) transport.close();
    }

    synchronized boolean displayReady() {
        if (phase != Phase.WAITING_DISPLAY && phase != Phase.DISPLAYING) return false;
        if (!displayed && postInstallStart) {
            var preferences = startupPreferences();
            int remaining = preferences.getInt(POST_INSTALL_STARTS, 0);
            if (remaining > 0) preferences.edit().putInt(POST_INSTALL_STARTS, remaining - 1).apply();
        }
        displayed = true;
        phase = Phase.DISPLAYING;
        return true;
    }

    synchronized void displayFailed() {
        if (phase == Phase.WAITING_DISPLAY || phase == Phase.DISPLAYING) phase = Phase.DISPLAY_UNAVAILABLE;
    }

    synchronized boolean retryDisplay() {
        if (phase != Phase.DISPLAY_UNAVAILABLE) return false;
        phase = Phase.WAITING_DISPLAY;
        return true;
    }

    synchronized void stop() {
        restartAfterStop = false;
        requestStop();
    }

    synchronized void restartInstalled() {
        if (boot != Boot.INSTALLED || phase != Phase.DISPLAYING) return;
        restartAfterStop = true;
        requestStop();
    }

    private void requestStop() {
        stopRequested = true;
        continueInstalled = false;
        if (retainedAfterStopFailure != null) {
            try {
                if (boot == Boot.READ_ONLY_SETUP) {
                    if ("RUNNING".equals(AvfGuest.state(retainedAfterStopFailure))) {
                        AvfGuest.stop(retainedAfterStopFailure);
                    }
                    AvfGuest.removeStopped(context, PROBE_VM);
                } else if (!avf.hasExited(retainedAfterStopFailure)) {
                    avf.stop(retainedAfterStopFailure);
                }
                retainedAfterStopFailure = null;
                phase = Phase.STOPPED;
            } catch (Exception failure) {
                Log.w(TAG, "Windows VM stop retry failed", failure);
            }
            return;
        }
        if (!active()) return;
        phase = Phase.STOPPING;
        if (transport != null) transport.close();
    }

    /** Adapter for the existing H.264 receiver's app-owned AVF connection. */
    public ParcelFileDescriptor connectVsock(long port) throws IOException, ReflectiveOperationException {
        Object current;
        synchronized (this) {
            if (port != 4055 || (phase != Phase.WAITING_DISPLAY && phase != Phase.DISPLAYING) || vm == null) {
                throw new IOException("Windows Setup display socket is unavailable");
            }
            current = vm;
        }
        return avf.connectVsock(current, (int) port);
    }

    private File verifiedWrapper(File directory, boolean pciProbe) throws Exception {
        String asset = pciProbe ? "u-boot-wrapper-v24-p5-probe.Image" : WRAPPER;
        int expectedSize = pciProbe ? 1445264 : 1430912;
        String expectedHash = pciProbe
                ? "866D9E0CEF414FFB7C46C029C2C6660EC141F4F6F0960957D472D74258145E5B"
                : WRAPPER_SHA;
        byte[] bytes;
        try (var input = context.getAssets().open(asset)) {
            bytes = input.readNBytes(expectedSize + 1);
        }
        if (bytes.length != expectedSize || !expectedHash.equals(HexFormat.of().withUpperCase()
                .formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)))) {
            throw new IOException("Unexpected Windows Setup wrapper identity");
        }
        File file = new File(directory, asset);
        Files.write(file.toPath(), bytes, StandardOpenOption.CREATE,
                StandardOpenOption.TRUNCATE_EXISTING, LinkOption.NOFOLLOW_LINKS);
        return file;
    }

    private static String rootMessage(Throwable cause) {
        while (cause.getCause() != null && cause.getCause() != cause) cause = cause.getCause();
        return cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage();
    }
}
