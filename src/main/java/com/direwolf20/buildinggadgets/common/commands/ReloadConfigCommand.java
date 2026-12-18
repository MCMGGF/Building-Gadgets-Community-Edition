package com.direwolf20.buildinggadgets.common.commands;

import com.direwolf20.buildinggadgets.common.config.ConfigReloadService;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;

public final class ReloadConfigCommand extends CommandBase {
    @Override
    public String getName() {
        return "bgreload";
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "/bgreload";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 3;
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        int players = ConfigReloadService.reload(server);
        sender.sendMessage(new TextComponentString(
                TextFormatting.GREEN + "Building Gadgets runtime config reloaded; synced to "
                        + players + " player(s). Restart-required values remain pending."));
    }
}
