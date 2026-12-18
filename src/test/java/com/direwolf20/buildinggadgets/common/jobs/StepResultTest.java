package com.direwolf20.buildinggadgets.common.jobs;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class StepResultTest {
    @Test
    void resultCarriesProgressCounters() {
        StepResult result = StepResult.more(8, 5, 3);

        assertEquals(StepResult.Status.MORE, result.getStatus());
        assertEquals(8, result.getProcessed());
        assertEquals(5, result.getSucceeded());
        assertEquals(3, result.getSkipped());
        assertTrue(result.madeProgress());
        assertFalse(result.isTerminal());
    }

    @Test
    void failedResultIsTerminal() {
        StepResult result = StepResult.failed("boom");

        assertEquals(StepResult.Status.FAILED, result.getStatus());
        assertEquals("boom", result.getFailure());
        assertTrue(result.isTerminal());
    }
}
