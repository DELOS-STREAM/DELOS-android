package com.limelight.binding.video;

import org.junit.Test;

import static org.junit.Assert.*;

public class RefreshReleaseTest {
    private static final long MS = 1_000_000L;

    private static RefreshRelease grid(long presentNs, long deadlineNs, long periodNs) {
        RefreshRelease release = new RefreshRelease();
        release.publish(presentNs, deadlineNs, periodNs);
        return release;
    }

    private static RefreshRelease.Decision decide(RefreshRelease release, long nowNs, RefreshRelease.Policy policy, long minIntervalNs) {
        RefreshRelease.Decision out = new RefreshRelease.Decision();
        release.decide(nowNs, policy, minIntervalNs, out);
        return out;
    }

    @Test public void withoutARefreshGridBalancedShowsAtOnceAndTheInOrderModesKeepTimestampZero() {
        RefreshRelease release = new RefreshRelease();
        RefreshRelease.Decision balanced = decide(release, 50 * MS, RefreshRelease.Policy.NEWEST, 13 * MS);
        assertEquals(50 * MS, balanced.timestampNs);
        assertEquals(0, balanced.targetNs);
        assertEquals(0, decide(release, 51 * MS, RefreshRelease.Policy.IN_ORDER, 0).timestampNs);
    }

    @Test public void balancedAimsAFrameAtTheFirstRefreshItCanStillMake() {
        RefreshRelease release = grid(100 * MS, 96 * MS, 16 * MS);
        RefreshRelease.Decision first = decide(release, 90 * MS, RefreshRelease.Policy.NEWEST, 13 * MS);
        assertEquals(100 * MS, first.targetNs);
        // Half a refresh before it: not the refresh before, not the one after
        assertEquals(92 * MS, first.timestampNs);
        assertFalse(first.replaces);
        // Past that refresh's deadline: the next one
        RefreshRelease.Decision late = decide(release, 97 * MS, RefreshRelease.Policy.NEWEST, 13 * MS);
        assertEquals(116 * MS, late.targetNs);
        assertFalse(late.replaces);
    }

    @Test public void aNewerBalancedFrameTakesTheRefreshOfTheOneStillWaiting() {
        RefreshRelease release = grid(100 * MS, 96 * MS, 16 * MS);
        decide(release, 90 * MS, RefreshRelease.Policy.NEWEST, 13 * MS);
        RefreshRelease.Decision newer = decide(release, 95 * MS, RefreshRelease.Policy.NEWEST, 13 * MS);
        // Same refresh, same timestamp: the display shows only the newer one, no frame queues behind another
        assertEquals(100 * MS, newer.targetNs);
        assertEquals(92 * MS, newer.timestampNs);
        assertTrue(newer.replaces);
    }

    @Test public void balancedKeepsAnEvenCadenceForSixtyFramesOnAHundredTwentyHertzDisplay() {
        RefreshRelease release = grid(100 * MS, 98 * MS, 8 * MS);
        long minInterval = 800_000_000L / 60;
        assertEquals(100 * MS, decide(release, 97 * MS, RefreshRelease.Policy.NEWEST, minInterval).targetNs);
        // An early frame would land on the very next refresh: it waits in the display for the one after, not in the app
        RefreshRelease.Decision early = decide(release, 99 * MS, RefreshRelease.Policy.NEWEST, minInterval);
        assertEquals(116 * MS, early.targetNs);
        assertEquals(112 * MS, early.timestampNs);
        assertFalse(early.replaces);
        // A frame newer still, before that refresh's deadline, takes its place
        RefreshRelease.Decision newer = decide(release, 101 * MS, RefreshRelease.Policy.NEWEST, minInterval);
        assertEquals(116 * MS, newer.targetNs);
        assertTrue(newer.replaces);
    }

    @Test public void aResetForgetsTheWaitingFrame() {
        RefreshRelease release = grid(100 * MS, 96 * MS, 16 * MS);
        decide(release, 90 * MS, RefreshRelease.Policy.NEWEST, 13 * MS);
        release.reset();
        assertFalse(decide(release, 91 * MS, RefreshRelease.Policy.NEWEST, 13 * MS).replaces);
    }

    @Test public void theInOrderModesShowEveryFrameInTurnWithTimestampZero() {
        RefreshRelease release = grid(100 * MS, 96 * MS, 16 * MS);
        RefreshRelease.Decision first = decide(release, 90 * MS, RefreshRelease.Policy.IN_ORDER, 0);
        RefreshRelease.Decision second = decide(release, 91 * MS, RefreshRelease.Policy.IN_ORDER, 0);
        assertEquals(0, first.timestampNs);
        assertEquals(0, second.timestampNs);
        assertEquals(100 * MS, first.targetNs);
        assertEquals(116 * MS, second.targetNs);
        assertEquals(0, first.backlog);
        assertEquals(1, second.backlog);
        assertFalse(second.replaces);
    }

    @Test public void aBacklogThatPersistsHalfASecondIsCutByOneFrame() {
        RefreshRelease release = grid(100 * MS, 96 * MS, 16 * MS);
        decide(release, 90 * MS, RefreshRelease.Policy.IN_ORDER, 0);
        // From here every frame waits behind the one before it
        long now = 91 * MS;
        RefreshRelease.Decision decision = decide(release, now, RefreshRelease.Policy.IN_ORDER, 0);
        int frames = 0;
        while (!decision.replaces) {
            assertEquals(1, decision.backlog);
            assertEquals(0, decision.timestampNs);
            now += 16 * MS;
            decision = decide(release, now, RefreshRelease.Policy.IN_ORDER, 0);
            frames++;
        }
        assertTrue(now - 91 * MS >= RefreshRelease.BACKLOG_TRIM_NS);
        assertTrue(frames < 40);
        // Due at once: the display drops the frame queued before it, which takes that frame's refresh
        assertEquals(now, decision.timestampNs);
        long trimmedTarget = decision.targetNs;
        RefreshRelease.Decision after = decide(release, now + 16 * MS, RefreshRelease.Policy.IN_ORDER, 0);
        assertEquals(0, after.backlog);
        assertEquals(trimmedTarget + 16 * MS, after.targetNs);
    }

    @Test public void aBacklogThatClearsInTimeDropsNothing() {
        RefreshRelease release = grid(100 * MS, 96 * MS, 16 * MS);
        decide(release, 90 * MS, RefreshRelease.Policy.IN_ORDER, 0);
        long now = 91 * MS;
        for (int i = 0; i < 25; i++, now += 16 * MS) {
            assertFalse(decide(release, now, RefreshRelease.Policy.IN_ORDER, 0).replaces);
        }
        // A gap lets the queue run empty; the next backlog starts its half second anew
        now += 100 * MS;
        assertEquals(0, decide(release, now, RefreshRelease.Policy.IN_ORDER, 0).backlog);
        now += MS;
        for (int i = 0; i < 25; i++, now += 16 * MS) {
            RefreshRelease.Decision decision = decide(release, now, RefreshRelease.Policy.IN_ORDER, 0);
            assertEquals(1, decision.backlog);
            assertFalse(decision.replaces);
        }
    }
}
