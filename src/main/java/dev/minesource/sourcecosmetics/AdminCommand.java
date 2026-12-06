package dev.minesource.sourcecosmetics;

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** /sourcecosmetics (alias /scosmetics): administración del catálogo, pruebas, configuración rápida, monedas internas y revisión. */
final class AdminCommand implements TabExecutor {

    private static final List<String> SUBS = List.of("help", "reload", "info", "check", "list", "add", "remove", "price", "toggle",
            "give", "take", "test", "reset", "quick", "import", "coins");

    private final SourceCosmetics plugin;

    AdminCommand(SourceCosmetics plugin) {
        this.plugin = plugin;
    }

    private Lang l() {
        return plugin.lang();
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (!s.hasPermission("sourcecosmetics.admin")) {
            l().send(s, "no-permission");
            return true;
        }
        String sub = a.length == 0 ? "help" : a[0].toLowerCase(Locale.ROOT);
        Cosmetics c = plugin.cosmetics();
        switch (sub) {
            case "help" -> l().sendFmt(s, "help-admin");
            case "reload" -> {
                plugin.reload();
                l().send(s, "reload-done");
            }
            case "check" -> new Doctor(plugin).run(s);
            case "info" -> info(s);
            default -> {
                if (c == null) {
                    l().send(s, "module-disabled");
                    return true;
                }
                switch (sub) {
                    case "list" -> list(s, a);
                    case "add" -> add(s, a);
                    case "remove" -> {
                        CType t = a.length > 2 ? CType.parse(a[1]) : null;
                        if (t == null) l().sendFmt(s, "help-admin");
                        else if (c.remove(t, a[2])) {
                            for (Player p : Bukkit.getOnlinePlayers()) {
                                c.sanitize(p, plugin.store().of(p));
                                plugin.bridge().refresh(p);
                            }
                            l().send(s, "cosa-removed");
                        } else l().send(s, "cos-unknown");
                    }
                    case "price" -> {
                        CType t = a.length > 3 ? CType.parse(a[1]) : null;
                        if (t == null || !a[3].matches("\\d{1,9}")) l().sendFmt(s, "help-admin");
                        else l().send(s, c.setPrice(t, a[2], Long.parseLong(a[3])) ? "cosa-price" : "cos-unknown");
                    }
                    case "toggle" -> toggle(s, a);
                    case "give", "take", "test" -> giveTakeTest(s, a, sub);
                    case "reset" -> reset(s, a);
                    case "quick" -> quick(s, a);
                    case "import" -> imp(s);
                    case "coins" -> coins(s, a);
                    default -> l().sendFmt(s, "help-admin");
                }
            }
        }
        return true;
    }

    private void info(CommandSender s) {
        Cosmetics c = plugin.cosmetics();
        l().sendFmt(s, "info", Placeholder.unparsed("version", plugin.getPluginMeta().getVersion()),
                Placeholder.unparsed("items", String.valueOf(c == null ? 0 : c.total())),
                Placeholder.unparsed("players", String.valueOf(plugin.store().size())),
                Placeholder.unparsed("currency", plugin.money().describe()),
                Placeholder.unparsed("chat", plugin.bridge().sourceChat() ? "SourceChat" : "standalone"),
                Placeholder.unparsed("papi", String.valueOf(plugin.papi())));
    }

    private void list(CommandSender s, String[] a) {
        Cosmetics c = plugin.cosmetics();
        CType t = a.length > 1 ? CType.parse(a[1]) : null;
        if (t == null) {
            l().send(s, "quick-invalid-type");
            return;
        }
        l().send(s, "cosa-list-header", Placeholder.unparsed("type", t.id), Placeholder.unparsed("count", String.valueOf(c.list(t, false).size())));
        for (Cosmetics.Item it : c.list(t, false)) {
            l().sendFmt(s, "cosa-list-line", Placeholder.unparsed("id", it.id()), Placeholder.unparsed("price", String.valueOf(it.price())),
                    Placeholder.parsed("state", l().raw(it.enabled() ? "state-on" : "state-off")),
                    Placeholder.component("item", c.render(it, s.getName())));
        }
    }

