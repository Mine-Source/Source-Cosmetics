package dev.minesource.sourcecosmetics;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class SafetyDefaultsTest {

    @TempDir
    Path tempDir;

    @Test
    void corruptPersistentYamlIsRejectedAndPreserved() throws IOException {
        Path file = tempDir.resolve("data.yml");
        String original = "players: [\\n";
        Files.writeString(file, original);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> SafeYaml.load(file.toFile(), "data.yml"));

        assertTrue(error.getMessage().contains("se conserva"));
        assertEquals(original, Files.readString(file));
    }

    @Test
    void slotRangesAreBoundedAndDeduplicated() {
        int[] slots = Shop.slots("0-8,10,10,53", new int[]{4});
        assertArrayEquals(new int[]{0, 1, 2, 3, 4, 5, 6, 7, 8, 10, 53}, slots);
    }

    @Test
    void malformedSlotConfigurationUsesSafeDefault() {
        int[] fallback = {10, 11, 12};
        assertArrayEquals(fallback, Shop.slots("not-a-slot", fallback));
    }

    @Test
    void outOfRangeSlotsAreNeverReturned() {
        assertArrayEquals(new int[0], Shop.slots("54-90,-1,99", new int[]{10}));
    }

    @Test
    void cosmeticIdsAreNormalizedAndBounded() {
        assertEquals("elite-dragon", Styler.slug("Élite / Dragón"));
        assertEquals("item", Styler.slug("!!!"));
        assertTrue(Styler.slug("a".repeat(100)).length() <= 24);
    }

    @Test
    void particleAndAnimationIdentifiersAreAllowlisted() {
        assertTrue(Effects.validAnimation("anim:aurora"));
        assertTrue(Effects.validAnimation("anim:GALAXY"));
        assertFalse(Effects.validAnimation("anim:execute-command"));
        assertTrue(Effects.validParticle("END_ROD"));
        assertFalse(Effects.validParticle("not-a-particle"));
        assertFalse(Effects.validParticle("DUST"));
    }

    @Test
    void rarityNamesAreCaseInsensitiveAndPricesArePredictable() {
        assertTrue(Styler.isRarity("MYTHIC"));
        assertFalse(Styler.isRarity("godmode"));
        assertEquals(16, Styler.multiplier("mythic"));
        assertEquals(1, Styler.multiplier("unknown"));
    }
    @Test
    void pluginDescriptorKeepsCommandAndPeerDependencyBoundaries() throws IOException {
        String plugin = Files.readString(Path.of("src/main/resources/plugin.yml"));
        assertTrue(plugin.contains("aliases: [tienda]"));
        assertFalse(plugin.contains("aliases: [shop, tienda]"));
        for (String peer : java.util.List.of("SourceAdmin", "SourceChat", "SourceCore", "SourceEconomy", "SourceGames", "SourceWarp")) {
            assertFalse(plugin.contains(peer), "SourceCosmetics must not depend on " + peer);
        }
    }

    @Test
    void sourceGamesAndSourceAdminMetadataSuppressCosmeticEffectsOnlyWhenEnabled() {
        assertEquals("sourcegames:active-session", Effects.SOURCE_GAMES_SESSION_METADATA);
        assertTrue(Effects.suppressForActiveGame(true, true));
        assertFalse(Effects.suppressForActiveGame(false, true));
        assertFalse(Effects.suppressForActiveGame(true, false));

        assertEquals("sourceadmin:vanished", Effects.SOURCE_ADMIN_VANISH_METADATA);
        assertTrue(Effects.suppressForVanishedStaff(true, true));
        assertFalse(Effects.suppressForVanishedStaff(false, true));
        assertFalse(Effects.suppressForVanishedStaff(true, false));
    }

}
