package dev.minesource.sourcecosmetics;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;

/** Carga estricta de YAML persistente: nunca tratar un archivo corrupto como una configuración vacía. */
final class SafeYaml {

    private SafeYaml() {
    }

    static YamlConfiguration load(File file, String label) {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(file);
            return yaml;
        } catch (IOException | InvalidConfigurationException ex) {
            throw new IllegalStateException("No se pudo leer " + label
                    + ". El archivo original se conserva y no se sobrescribirá; corrige o restaura el YAML.", ex);
        }
    }
}
