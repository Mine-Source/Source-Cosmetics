package dev.minesource.sourcecosmetics;

import me.clip.placeholderapi.PlaceholderAPI;
import org.bukkit.OfflinePlayer;

/** Aislado en su propia clase: solo se carga si PlaceholderAPI está instalado. */
final class PapiHook {

    private PapiHook() {
    }

    static String apply(OfflinePlayer player, String text) {
        return PlaceholderAPI.setPlaceholders(player, text);
    }
}
