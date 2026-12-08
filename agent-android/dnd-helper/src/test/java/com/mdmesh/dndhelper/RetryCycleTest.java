package com.mdmesh.dndhelper;

import static org.junit.Assert.*;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.Test;

public class RetryCycleTest {
    private static final class Fake implements RetryCycle.Environment {
        int state = RetryCycle.PRIORITY;
        int calls;
        int enforced;
        boolean access = true;
        long now;
        final Map<Runnable, Long> tasks = new LinkedHashMap<>();
        String lastLog;
        @Override public boolean hasAccess() { return access; }
        @Override public int filter() { return state; }
        @Override public void clear() { calls++; }
        @Override public void postDelayed(Runnable task, long delay) { tasks.put(task, now + delay); }
        @Override public void cancel(Runnable task) { tasks.remove(task); }
        @Override public void log(String message) { lastLog = message; }
        @Override public void onPolicyEnforced() { enforced++; }
        void advance(long millis) {
            long end = now + millis;
            while (true) {
                Runnable next = null;
                long due = Long.MAX_VALUE;
                for (Map.Entry<Runnable, Long> entry : tasks.entrySet()) {
                    if (entry.getValue() < due) { next = entry.getKey(); due = entry.getValue(); }
                }
                if (next == null || due > end) break;
                now = due;
                tasks.remove(next);
                next.run();
            }
            now = end;
        }
    }

    @Test public void successFirstAttemptDoesNotCallAgainWhileOff() {
        Fake f = new Fake(); RetryCycle c = new RetryCycle(f);
        c.start(); f.state = RetryCycle.ALL; f.advance(15000);
        assertEquals(1, f.calls);
    }
    @Test public void policyActionIsReportedOnlyAfterTheFilterIsConfirmedOff() {
        Fake f = new Fake(); RetryCycle c = new RetryCycle(f);
        c.start(); assertEquals(0, f.enforced);
        f.state = RetryCycle.ALL; f.advance(1000);
        assertEquals(1, f.enforced);
        c.start(); f.advance(10000);
        assertEquals(1, f.enforced);
    }
    @Test public void successAfterRetry() {
        Fake f = new Fake(); RetryCycle c = new RetryCycle(f);
        c.start(); f.advance(1000); f.state = RetryCycle.ALL; f.advance(10000);
        assertEquals(2, f.calls);
    }
    @Test public void exhaustedCycleWaitsForFinalCheckBeforeAnotherCycle() {
        Fake f = new Fake(); RetryCycle c = new RetryCycle(f);
        c.start(); f.advance(3000);
        assertEquals(3, f.calls); assertTrue(f.lastLog.contains("exhausted"));
        c.start(); f.advance(1999); assertEquals(3, f.calls);
        f.advance(1); assertEquals(4, f.calls);
    }
    @Test public void rapidChangesAreRecheckedAfterSuccessfulCycle() {
        Fake f = new Fake(); RetryCycle c = new RetryCycle(f);
        c.start(); f.state = RetryCycle.ALL; c.start();
        f.advance(1000); f.state = RetryCycle.PRIORITY; c.start();
        assertEquals(1, f.calls); f.advance(1999); assertEquals(1, f.calls);
        f.advance(1); assertEquals(2, f.calls);
    }
    @Test public void periodicCheckFindsMissedBroadcast() {
        Fake f = new Fake(); f.state = RetryCycle.ALL; RetryCycle c = new RetryCycle(f);
        c.start(); f.state = RetryCycle.PRIORITY; f.advance(4999); assertEquals(0, f.calls);
        f.advance(1); assertEquals(1, f.calls);
    }
    @Test public void duplicateEventsDoNotStartParallelCycles() {
        Fake f = new Fake(); RetryCycle c = new RetryCycle(f);
        c.start(); c.start(); c.start();
        assertEquals(1, f.calls); f.advance(1000); assertEquals(2, f.calls);
    }
    @Test public void permissionLossStopsRetryAndPeriodicChecksDoNotCall() {
        Fake f = new Fake(); RetryCycle c = new RetryCycle(f);
        c.start(); f.access = false; f.advance(15000);
        assertEquals(1, f.calls); assertTrue(f.lastLog.contains("missing"));
    }
    @Test public void stopCancelsEveryCallback() {
        Fake f = new Fake(); RetryCycle c = new RetryCycle(f);
        c.start(); f.state = RetryCycle.ALL; f.advance(1000);
        assertEquals(2, f.tasks.size()); c.stop(); assertTrue(f.tasks.isEmpty());
        f.state = RetryCycle.PRIORITY; f.advance(20000); assertEquals(1, f.calls);
    }
    @Test public void unknownAndAlreadyOffDoNotRequest() {
        Fake f = new Fake(); RetryCycle c = new RetryCycle(f);
        f.state = 0; c.start(); f.state = RetryCycle.ALL; c.start(); f.advance(10000);
        assertEquals(0, f.calls);
    }
}
