package com.direwolf20.buildinggadgets.common.jobs;

import net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class PlacementPlanTest {

    @Test
    void emptyPlanIsSingletonAndReadOnly() {
        PlacementPlan empty = PlacementPlan.empty();
        PlacementPlan copiedEmpty = PlacementPlan.copyOf(Collections.<PlacementAction>emptyList());

        assertSame(empty, copiedEmpty);
        assertTrue(empty.isEmpty());
        assertEquals(0, empty.size());
        assertFalse(empty.iterator().hasNext());
        assertThrows(UnsupportedOperationException.class, () -> empty.getActions().add(new PlacementAction(PlacementAction.Type.BUILD, BlockPos.ORIGIN)));
    }

    @Test
    void copyOfDetachesFromMutableSourceAndKeepsOrder() {
        PlacementAction first = new PlacementAction(PlacementAction.Type.BUILD, new BlockPos(1, 0, 0));
        PlacementAction second = new PlacementAction(PlacementAction.Type.DESTROY, new BlockPos(2, 0, 0));
        List<PlacementAction> source = new ArrayList<>(Arrays.asList(first, second));

        PlacementPlan plan = PlacementPlan.copyOf(source);
        source.clear();
        source.add(new PlacementAction(PlacementAction.Type.UNDO, new BlockPos(3, 0, 0)));

        assertEquals(2, plan.size());
        assertEquals(Arrays.asList(first, second), plan.getActions());
        assertEquals(first, plan.iterator().next());
    }
}
