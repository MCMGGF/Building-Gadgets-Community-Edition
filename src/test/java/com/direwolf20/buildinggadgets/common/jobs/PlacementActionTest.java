package com.direwolf20.buildinggadgets.common.jobs;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@Disabled("Non-empty ItemStack construction requires a bootstrapped Minecraft item registry")
public class PlacementActionTest {

    @Test
    void constructorCopiesPositionAndMaterialStack() {
        ItemStack sourceStack = new ItemStack(new Item(), 2);
        PlacementAction action = new PlacementAction(
                PlacementAction.Type.PASTE,
                new BlockPos(4, 5, 6),
                null,
                null,
                sourceStack,
                true
        );

        sourceStack.setCount(7);

        assertEquals(new BlockPos(4, 5, 6), action.getPos());
        assertEquals(2, action.getMaterialStack().getCount());
        assertTrue(action.isUseConstructionPaste());
    }

    @Test
    void getterReturnsDefensiveCopyOfMaterialStack() {
        PlacementAction action = new PlacementAction(
                PlacementAction.Type.BUILD,
                BlockPos.ORIGIN,
                null,
                null,
                new ItemStack(new Item(), 3),
                false
        );

        ItemStack first = action.getMaterialStack();
        first.setCount(1);

        assertEquals(3, action.getMaterialStack().getCount());
        assertNotSame(first, action.getMaterialStack());
    }
}
