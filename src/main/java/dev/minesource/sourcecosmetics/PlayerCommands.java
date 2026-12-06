package dev.minesource.sourcecosmetics;

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** /cosmetics (tienda) y atajos por tipo: /prefix /tag /namecolor /chatcolor /joinmsg /quitmsg /jointitle. */
final class PlayerCommands implements TabExecutor {

    private final SourceCosmetics plugin;

    PlayerCommands(SourceCosmetics plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (!(s instanceof Player p)) {
            plugin.lang().send(s, "only-players");
            return true;
        }
        if (!p.hasPermission("sourcecosmetics.use")) {
            plugin.lang().send(p, "no-permission");
            return true;
        }
        if (plugin.cosmetics() == null) {
            plugin.lang().send(p, "module-disabled");
            return true;
        }
        String name = cmd.getName().toLowerCase(Locale.ROOT);
        if (name.equals("cosmetics")) {
            CType t = a.length > 0 ? CType.parse(a[0]) : null;
            if (t == null) plugin.shop().openShop(p);
            else plugin.shop().openCategory(p, t, 0);
        } else {
            CType t = CType.parse(name);
            if (t != null) typeCommand(p, t, a);
        }
        return true;
    }

    /** Sin argumentos abre la categoría; con id equipa; "off" quita; "buy id" compra. */
    private void typeCommand(Player p, CType type, String[] a) {
        Cosmetics c = plugin.cosmetics();
        Lang l = plugin.lang();
        if (a.length == 0) {
            plugin.shop().openCategory(p, type, 0);
            return;
        }
        String first = a[0].toLowerCase(Locale.ROOT);
        if (first.equals("off") || first.equals("none") || first.equals("remove") || first.equals("quitar")) {
            c.unequip(p, type);
            l.send(p, "cos-unequipped");
            return;
        }
        boolean buy = first.equals("buy") || first.equals("comprar");
        if (buy && a.length < 2) {
            l.send(p, "cos-type-usage", Placeholder.unparsed("cmd", type.id));
            return;
        }
        Cosmetics.Item it = c.get(type, buy ? a[1] : a[0]);
        if (it == null || !it.enabled()) {
            l.send(p, "cos-unknown");
            return;
        }
        Store.PData d = plugin.store().of(p);
        if (c.owns(p, d, it)) {
            if (!c.equip(p, it)) {
                l.send(p, "cos-disabled");
                return;
            }
            l.send(p, "cos-equipped", Placeholder.component("item", c.render(it, p.getName())));
        } else if (buy) {
            plugin.shop().buy(p, it);
        } else {
            l.send(p, "cos-not-owned", Placeholder.unparsed("cmd", type.id + " buy " + it.id()));
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        String name = cmd.getName().toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        CType type = CType.parse(name);
        Cosmetics c = plugin.cosmetics();
        if (name.equals("cosmetics") && a.length == 1) {
            for (CType t : CType.values()) out.add(t.id);
        } else if (type != null && c != null) {
            if (a.length == 1) {
                out.addAll(List.of("off", "buy"));
                for (Cosmetics.Item it : c.list(type, true)) out.add(it.id());
            } else if (a.length == 2 && a[0].equalsIgnoreCase("buy")) {
                for (Cosmetics.Item it : c.list(type, true)) out.add(it.id());
            }
        }
        String last = a.length == 0 ? "" : a[a.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(o -> !o.toLowerCase(Locale.ROOT).startsWith(last));
        return out;
    }
}
