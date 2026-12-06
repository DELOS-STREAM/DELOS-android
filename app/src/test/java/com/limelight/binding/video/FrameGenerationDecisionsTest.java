package com.limelight.binding.video;

import org.junit.Test;
import java.nio.ByteBuffer;
import static org.junit.Assert.*;

public class FrameGenerationDecisionsTest {
    @Test public void gridUsesUnsignedLargestDifferenceStrictThresholdAndMeanError() {
        ByteBuffer grid = ByteBuffer.allocate(64 * 36 * 4);
        grid.put(0, (byte) 24); grid.put(1, (byte) 255);
        grid.put(4, (byte) 25); grid.put(5, (byte) 128);
        grid.put(8, (byte) 255); grid.put(9, (byte) 1);
        grid.put(grid.capacity() - 4, (byte) 25);
        grid.position(grid.capacity()); // Absolute access must not depend on the readback cursor.
        FrameGenerationDecisions.Difference diff = new FrameGenerationDecisions.Difference();
        diff.read(grid);
        assertEquals(3, diff.changed);
        assertEquals(384, diff.error);
        diff.read(ByteBuffer.allocate(grid.capacity()));
        assertEquals(0, diff.changed); assertEquals(0, diff.error);
    }

    @Test public void noiseAndRefinementBoundariesDoNotHideTheNextGamePicture() {
        assertTrue(FrameGenerationDecisions.repeated(0, false));
        assertTrue(FrameGenerationDecisions.repeated(11, false));
        assertFalse(FrameGenerationDecisions.repeated(12, false));
        assertTrue(FrameGenerationDecisions.refinement(34, false, 100));
        assertFalse(FrameGenerationDecisions.refinement(35, false, 100));
        assertFalse(FrameGenerationDecisions.refinement(12, false, 59));
        assertTrue(FrameGenerationDecisions.refinement(20, false, 60));
        assertFalse(FrameGenerationDecisions.refinement(20, true, 60));
        assertFalse(FrameGenerationDecisions.refinement(11, false, 100));
        assertTrue(FrameGenerationDecisions.repeated(34, true));
    }

    @Test public void plansRequireTwoIncreasingPicturesAndResetAfterHitches() {
        assertFalse(FrameGenerationDecisions.validPair(0, 33, 8, 0));
        assertFalse(FrameGenerationDecisions.validPair(1, 0, 8, 33));
        assertFalse(FrameGenerationDecisions.validPair(1, -1, 8, 33));
        assertFalse(FrameGenerationDecisions.validPair(1, 33, 0, 33));
        assertFalse(FrameGenerationDecisions.validPair(1, 33, -1, 33));
        assertTrue(FrameGenerationDecisions.validPair(1, 33, 8, 0));
        assertTrue(FrameGenerationDecisions.validPair(2, 99, 8, 33));
        assertFalse(FrameGenerationDecisions.validPair(2, 100, 8, 33));
        assertEquals(32, FrameGenerationDecisions.smoothInterval(0, 32));
        assertEquals(33, FrameGenerationDecisions.smoothInterval(32, 36));
        assertEquals(4, FrameGenerationDecisions.refreshes(33_333_333, 8_333_333));
        assertEquals(2, FrameGenerationDecisions.refreshes(33_333_333, 16_666_667));
        assertEquals(1, FrameGenerationDecisions.refreshes(1, 100));
    }

    @Test public void multiplierCapsCountButStepsRemainSpreadAcrossTheGameInterval() {
        for (int refreshes = 1; refreshes <= 8; refreshes++) {
            for (int multiplier = 1; multiplier <= 4; multiplier++) {
                int steps = FrameGenerationDecisions.steps(refreshes, multiplier);
                assertTrue(steps <= Math.min(refreshes, multiplier));
                int previous = 0;
                for (int step = 1; step < steps; step++) {
                    int offset = FrameGenerationDecisions.offset(step, refreshes, steps);
                    assertTrue(offset > previous); assertTrue(offset < refreshes);
                    previous = offset;
                }
            }
        }
        assertEquals(2, FrameGenerationDecisions.offset(1, 4, 2));
        assertEquals(1, FrameGenerationDecisions.offset(1, 4, 3));
        assertEquals(3, FrameGenerationDecisions.offset(2, 4, 3));
        assertEquals(0, FrameGenerationDecisions.steps(4, 0));
        // 30 fps on 120 Hz: 3x would be uneven (0, 1, 3), so it runs evenly as 2x; 2x and 4x stay
        assertEquals(2, FrameGenerationDecisions.steps(4, 3));
        assertEquals(2, FrameGenerationDecisions.steps(4, 2));
        assertEquals(4, FrameGenerationDecisions.steps(4, 4));
        // 40 fps on 120 Hz has no even count above 1: the multiplier stays as it was
        assertEquals(2, FrameGenerationDecisions.steps(3, 2));
        assertEquals(3, FrameGenerationDecisions.steps(6, 4));
    }

    @Test public void onlyMotionThatIsStoppingDampsExtrapolationAndNeverBelowSixtyPercent() {
        assertEquals(1f, FrameGenerationDecisions.damping(0, 0), 0f);
        // A camera turn whose speed varies keeps its full steps
        assertEquals(1f, FrameGenerationDecisions.damping(60, 100), 0f);
        assertEquals(1f, FrameGenerationDecisions.damping(50, 100), 0f);
        assertEquals(.92f, FrameGenerationDecisions.damping(40, 100), .0001f);
        assertEquals(.6f, FrameGenerationDecisions.damping(0, 100), 0f);
        assertEquals(1f, FrameGenerationDecisions.damping(120, 100), 0f);
    }
}
