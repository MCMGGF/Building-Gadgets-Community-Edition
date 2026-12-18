package com.direwolf20.buildinggadgets.common.jobs;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class JobBudgetTest {
    @Test
    void blockLimitStopsSnapshotWork() {
        JobBudget budget = JobBudget.snapshotOnly(2, 100000);

        assertTrue(budget.canProcessSnapshot(0));
        assertTrue(budget.canProcessSnapshot(1));
        assertFalse(budget.canProcessSnapshot(2));
        assertFalse(budget.hasCommitBudget());
    }

    @Test
    void elapsedDeadlineStopsWork() throws Exception {
        JobBudget budget = JobBudget.commitOnly(100, 100);
        Thread.sleep(2L);

        assertFalse(budget.canProcessCommit(0));
    }
}
