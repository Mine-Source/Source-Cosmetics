package dev.minesource.sourcecosmetics;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/** Menú genérico: un renderer rellena los ítems y asigna acciones; render() lo repinta sin reabrir. */
final class Gui {

    private final Player viewer;
    private final Inventory inv;
    private final Consumer<Gui> renderer;
    private final Map<Integer, Consumer<ClickType>> actions = new HashMap<>();
    private ItemStack background;
    private ItemStack border;

    Gui(Player viewer, Component title, int rows, Consumer<Gui> renderer) {
        this.viewer = viewer;
        this.renderer = renderer;
        Holder holder = new Holder(this);
        this.inv = Bukkit.createInventory(holder, Math.max(1, Math.min(6, rows)) * 9, title);
        holder.inventory(inv);
    }

    Gui background(Material m) {
        this.background = m == null ? null : Items.filler(m);
        return this;
    }

    Gui border(Material m) {
        this.border = m == null ? null : Items.filler(m);
        return this;
    }

    Gui set(int slot, ItemStack it, Consumer<ClickType> action) {
        if (slot < 0 || slot >= inv.getSize()) return this;
        inv.setItem(slot, it);
        if (action != null) actions.put(slot, action);
        else actions.remove(slot);
        return this;
    }

    void render() {
        inv.clear();
        actions.clear();
        renderer.accept(this);
        int size = inv.getSize();
        if (border != null && size >= 27) {
            int rows = size / 9;
            for (int i = 0; i < size; i++) {
                int r = i / 9, c = i % 9;
                if ((r == 0 || r == rows - 1 || c == 0 || c == 8) && inv.getItem(i) == null) inv.setItem(i, border);
            }
        }
        if (background != null) {
            for (int i = 0; i < size; i++) if (inv.getItem(i) == null) inv.setItem(i, background);
        }
    }

    void open() {
        render();
        viewer.openInventory(inv);
    }

    void click(int slot, ClickType type) {
        Consumer<ClickType> a = actions.get(slot);
        if (a != null) a.accept(type);
    }
}