    /** /scosmetics add &lt;tipo&gt; &lt;id&gt; &lt;precio&gt; &lt;formato MiniMessage&gt; */
    private void add(CommandSender s, String[] a) {
        CType t = a.length > 4 ? CType.parse(a[1]) : null;
        if (t == null || !a[3].matches("\\d{1,9}")) {
            l().sendFmt(s, "help-admin");
            return;
        }
        String id = Styler.slug(a[2]);
        if (id.isBlank() || plugin.cosmetics().get(t, id) != null) {
            l().send(s, "cos-unknown");
            return;
        }
        String value = String.join(" ", Arrays.copyOfRange(a, 4, a.length));
        String sub = "";
        if (t == CType.JOINTITLE && value.contains(";")) {
            String[] ts = value.split("\\s*;\\s*", 2);
            value = ts[0];
            sub = ts[1];
        }
        try {
            Text.STRICT.deserialize(value, Placeholder.unparsed("player", "x"));
            if (!sub.isEmpty()) Text.STRICT.deserialize(sub, Placeholder.unparsed("player", "x"));
        } catch (RuntimeException ex) {
            l().send(s, "cosa-invalid-format");
            return;
        }
        long price = Long.parseLong(a[3]);
        Cosmetics.Item it = new Cosmetics.Item(t, id, a[2], value, sub, price, t.icon,
                price >= 2000 ? "legendary" : price >= 1000 ? "epic" : price >= 500 ? "rare" : "common", "", true);
        if (!plugin.cosmetics().addAll(t, List.of(it))) {
            l().send(s, "cosa-save-failed");
            return;
        }
        l().send(s, "cosa-added", Placeholder.unparsed("id", id), Placeholder.unparsed("type", t.id));
    }

    private void toggle(CommandSender s, String[] a) {
        CType t = a.length > 2 ? CType.parse(a[1]) : null;
        if (t == null) {
            l().sendFmt(s, "help-admin");
            return;
        }
        Boolean now = plugin.cosmetics().toggle(t, a[2]);
        if (now == null) l().send(s, "cos-unknown");
        else {
            l().send(s, "cosa-toggled", Placeholder.unparsed("id", a[2]), Placeholder.parsed("state", l().raw(now ? "state-on" : "state-off")));
            for (Player p : Bukkit.getOnlinePlayers()) {
                plugin.cosmetics().sanitize(p, plugin.store().of(p));
                plugin.bridge().refresh(p);
            }
        }
    }

    private void giveTakeTest(CommandSender s, String[] a, String sub) {
        Cosmetics c = plugin.cosmetics();
        CType t = a.length > 3 ? CType.parse(a[2]) : null;
        if (t == null) {
            l().sendFmt(s, "help-admin");
            return;
        }
        Store.Target target = plugin.store().target(a[1]);
        if (target == null) {
            l().send(s, "player-not-found");
            return;
        }
        Cosmetics.Item it = c.get(t, a[3]);
        if (it == null) {
            l().send(s, "cos-unknown");
            return;
        }
        Store.PData d = plugin.store().get(target.id());
        switch (sub) {
            case "give" -> {
                if (d.owned.add(it.key())) d.serials.put(it.key(), plugin.store().serial(it.key()) + 1);
                d.name = target.name();
                plugin.store().touch();
                l().send(s, "cosa-given", Placeholder.unparsed("id", it.id()), Placeholder.unparsed("player", target.name()));
                if (target.online() != null) {
                    l().send(target.online(), "cosa-received", Placeholder.component("item", c.render(it, target.name())));
                }
            }
            case "take" -> {
                d.owned.remove(it.key());
                d.testing.remove(it.key());
                if (it.id().equals(d.equipped.get(t.id))) d.equipped.remove(t.id);
                plugin.store().touch();
                if (target.online() != null) plugin.bridge().refresh(target.online());
                l().send(s, "cosa-taken", Placeholder.unparsed("id", it.id()), Placeholder.unparsed("player", target.name()));
            }
            default -> {
                Player online = target.online();
                if (online == null) {
                    l().send(s, "player-not-found");
                    return;
                }
                d.testing.add(it.key());
                c.equip(online, it);
                c.preview(online, it);
                l().send(s, "cosa-test", Placeholder.unparsed("id", it.id()), Placeholder.unparsed("player", online.getName()));
            }
        }
    }

    private void reset(CommandSender s, String[] a) {
        if (a.length < 2) {
            l().sendFmt(s, "help-admin");
            return;
        }
        Store.Target t = plugin.store().target(a[1]);
        if (t == null) {
            l().send(s, "player-not-found");
            return;
        }
        Store.PData d = plugin.store().get(t.id());
        d.owned.clear();
        d.equipped.clear();
        d.loadouts.clear();
        d.testing.clear();
        plugin.store().touch();
        if (t.online() != null) plugin.bridge().refresh(t.online());
        l().send(s, "cosa-reset", Placeholder.unparsed("player", t.name()));
    }

