package com.direwolf20.buildinggadgets.client.util;

import com.direwolf20.buildinggadgets.common.BuildingGadgets;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.BlockRendererDispatcher;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.Tessellator;

public final class RenderBufferRecovery {
    private RenderBufferRecovery() {
    }

    public static boolean renderBlockBrightness(
            BlockRendererDispatcher dispatcher,
            IBlockState state,
            float brightness,
            String source) {
        try {
            dispatcher.renderBlockBrightness(state, brightness);
            return true;
        } catch (Throwable throwable) {
            recover(source, throwable);
            return false;
        }
    }

    public static void recover(String source, Throwable throwable) {
        BufferBuilder buffer = Tessellator.getInstance().getBuffer();
        try {
            buffer.finishDrawing();
        } catch (IllegalStateException ignored) {
            // The failing renderer did not leave the shared buffer open.
        }
        buffer.reset();
        BuildingGadgets.logger.error("Recovered an incomplete render buffer from " + source, throwable);
    }
}
