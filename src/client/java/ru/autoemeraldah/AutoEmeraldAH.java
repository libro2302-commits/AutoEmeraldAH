package ru.autoemeraldah;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.glfw.GLFW;

public final class AutoEmeraldAH implements ClientModInitializer {
    private static KeyMapping toggleKey;
    private static boolean enabled;

    @Override
    public void onInitializeClient() {
        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.autoemeraldah.toggle",
                GLFW.GLFW_KEY_F6,
                new KeyMapping.Category(ResourceLocation.fromNamespaceAndPath("autoemeraldah", "main"))
        ));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (toggleKey.consumeClick()) {
                enabled = !enabled;
                if (client.player != null) {
                    client.player.displayClientMessage(
                            Component.literal("[AutoEmeraldAH] " + (enabled ? "ВКЛЮЧЕН" : "ВЫКЛЮЧЕН")),
                            true
                    );
                }
            }
        });
    }

    public static boolean isEnabled() {
        return enabled;
    }
}
