package ru.autoemeraldah;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

import java.util.Locale;

public final class AutoEmeraldAH implements ClientModInitializer {
    private static KeyMapping toggleKey;
    private static boolean enabled;
    private static int tick;
    private static int waitTicks;
    private static boolean sellCommandSent;
    private static boolean listingPlaced;
    private static boolean confirmClicked;
    private static int lastContainerId = -1;
    private static boolean guiDebugShown;

    @Override
    public void onInitializeClient() {
        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.autoemeraldah.toggle", GLFW.GLFW_KEY_F6,
                new KeyMapping.Category(Identifier.fromNamespaceAndPath("autoemeraldah", "main"))
        ));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (toggleKey.consumeClick()) {
                enabled = !enabled;
                waitTicks = 0;
                sellCommandSent = false;
                listingPlaced = false;
                confirmClicked = false;
                lastContainerId = -1;
                guiDebugShown = false;
                message(client, enabled ? "ВКЛЮЧЕН" : "ВЫКЛЮЧЕН");
            }
            if (!enabled || client.player == null || client.gameMode == null) return;
            if (++tick % 4 != 0) return;

            AbstractContainerMenu menu = client.player.containerMenu;
            if (menu.containerId != lastContainerId) {
                lastContainerId = menu.containerId;
                waitTicks = 0;
                listingPlaced = false;
                confirmClicked = false;
            }
            if (client.screen instanceof AbstractContainerScreen<?> screen) {
                if (sellCommandSent && !guiDebugShown) {
                    guiDebugShown = true;
                    int swords = 0;
                    for (int i = 0; i < client.player.getInventory().getContainerSize(); i++) {
                        if (isSword(client.player.getInventory().getItem(i))) swords++;
                    }
                    client.player.displayClientMessage(Component.literal("[AutoEmeraldAH DEBUG] screen=" + client.screen.getClass().getSimpleName() + ", menu=" + menu.getClass().getSimpleName() + ", slots=" + menu.slots.size() + ", swords=" + swords), false);
                }
                String title = screen.getTitle().getString().toLowerCase(Locale.ROOT);
                if (menu instanceof ChestMenu) {
                    collectMaterials(client, menu);
                    return;
                }
                if (menu instanceof CraftingMenu) {
                    craftSword(client, menu);
                    return;
                }
                // Any other opened container is treated as the sell GUI.
                // QUICK_MOVE is the equivalent of holding Shift and clicking the sword.
                handleAuction(client, menu);
                return;
            }

            if (sellCommandSent && client.screen != null && !guiDebugShown) {
                guiDebugShown = true;
                client.player.displayClientMessage(Component.literal("[AutoEmeraldAH DEBUG] screen=" + client.screen.getClass().getSimpleName() + ", menu=" + menu.getClass().getSimpleName() + ", slots=" + menu.slots.size()), false);
            }
            // The player opens the chest and crafting table; the mod handles their contents.
            if (!sellCommandSent && hasSword(client.player.getInventory())) {
                client.player.connection.sendCommand("ah sellgui 15000");
                sellCommandSent = true;
                waitTicks = 0;
                message(client, "Открываю продажу меча");
            }
        });
    }

    private static void collectMaterials(net.minecraft.client.Minecraft client, AbstractContainerMenu menu) {
        int containerSlots = Math.max(0, menu.slots.size() - 36);
        for (int i = 0; i < containerSlots; i++) {
            ItemStack stack = menu.getSlot(i).getItem();
            if (!stack.isEmpty() && (stack.is(Items.EMERALD) || stack.is(Items.STICK))) {
                click(client, menu, i, 0, ClickType.QUICK_MOVE);
                return;
            }
        }
    }

    private static void craftSword(net.minecraft.client.Minecraft client, AbstractContainerMenu menu) {
        // Crafting-table menu: result=0, 3x3 grid=1..9, player inventory=10..45.
        if (menu.slots.size() < 46) return;
        if (!menu.getSlot(0).getItem().isEmpty()) {
            click(client, menu, 0, 0, ClickType.PICKUP);
            waitTicks = 0;
            return;
        }
        int emerald = findPlayerItem(menu, Items.EMERALD);
        int stick = findPlayerItem(menu, Items.STICK);
        if (emerald < 0 || stick < 0) {
            message(client, "Не хватает изумрудов или палок");
            return;
        }
        // Put one item in each recipe cell, keeping the remainder on the cursor.
        if (menu.getSlot(2).getItem().isEmpty()) { placeOne(client, menu, emerald, 2); return; }
        if (menu.getSlot(5).getItem().isEmpty()) { placeOne(client, menu, emerald, 5); return; }
        if (menu.getSlot(8).getItem().isEmpty()) { placeOne(client, menu, stick, 8); return; }
        if (!client.player.containerMenu.getCarried().isEmpty()) {
            click(client, menu, emerald, 0, ClickType.PICKUP);
        }
    }

    private static void placeOne(net.minecraft.client.Minecraft client, AbstractContainerMenu menu, int source, int target) {
        click(client, menu, source, 0, ClickType.PICKUP);
        click(client, menu, target, 1, ClickType.PICKUP);
        click(client, menu, source, 0, ClickType.PICKUP);
    }

    private static int findPlayerItem(AbstractContainerMenu menu, net.minecraft.world.item.Item item) {
        for (int i = 10; i < menu.slots.size(); i++) {
            if (menu.getSlot(i).getItem().is(item)) return i;
        }
        return -1;
    }

    private static void handleAuction(net.minecraft.client.Minecraft client, AbstractContainerMenu menu) {
        if (!listingPlaced) {
            int containerSlots = Math.max(0, menu.slots.size() - 36);
            int swordSlot = -1;
            for (int i = containerSlots; i < menu.slots.size(); i++) {
                if (isSword(menu.getSlot(i).getItem())) { swordSlot = i; break; }
            }
            if (swordSlot < 0) {
                message(client, "Меч не найден в инвентаре");
                enabled = false;
                return;
            }
            for (int i = 0; i < containerSlots; i++) {
                if (menu.getSlot(i).getItem().isEmpty()) {
                    click(client, menu, swordSlot, 0, ClickType.QUICK_MOVE);
                    listingPlaced = true;
                    waitTicks = 0;
                    return;
                }
            }
            message(client, "Нет свободного слота на аукционе");
            enabled = false;
            return;
        }
        if (!confirmClicked) {
            for (int i = 0; i < Math.max(0, menu.slots.size() - 36); i++) {
                ItemStack stack = menu.getSlot(i).getItem();
                if (stack.is(Items.LIME_STAINED_GLASS_PANE) || stack.is(Items.LIME_DYE)
                        || stack.is(Items.GREEN_STAINED_GLASS_PANE)) {
                    click(client, menu, i, 0, ClickType.PICKUP);
                    confirmClicked = true;
                    waitTicks = 0;
                    return;
                }
            }
        }
        if (++waitTicks > 12) {
            sellCommandSent = false;
            listingPlaced = false;
            confirmClicked = false;
            waitTicks = 0;
            message(client, "Готов к следующему мечу");
        }
    }

    private static boolean hasSword(net.minecraft.world.entity.player.Inventory inventory) {
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            if (isSword(inventory.getItem(i))) return true;
        }
        return false;
    }

    private static boolean isSword(ItemStack stack) {
        if (stack.isEmpty()) return false;
        String name = stack.getHoverName().getString().toLowerCase(Locale.ROOT);
        return name.contains("sword") || name.contains("меч") || name.contains("blade");
    }

    private static void click(net.minecraft.client.Minecraft client, AbstractContainerMenu menu,
                              int slot, int button, ClickType type) {
        client.gameMode.handleInventoryMouseClick(menu.containerId, slot, button, type, client.player);
    }

    private static void message(net.minecraft.client.Minecraft client, String text) {
        if (client.player != null) client.player.displayClientMessage(
                Component.literal("[AutoEmeraldAH] " + text), true);
    }
}
