package dev.cheatmenu;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import org.lwjgl.glfw.GLFW;

public class CheatMenuClient implements ClientModInitializer {
    private static KeyMapping openKey;

    private enum State { IDLE, WAITING_FOR_CREATIVE, SCREEN_OPEN }
    private static State state = State.IDLE;
    private static GameType previousMode;
    private static int waitTicks;

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category =
                KeyMapping.Category.register(Identifier.fromNamespaceAndPath("cheatmenu", "main"));
        openKey = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.cheatmenu.open", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Y, category));

        ClientTickEvents.END_CLIENT_TICK.register(CheatMenuClient::tick);
    }

    private static void tick(Minecraft mc) {
        if (mc.player == null || mc.gameMode == null) { state = State.IDLE; return; }

        while (openKey.consumeClick()) {
            if (state == State.IDLE && mc.screen == null) start(mc);
        }

        switch (state) {
            case WAITING_FOR_CREATIVE -> {
                if (mc.gameMode.getPlayerMode() == GameType.CREATIVE) {
                    mc.setScreen(new CreativeModeInventoryScreen(
                            mc.player, mc.player.connection.enabledFeatures(),
                            mc.options.operatorItemsTab().get()));
                    state = State.SCREEN_OPEN;
                } else if (++waitTicks > 60) {
                    state = State.IDLE;
                    mc.player.displayClientMessage(
                            net.minecraft.network.chat.Component.literal(
                                    "Cheat Menu: couldn't switch to creative (no permission?)"), true);
                }
            }
            case SCREEN_OPEN -> {
                if (!(mc.screen instanceof CreativeModeInventoryScreen)) {
                    setMode(mc, previousMode);
                    state = State.IDLE;
                }
            }
            default -> { }
        }
    }

    private static void start(Minecraft mc) {
        previousMode = mc.gameMode.getPlayerMode();
        if (previousMode == GameType.CREATIVE) {
            mc.setScreen(new CreativeModeInventoryScreen(
                    mc.player, mc.player.connection.enabledFeatures(), mc.options.operatorItemsTab().get()));
            return;
        }
        setMode(mc, GameType.CREATIVE);
        waitTicks = 0;
        state = State.WAITING_FOR_CREATIVE;
    }

    private static void setMode(Minecraft mc, GameType mode) {
        if (mode == null || mc.player == null) return;
        MinecraftServer server = mc.getSingleplayerServer();
        if (server != null) {
            server.execute(() -> {
                ServerPlayer sp = server.getPlayerList().getPlayer(mc.player.getUUID());
                if (sp != null) sp.setGameMode(mode);
            });
        } else {
            mc.player.connection.sendCommand("gamemode " + mode.getName());
        }
    }
}
