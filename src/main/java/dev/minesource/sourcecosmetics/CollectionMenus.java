package dev.minesource.sourcecosmetics;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.event.inventory.ClickType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Menús sociales y de colección: ranking, loadouts y explorador de escasez. */
final class CollectionMenus {
    private static final String[] FILTERS = {"all","prefix","tag","namecolor","chatcolor","joinmsg","quitmsg","jointitle","particle","arrowtrail","glow"};
    private final SourceCosmetics plugin;
    private volatile long leaderboardBuiltAt;
    private volatile List<Ranked> leaderboard = List.of();
    private volatile String leaderboardFilter = "all";
    private final Map<UUID, Integer> playerFilters = new java.util.concurrent.ConcurrentHashMap<>();

    private record Ranked(UUID uuid, String name, int score) {}

    CollectionMenus(SourceCosmetics plugin) { this.plugin = plugin; }

    void clearPlayer(UUID playerId) {
        playerFilters.remove(playerId);
    }

    private Lang l() { return plugin.lang(); }

    private Gui menu(Player p, String title, java.util.function.Consumer<Gui> renderer) { return menu(p, title, 6, renderer); }

    private Gui menu(Player p, String title, int rows, java.util.function.Consumer<Gui> renderer) {
        return new Gui(p, Text.MM.deserialize(title), rows, renderer)
                .background(Material.BLACK_STAINED_GLASS_PANE);
    }

    private void open(Gui gui, Player p) {
        gui.open();
        p.playSound(p.getLocation(), "ui.button.click", 0.6f, 1.2f);
    }

    private Component rarity(String key) {
        return l().fmt("rarity-" + key);
    }

    private int ownedCount(Player p) {
        Cosmetics c = plugin.cosmetics();
        Store.PData d = plugin.store().of(p);
        int count = 0;
        for (CType type : CType.values())
            for (Cosmetics.Item item : c.list(type, true))
                if (c.owns(p, d, item)) count++;
        return count;
    }

    private int totalCount() {
        int n = 0;
        for (CType type : CType.values()) n += plugin.cosmetics().list(type, true).size();
        return n;
    }

    private int rarityCount(Player p, String rarity, boolean owned) {
        int n = 0;
        Store.PData d = plugin.store().of(p);
        for (CType type : CType.values()) for (Cosmetics.Item item : plugin.cosmetics().list(type, true)) {
            if (!item.rarity().equalsIgnoreCase(rarity)) continue;
            if (!owned || plugin.cosmetics().owns(p, d, item)) n++;
        }
        return n;
    }

