package dev.minesource.sourcecosmetics;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

/** Marca los inventarios de SourceCosmetics para protegerlos de clicks. */
final class Holder implements InventoryHolder {

    final Gui gui;
    private Inventory inventory;

    Holder(Gui gui) {
        this.gui = gui;
    }

    void inventory(Inventory inventory) {
        this.inventory = inventory;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
