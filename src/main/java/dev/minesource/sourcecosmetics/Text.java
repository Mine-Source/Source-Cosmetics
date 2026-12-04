package dev.minesource.sourcecosmetics;

import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.minimessage.tag.standard.StandardTags;

/** MiniMessage completo (textos del plugin) y MiniMessage restringido (valores de cosméticos: sin click/hover). */
final class Text {

    static final MiniMessage MM = MiniMessage.miniMessage();

    /** Solo colores, estilos, degradados, arcoíris y saltos de línea: un cosmético nunca puede ejecutar comandos. */
    static final MiniMessage SAFE = MiniMessage.builder()
            .tags(TagResolver.resolver(
                    StandardTags.color(),
                    StandardTags.decorations(),
                    StandardTags.gradient(),
                    StandardTags.rainbow(),
                    StandardTags.reset(),
                    StandardTags.newline()))
            .build();

    /** Igual que SAFE pero lanza excepción si hay una etiqueta inválida (para la revisión /scosmetics check). */
    static final MiniMessage STRICT = MiniMessage.builder()
            .tags(TagResolver.resolver(
                    StandardTags.color(),
                    StandardTags.decorations(),
                    StandardTags.gradient(),
                    StandardTags.rainbow(),
                    StandardTags.reset(),
                    StandardTags.newline()))
            .strict(true)
            .build();

    private Text() {
    }
}
