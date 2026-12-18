package com.direwolf20.buildinggadgets.common.config;

import com.direwolf20.buildinggadgets.common.BuildingGadgets;
import com.direwolf20.buildinggadgets.common.jobs.GadgetJobManager;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.common.config.Config.Type;
import net.minecraftforge.common.config.ConfigManager;

public final class ConfigReloadService {
    private ConfigReloadService() {
    }

    public static int reload(MinecraftServer server) {
        RestartRequiredValues restartRequired = RestartRequiredValues.capture();

        ConfigManager.sync(BuildingGadgets.MODID, Type.INSTANCE);
        restartRequired.restore();

        SyncedConfig.reloadFromConfig();
        GadgetJobManager.onConfigReload();
        int players = SyncedConfig.sendConfigUpdateToAll(server);
        BuildingGadgets.logger.info("Reloaded runtime configuration and synchronized it to {} player(s).", players);
        return players;
    }

    private static final class RestartRequiredValues {
        private final boolean poweredByFE;
        private final boolean enablePaste;
        private final boolean enableDestructionGadget;
        private final int durabilityBuilder;
        private final int durabilityExchanger;
        private final int durabilityDestruction;
        private final int durabilityCopyPaste;

        private RestartRequiredValues(
                boolean poweredByFE,
                boolean enablePaste,
                boolean enableDestructionGadget,
                int durabilityBuilder,
                int durabilityExchanger,
                int durabilityDestruction,
                int durabilityCopyPaste) {
            this.poweredByFE = poweredByFE;
            this.enablePaste = enablePaste;
            this.enableDestructionGadget = enableDestructionGadget;
            this.durabilityBuilder = durabilityBuilder;
            this.durabilityExchanger = durabilityExchanger;
            this.durabilityDestruction = durabilityDestruction;
            this.durabilityCopyPaste = durabilityCopyPaste;
        }

        private static RestartRequiredValues capture() {
            return new RestartRequiredValues(
                    Config.poweredByFE,
                    Config.enablePaste,
                    Config.enableDestructionGadget,
                    Config.subCategoryGadgets.subCategoryGadgetBuilding.durabilityBuilder,
                    Config.subCategoryGadgets.subCategoryGadgetExchanger.durabilityExchanger,
                    Config.subCategoryGadgets.subCategoryGadgetDestruction.durabilityDestruction,
                    Config.subCategoryGadgets.subCategoryGadgetCopyPaste.durabilityCopyPaste);
        }

        private void restore() {
            Config.poweredByFE = poweredByFE;
            Config.enablePaste = enablePaste;
            Config.enableDestructionGadget = enableDestructionGadget;
            Config.subCategoryGadgets.subCategoryGadgetBuilding.durabilityBuilder = durabilityBuilder;
            Config.subCategoryGadgets.subCategoryGadgetExchanger.durabilityExchanger = durabilityExchanger;
            Config.subCategoryGadgets.subCategoryGadgetDestruction.durabilityDestruction = durabilityDestruction;
            Config.subCategoryGadgets.subCategoryGadgetCopyPaste.durabilityCopyPaste = durabilityCopyPaste;
        }
    }
}
