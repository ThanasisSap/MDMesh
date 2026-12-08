package com.mdmesh.dndhelper;

/** A single bounded, cancellable retry cycle; all methods run on the main thread. */
final class RetryCycle {
    interface Environment {
        boolean hasAccess();
        int filter();
        void clear();
        void postDelayed(Runnable task, long delay);
        void cancel(Runnable task);
        void log(String message);
        default void onPolicyEnforced() { }
    }

    static final int ALL = 1;
    static final int PRIORITY = 2;
    static final int NONE = 3;
    static final int ALARMS = 4;
    private static final int MAX_ATTEMPTS = 3;
    private static final long FINAL_CHECK_DELAY_MS = 2000;
    private static final long SAFETY_CHECK_DELAY_MS = 5000;
    private final Environment environment;
    private int attempts;
    private boolean running;
    private boolean monitoring;
    private boolean finalCheckPending;
    private boolean recheckPending;
    private int latestFilter;
    private final Runnable check = this::checkResult;
    private final Runnable finalCheck = this::runFinalCheck;
    private final Runnable safetyCheck = this::runSafetyCheck;

    RetryCycle(Environment environment) { this.environment = environment; }

    void start() {
        if (!monitoring) {
            monitoring = true;
            environment.postDelayed(safetyCheck, SAFETY_CHECK_DELAY_MS);
        }
        observe("Event");
    }

    private void observe(String source) {
        latestFilter = environment.filter();
        if (running || finalCheckPending) {
            recheckPending = true;
            environment.log(source + " filter=" + latestFilter + "; recheck pending");
            return;
        }
        if (!active(latestFilter)) {
            environment.log(source + " filter=" + latestFilter + "; no attempt needed");
            return;
        }
        attempts = 0;
        running = true;
        attempt();
    }

    void stop() {
        monitoring = false;
        environment.cancel(check);
        environment.cancel(finalCheck);
        environment.cancel(safetyCheck);
        if (running) environment.log("Cycle cancelled");
        running = false;
        finalCheckPending = false;
        recheckPending = false;
    }

    private void attempt() {
        int previous = latestFilter = environment.filter();
        if (!active(previous)) {
            finish(previous == ALL ? "DND already off" : "Unknown filter", previous);
            return;
        }
        if (!environment.hasAccess()) {
            finish("Notification Policy Access missing", previous);
            return;
        }
        attempts++;
        try {
            environment.clear();
            environment.log("Attempt " + attempts + "/" + MAX_ATTEMPTS + " previous=" + previous + " request=ALL");
            environment.postDelayed(check, 1000);
        } catch (RuntimeException error) {
            finish("Attempt " + attempts + " failed: " + error, environment.filter());
        }
    }

    private void checkResult() {
        if (!running) return;
        int result = latestFilter = environment.filter();
        environment.log("Attempt " + attempts + " result=" + result);
        if (result == ALL) {
            environment.onPolicyEnforced();
            finish("DND off", result);
        }
        else if (!active(result)) finish("Unknown filter", result);
        else if (attempts >= MAX_ATTEMPTS) finish("Attempts exhausted", result);
        else attempt();
    }

    private void finish(String reason, int filter) {
        running = false;
        latestFilter = filter;
        environment.log(reason + "; attempts=" + attempts + " final=" + filter
                + " pending=" + recheckPending);
        if (monitoring && attempts > 0) {
            finalCheckPending = true;
            environment.postDelayed(finalCheck, FINAL_CHECK_DELAY_MS);
        }
    }

    private void runFinalCheck() {
        if (!monitoring) return;
        finalCheckPending = false;
        environment.log("Final check; pending=" + recheckPending + " last=" + latestFilter);
        recheckPending = false;
        observe("Final check");
    }

    private void runSafetyCheck() {
        if (!monitoring) return;
        observe("Safety check");
        if (monitoring) environment.postDelayed(safetyCheck, SAFETY_CHECK_DELAY_MS);
    }

    private static boolean active(int filter) {
        return filter == PRIORITY || filter == NONE || filter == ALARMS;
    }
}
