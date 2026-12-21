package com.mobtactics.mc;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class MobTactics implements ClientModInitializer {
    public static final String MOD_ID = "mobtactics";
    public static final Logger LOG = LoggerFactory.getLogger("MobTactics");

    public static Identifier id(String path) { return Identifier.fromNamespaceAndPath(MOD_ID, path); }

    @Override
    public void onInitializeClient() {
        KeyMapping.Category cat = KeyMapping.Category.register(id("main"));
        KeyMapping open = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.mobtactics.open", InputConstants.Type.KEYBOARD, InputConstants.KEY_G, cat));

        // the match runs on the integrated server thread
        ServerTickEvents.END_SERVER_TICK.register(Manager::onServerTick);

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            try {
                if (mc.level == null && Manager.active()) Manager.abandon();
                boolean want = false;
                while (open.consumeClick()) want = true;
                if (Cmd.pendingOpen) { Cmd.pendingOpen = false; want = true; }
                if (Manager.wantOpen) { Manager.wantOpen = false; want = true; }
                if (want && Manager.active() && Ui.currentScreen(mc) == null) GameScreen.open();
            } catch (Throwable t) {
                LOG.error("client tick error", t);
            }
        });

        ClientSendMessageEvents.ALLOW_COMMAND.register(Cmd::allowSend);
        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, id("hud"), TacticsHud::render);
    }
}