    ItemStack profileHead(Player p) {
        int owned = ownedCount(p), total = totalCount();
        double pct = total == 0 ? 0 : 100.0 * owned / total;
        Store.PData d = plugin.store().of(p);
        List<Component> lore = new ArrayList<>();
        int filled = Math.max(0, Math.min(10, (int)Math.round(pct / 10.0)));
        Component bar = Text.MM.deserialize("<gradient:#8B5CF6:#22D3EE>" + "▰".repeat(filled) + "</gradient><dark_gray>" + "▱".repeat(10-filled));
        lore.add(l().fmt("collection-progress", Placeholder.unparsed("owned", String.valueOf(owned)),
                Placeholder.unparsed("total", String.valueOf(total)), Placeholder.unparsed("percent", String.format(java.util.Locale.ROOT,"%.1f",pct)),
                Placeholder.component("bar", bar)));
        lore.add(Component.empty());
        for (String rarity : List.of("common","rare","epic","legendary","mythic"))
            lore.add(l().fmt("collection-rarity-line", Placeholder.component("rarity", rarity(rarity)),
                    Placeholder.unparsed("owned", String.valueOf(rarityCount(p,rarity,true))),
                    Placeholder.unparsed("total", String.valueOf(rarityCount(p,rarity,false)))));
        int circulation = 0;
        for (CType type : CType.values()) for (Cosmetics.Item item : plugin.cosmetics().list(type,true))
            circulation += plugin.store().circulation(item.key());
        lore.add(Component.empty());
        lore.add(l().fmt("collection-circulation", Placeholder.unparsed("count", String.valueOf(circulation))));
        lore.add(l().fmt("collection-balance", Placeholder.unparsed("coins", plugin.money().fmt(plugin.money().balance(p)))));
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) head.getItemMeta();
        if (meta != null) {
            meta.setOwningPlayer(p);
            meta.displayName(Items.plain(Text.MM.deserialize("<gradient:#8B5CF6:#22D3EE><bold>" + Text.MM.escapeTags(p.getName()) + " Collection</bold></gradient>")));
            meta.lore(lore.stream().map(Items::plain).toList());
            head.setItemMeta(meta);
        }
        return head;
    }

    /** El leaderboard vive en el botón del menú principal: hover = resumen, clic izq/der = siguiente/anterior filtro. */
    ItemStack leaderboardItem(Player p) {
        int index = Math.floorMod(playerFilters.getOrDefault(p.getUniqueId(), 0), FILTERS.length);
        String filter = FILTERS[index];
        rebuildLeaderboard(filter);
        List<Ranked> rows = leaderboard;
        int ownRank = -1;
        for (int i = 0; i < rows.size(); i++) if (rows.get(i).uuid().equals(plugin.store().id(p))) { ownRank = i + 1; break; }
        List<Component> lore = new ArrayList<>();
        lore.add(l().fmt("leaderboard-filter", Placeholder.unparsed("filter", filterLabel(filter))));
        lore.add(l().fmt("leaderboard-own-rank", Placeholder.unparsed("rank", ownRank < 0 ? "—" : String.valueOf(ownRank)),
                Placeholder.unparsed("total", String.valueOf(rows.size()))));
        lore.add(Component.empty());
        lore.add(l().fmt("leaderboard-preview"));
        for (int i = 0; i < Math.min(3, rows.size()); i++) {
            Ranked row = rows.get(i);
            lore.add(Text.MM.deserialize("<dark_gray>#" + (i + 1) + " <white>" + Text.MM.escapeTags(row.name())
                    + " <gray>· <aqua>" + row.score()));
        }
        lore.add(Component.empty());
        lore.add(l().fmt("leaderboard-left-click"));
        lore.add(l().fmt("leaderboard-right-click"));
        return Items.of(Material.WRITABLE_BOOK, l().fmt("leaderboard-title"), lore);
    }

    void cycleLeaderboard(Player p, ClickType click) {
        int current = Math.floorMod(playerFilters.getOrDefault(p.getUniqueId(), 0), FILTERS.length);
        int next = click.isRightClick() ? current - 1 : current + 1;
        playerFilters.put(p.getUniqueId(), Math.floorMod(next, FILTERS.length));
        plugin.shop().openShop(p);
    }

    private String filterLabel(String filter) {
        return filter.equals("all") ? "Todos" : l().raw("type-" + filter).replaceAll("<[^>]*>", "");
    }

    private synchronized void rebuildLeaderboard(String filter) {
        if (filter.equals(leaderboardFilter) && System.currentTimeMillis()-leaderboardBuiltAt<60_000 && !leaderboard.isEmpty()) return;
        // Construir el conjunto válido una vez. Antes se recorría todo el catálogo
        // (1.000+ entradas) por cada jugador; ahora el coste depende de sus compras.
        java.util.Set<String> validKeys = new java.util.HashSet<>();
        for (CType type : CType.values()) {
            if (!filter.equals("all") && !filter.equals(type.id)) continue;
            for (Cosmetics.Item item : plugin.cosmetics().list(type, true)) validKeys.add(item.key());
        }
        List<Ranked> rows = new ArrayList<>();
        plugin.store().snapshot().forEach((uuid, data) -> {
            int score = 0;
            for (String owned : data.owned) if (validKeys.contains(owned)) score++;
            rows.add(new Ranked(uuid, data.name == null ? "Unknown" : data.name, score));
        });
        rows.sort(Comparator.comparingInt(Ranked::score).reversed().thenComparing(Ranked::name,String.CASE_INSENSITIVE_ORDER));
        leaderboard=List.copyOf(rows);
        leaderboardFilter=filter;
        leaderboardBuiltAt=System.currentTimeMillis();
    }

    void openWardrobe(Player p) {
        Gui g=menu(p,l().raw("wardrobe-title"),3,gg->{
            Store.PData d=plugin.store().of(p);
            for(int i=1;i<=3;i++) {
                final int number=i;
                final int slot=11+(number-1)*2;
                String key="set"+number;
                Map<String,String> saved=d.loadouts.get(key);
                List<Component> lore=new ArrayList<>();
                lore.add(l().fmt(saved==null?"wardrobe-empty":"wardrobe-saved"));
                lore.add(l().fmt("wardrobe-left"));
                lore.add(l().fmt("wardrobe-right"));
                Material setIcon = number == 1 ? Material.LEATHER_CHESTPLATE : number == 2 ? Material.ELYTRA : Material.NETHERITE_CHESTPLATE;
                gg.set(slot,Items.of(setIcon,l().fmt("wardrobe-set",Placeholder.unparsed("number",String.valueOf(number))),lore),click->{
                    if(click.isRightClick()) {
                        if(saved==null){p.sendMessage(l().fmt("wardrobe-empty-message"));return;}
                        d.equipped.clear();
                        for(Map.Entry<String,String> entry:saved.entrySet()) {
                            CType type=CType.parse(entry.getKey());
                            Cosmetics.Item item=type==null?null:plugin.cosmetics().get(type,entry.getValue());
                            if(item!=null && item.enabled() && plugin.cosmetics().owns(p,d,item)) d.equipped.put(type.id,item.id());
                        }
                        plugin.store().touch(); plugin.bridge().refresh(p);
                        p.sendMessage(l().fmt("wardrobe-loaded",Placeholder.unparsed("number",String.valueOf(number))));
                        openWardrobe(p);
                    } else {
                        d.loadouts.put(key,Map.copyOf(d.equipped));
                        plugin.store().touch();
                        p.sendMessage(l().fmt("wardrobe-saved-message",Placeholder.unparsed("number",String.valueOf(number))));
                        openWardrobe(p);
                    }
                });
            }
            gg.set(18,Items.of(Material.ARROW,l().fmt("menu-back"),null),cl->plugin.shop().openShop(p));
            gg.set(22,Items.of(Material.CHEST,l().fmt("wardrobe-info"),List.of(l().fmt("wardrobe-info-lore"))),null);
        });
        open(g.background(Material.PURPLE_STAINED_GLASS_PANE),p);
    }

    void openScout(Player p,int page) {
        List<Cosmetics.Item> items=new ArrayList<>();
        for(CType type:CType.values()) items.addAll(plugin.cosmetics().list(type,true));
        items.sort(Comparator.comparingInt(it->plugin.store().circulation(it.key())));
        int pages=Math.max(1,(items.size()+27)/28), pg=Math.max(0,Math.min(page,pages-1));
        Gui g=menu(p,"<gradient:#8B5CF6:#22D3EE>Scarcity Scout</gradient>",gg->{
            gg.set(4,Items.of(Material.SPYGLASS,l().fmt("scout-title"),List.of(l().fmt("scout-description"),l().fmt("scout-scarcest"))),null);
            for(int i=0;i<28;i++) {
                int idx=pg*28+i;if(idx>=items.size())break;
                Cosmetics.Item item=items.get(idx);
                int circulation=plugin.store().circulation(item.key());
                int serial=plugin.store().serial(item.key());
                long limit=plugin.getConfig().getLong("limits."+item.key(),0L);
                List<Component> lore=new ArrayList<>(List.of(rarity(item.rarity()),
                        l().fmt("scout-circulation",Placeholder.unparsed("count",String.valueOf(circulation)),
                                Placeholder.unparsed("limit",limit==0?"∞":String.valueOf(limit))),
                        l().fmt("scout-serial",Placeholder.unparsed("serial",String.valueOf(serial)))));
                int playerSerial=plugin.store().of(p).owned.contains(item.key())?plugin.store().of(p).serials.getOrDefault(item.key(),0):0;
                if(playerSerial>0) lore.add(l().fmt("scout-your-serial",Placeholder.unparsed("serial",String.valueOf(playerSerial))));
                gg.set(10+i,Items.of(item.icon(),plugin.cosmetics().render(item,p.getName()),lore),cl->plugin.cosmetics().preview(p,item));
            }
            gg.set(45,Items.of(Material.ARROW,l().fmt("menu-back"),null),cl->plugin.shop().openShop(p));
            if(pg>0)gg.set(48,Items.of(Material.ARROW,l().fmt("menu-prev"),null),cl->openScout(p,pg-1));
            gg.set(49,Items.of(Material.PAPER,l().fmt("menu-page",Placeholder.unparsed("page",String.valueOf(pg+1)),Placeholder.unparsed("pages",String.valueOf(pages))),null),null);
            if(pg<pages-1)gg.set(50,Items.of(Material.ARROW,l().fmt("menu-next"),null),cl->openScout(p,pg+1));
        });
        open(g,p);
    }

    void openOfficialShop(Player p,int page) {
        List<Cosmetics.Item> items=new ArrayList<>();
        for(CType type:CType.values()) items.addAll(plugin.cosmetics().list(type,true).stream().filter(it->plugin.cosmetics().visibleTo(p,it)).toList());
        int pages=Math.max(1,(items.size()+27)/28),pg=Math.max(0,Math.min(page,pages-1));
        Gui g=menu(p,"<gradient:#8B5CF6:#22D3EE>Official Cosmetic Shop</gradient>",gg->{
            for(int i=0;i<28;i++){
                int idx=pg*28+i;if(idx>=items.size())break;
                Cosmetics.Item it=items.get(idx);
                int circulation=plugin.store().circulation(it.key());
                List<Component> lore=new ArrayList<>();
                lore.add(rarity(it.rarity()));
                lore.add(l().fmt("scout-circulation",Placeholder.unparsed("count",String.valueOf(circulation)),
                        Placeholder.unparsed("limit",String.valueOf(plugin.getConfig().getLong("limits."+it.key(),0L)==0?"∞":plugin.getConfig().getLong("limits."+it.key())))));
                int playerSerial=plugin.store().of(p).owned.contains(it.key())?plugin.store().of(p).serials.getOrDefault(it.key(),0):0;
                if(playerSerial>0) lore.add(l().fmt("scout-your-serial",Placeholder.unparsed("serial",String.valueOf(playerSerial))));
                lore.add(l().fmt("menu-cos-price",Placeholder.unparsed("price",plugin.money().fmt(it.price()))));
                gg.set(10+i,Items.of(it.icon(),plugin.cosmetics().render(it,p.getName()),lore),cl->{
                    Store.PData d=plugin.store().of(p);
                    if(cl.isRightClick()){plugin.cosmetics().preview(p,it);return;}
                    if(plugin.cosmetics().owns(p,d,it)){plugin.cosmetics().equip(p,it);openOfficialShop(p,pg);return;}
                    plugin.shop().buy(p,it);openOfficialShop(p,pg);
                });
            }
            gg.set(45,Items.of(Material.ARROW,l().fmt("menu-back"),null),cl->plugin.shop().openShop(p));
            if(pg>0)gg.set(48,Items.of(Material.ARROW,l().fmt("menu-prev"),null),cl->openOfficialShop(p,pg-1));
            gg.set(49,Items.of(Material.PAPER,l().fmt("menu-page",Placeholder.unparsed("page",String.valueOf(pg+1)),Placeholder.unparsed("pages",String.valueOf(pages))),null),null);
            if(pg<pages-1)gg.set(50,Items.of(Material.ARROW,l().fmt("menu-next"),null),cl->openOfficialShop(p,pg+1));
        });
        open(g,p);
    }
}