    private void quick(CommandSender s, String[] a) {
        QuickSetup q = plugin.quick();
        if (a.length < 2) {
            l().sendFmt(s, "quick-usage");
            return;
        }
        if (a[1].equalsIgnoreCase("scan")) {
            Map<CType, Integer> r = q.scan();
            int total = r.values().stream().mapToInt(Integer::intValue).sum();
            l().send(s, "quick-scan-done", Placeholder.unparsed("count", String.valueOf(total)));
            return;
        }
        CType type = CType.parse(a[1]);
        if (type == null) {
            l().send(s, "quick-invalid-type");
            return;
        }
        if (a.length == 2) {
            if (s instanceof Player p) {
                plugin.events().ask(p, type);
                l().sendFmt(p, type.message ? "prompt-quick-msg" : "prompt-quick-name",
                        Placeholder.unparsed("type", Styler.plain(l().raw("type-" + type.id), 30)));
            } else {
                l().sendFmt(s, "quick-usage");
            }
            return;
        }
        int n = q.apply(type, QuickSetup.split(type, String.join(" ", Arrays.copyOfRange(a, 2, a.length))));
        l().send(s, "quick-done", Placeholder.unparsed("count", String.valueOf(Math.max(0, n))), Placeholder.unparsed("type", type.id));
    }

    private void imp(CommandSender s) {
        Importer.Result r = Importer.run(plugin);
        if (!r.found()) {
            l().send(s, "import-none");
            return;
        }
        l().send(s, "import-done", Placeholder.unparsed("items", String.valueOf(r.items())),
                Placeholder.unparsed("players", String.valueOf(r.players())), Placeholder.unparsed("owned", String.valueOf(r.owned())));
        for (Player p : Bukkit.getOnlinePlayers()) {
            plugin.cosmetics().sanitize(p, plugin.store().of(p));
            plugin.bridge().refresh(p);
        }
    }

    /** Monedas internas: solo funcionan cuando currency.type es internal (o auto sin otra economía). */
    private void coins(CommandSender s, String[] a) {
        if (a.length < 3) {
            l().sendFmt(s, "coins-usage");
            return;
        }
        if (plugin.money().mode() != Money.Mode.INTERNAL) {
            l().send(s, "coins-not-internal", Placeholder.unparsed("currency", plugin.money().describe()));
            return;
        }
        String sub = a[1].toLowerCase(Locale.ROOT);
        Store.Target t = plugin.store().target(a[2]);
        if (t == null) {
            l().send(s, "player-not-found");
            return;
        }
        Store.PData d = plugin.store().get(t.id());
        if (sub.equals("balance")) {
            l().send(s, "coins-balance-other", Placeholder.unparsed("player", t.name()), Placeholder.unparsed("coins", plugin.money().fmt(d.coins)));
            return;
        }
        if (a.length < 4 || !a[3].matches("\\d{1,12}")) {
            l().sendFmt(s, "coins-usage");
            return;
        }
        long amount = Long.parseLong(a[3]);
        synchronized (d) {
            switch (sub) {
                case "give" -> d.coins = d.coins > Long.MAX_VALUE - amount ? Long.MAX_VALUE : d.coins + amount;
                case "take" -> d.coins = Math.max(0, d.coins - amount);
                case "set" -> d.coins = amount;
                default -> {
                    l().sendFmt(s, "coins-usage");
                    return;
                }
            }
        }
        d.name = t.name();
        plugin.store().touch();
        l().send(s, "coins-changed", Placeholder.unparsed("player", t.name()), Placeholder.unparsed("coins", plugin.money().fmt(d.coins)));
    }

    // ------------------------------------------------------------ tab

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        List<String> out = new ArrayList<>();
        if (!s.hasPermission("sourcecosmetics.admin")) return out;
        Cosmetics c = plugin.cosmetics();
        if (a.length == 1) {
            out.addAll(SUBS);
        } else {
            String sub = a[0].toLowerCase(Locale.ROOT);
            boolean player = sub.equals("give") || sub.equals("take") || sub.equals("test") || sub.equals("reset");
            if (sub.equals("coins")) {
                if (a.length == 2) out.addAll(List.of("give", "take", "set", "balance"));
                else if (a.length == 3) for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
            } else if (sub.equals("quick") && a.length == 2) {
                out.add("scan");
                for (CType t : CType.values()) out.add(t.id);
            } else if (a.length == 2) {
                if (player) for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
                else if (!sub.equals("reload") && !sub.equals("info") && !sub.equals("check") && !sub.equals("import")) {
                    for (CType t : CType.values()) out.add(t.id);
                }
            } else if (a.length == 3 && player && !sub.equals("reset")) {
                for (CType t : CType.values()) out.add(t.id);
            } else if (c != null) {
                CType t = CType.parse(a[player ? 2 : 1]);
                boolean idSlot = player ? a.length == 4 : (a.length == 3 && (sub.equals("remove") || sub.equals("price") || sub.equals("toggle")));
                if (t != null && idSlot) for (Cosmetics.Item it : c.list(t, false)) out.add(it.id());
            }
        }
        String last = a.length == 0 ? "" : a[a.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(o -> !o.toLowerCase(Locale.ROOT).startsWith(last));
        return out;
    }
}
