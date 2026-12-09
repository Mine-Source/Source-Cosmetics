package dev.minesource.sourcecosmetics;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.util.Locale;

/**
 * Moneda de la tienda. currency.type:
 * <ul>
 *   <li><b>auto</b>: Vault si hay una economía registrada; si no, monedas internas de SourceCosmetics.</li>
 *   <li><b>vault</b>: economía de Vault (Essentials, CMI, etc.).</li>
 *   <li><b>internal</b>: monedas propias de SourceCosmetics (/scosmetics coins give ...).</li>
 *   <li><b>command</b>: cualquier otro plugin: saldo por un placeholder y cobro por un comando de consola.</li>
 * </ul>
 * Vault se usa por reflexión: el plugin no depende de él para arrancar.
 */
final class Money {

    enum Mode { VAULT, INTERNAL, COMMAND }

    private final SourceCosmetics plugin;
    private Object vault;
    private Class<?> vaultEconomy;
    private Method has, balance, withdraw, deposit;

    Money(SourceCosmetics plugin) {
        this.plugin = plugin;
    }

    private String configured() {
        return java.util.Objects.toString(plugin.getConfig().getString("currency.type", "auto"), "auto").toLowerCase(Locale.ROOT);
    }

    private boolean vaultReady() {
        try {
            Plugin vaultPlugin = Bukkit.getPluginManager().getPlugin("Vault");
            if (vaultPlugin == null || !vaultPlugin.isEnabled()) {
                clearVaultProvider();
                return false;
            }

            // Load the API through Vault's classloader. The economy provider may be
            // replaced when SourceEconomy (or another economy plugin) reloads.
            Class<?> eco = Class.forName("net.milkbowl.vault.economy.Economy", false,
                    vaultPlugin.getClass().getClassLoader());
            RegisteredServiceProvider<?> rsp = Bukkit.getServicesManager().getRegistration(eco);
            Object provider = rsp == null ? null : rsp.getProvider();
            if (provider == null || !eco.isInstance(provider)) {
                clearVaultProvider();
                return false;
            }

            // Never retain a stale provider across service replacement/reload.
            if (provider != vault || eco != vaultEconomy) {
                has = eco.getMethod("has", OfflinePlayer.class, double.class);
                balance = eco.getMethod("getBalance", OfflinePlayer.class);
                withdraw = eco.getMethod("withdrawPlayer", OfflinePlayer.class, double.class);
                deposit = eco.getMethod("depositPlayer", OfflinePlayer.class, double.class);
                vaultEconomy = eco;
                vault = provider;
            }
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            clearVaultProvider();
            return false;
        }
    }

    private void clearVaultProvider() {
        vault = null;
        vaultEconomy = null;
        has = null;
        balance = null;
        withdraw = null;
        deposit = null;
    }

    Mode mode() {
        return switch (configured()) {
            case "vault" -> Mode.VAULT;
            case "internal" -> Mode.INTERNAL;
            case "command" -> Mode.COMMAND;
            default -> vaultReady() ? Mode.VAULT : Mode.INTERNAL;
        };
    }

    private String balancePlaceholder() {
        return java.util.Objects.toString(plugin.getConfig().getString("currency.command.balance-placeholder", ""), "");
    }

    private String withdrawCommand() {
        return java.util.Objects.toString(plugin.getConfig().getString("currency.command.withdraw", ""), "");
    }

    /** Nombre legible del origen del saldo (para /scosmetics info y check). */
    String describe() {
        return switch (mode()) {
            case VAULT -> "Vault";
            case INTERNAL -> "internal";
            case COMMAND -> "command (" + balancePlaceholder() + ")";
        };
    }

    /** true si la moneda elegida está lista para usarse (Poka-Yoke: se avisa en consola y en /scosmetics check). */
    String problem() {
        String c = configured();
        if (c.equals("vault") && !vaultReady()) return "currency.type es vault pero no hay economía de Vault activa.";
        if (mode() == Mode.COMMAND) {
            if (!plugin.papi()) return "currency.type command necesita PlaceholderAPI.";
            if (balancePlaceholder().isBlank()) return "currency.command.balance-placeholder está vacío.";
            String w = withdrawCommand();
            if (w.isBlank() || !w.contains("%player%") || !w.contains("%amount%")) {
                return "currency.command.withdraw debe contener %player% y %amount%.";
            }
            String refund = java.util.Objects.toString(plugin.getConfig().getString("currency.command.deposit", ""), "");
            if (!refund.isBlank() && (!refund.contains("%player%") || !refund.contains("%amount%"))) {
                return "currency.command.deposit, si se configura, debe contener %player% y %amount%.";
            }
        }
        return null;
    }

    long balance(Player p) {
        switch (mode()) {
            case VAULT -> {
                if (vaultReady()) {
                    try {
                        return safeAmount((Number) balance.invoke(vault, p));
                    } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
                        return 0;
                    }
                }
                return 0;
            }
            case COMMAND -> {
                return commandBalance(p);
            }
            default -> {
                return plugin.store().of(p).coins;
            }
        }
    }

    private long commandBalance(Player p) {
        if (!plugin.papi()) return 0;
        String ph = balancePlaceholder();
        if (ph.isBlank()) return 0;
        try {
            String res = PapiHook.apply(p, ph).replaceAll("[^0-9.,-]", "").replace(",", "");
            if (res.isBlank() || res.equals(".") || res.equals("-") || res.equals("-.") ) return 0;
            return safeAmount(new BigDecimal(res));
        } catch (RuntimeException ex) {
            return 0;
        }
    }

    private static long safeAmount(Number number) {
        if (number == null) return 0;
        double value = number.doubleValue();
        if (!Double.isFinite(value) || value <= 0) return 0;
        return value >= Long.MAX_VALUE ? Long.MAX_VALUE : (long) value;
    }

    private static long safeAmount(BigDecimal value) {
        if (value == null || value.signum() <= 0) return 0;
        if (value.compareTo(BigDecimal.valueOf(Long.MAX_VALUE)) >= 0) return Long.MAX_VALUE;
        return value.longValue();
    }

    /** Cobra; false si no alcanza o si el cobro no se pudo confirmar. */
    boolean withdraw(Player p, long amount) {
        if (amount == 0) return true;
        if (amount < 0 || amount > 9_000_000_000_000_000L) return false;
        switch (mode()) {
            case VAULT -> {
                if (!vaultReady()) return false;
                try {
                    if (!(Boolean) has.invoke(vault, p, (double) amount)) return false;
                    Object res = withdraw.invoke(vault, p, (double) amount);
                    return (Boolean) res.getClass().getMethod("transactionSuccess").invoke(res);
                } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
                    plugin.getLogger().warning("Vault falló al cobrar: " + ex);
                    return false;
                }
            }
            case COMMAND -> {
                long before = commandBalance(p);
                if (before < amount) return false;
                String cmd = withdrawCommand().replace("%player%", p.getName()).replace("%amount%", String.valueOf(amount));
                if (cmd.startsWith("/")) cmd = cmd.substring(1);
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
                // El cambio debe ser exacto. Una retirada parcial o excesiva nunca debe
                // convertirse en una compra válida.
                long after = commandBalance(p);
                long expected = before - amount;
                if (after != expected) {
                    if (after < before) {
                        String refund = plugin.getConfig().getString("currency.command.deposit", "");
                        if (!refund.isBlank()) {
                            long charged = before - after;
                            String refundCommand = refund.replace("%player%", p.getName()).replace("%amount%", String.valueOf(charged));
                            Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                                    refundCommand.startsWith("/") ? refundCommand.substring(1) : refundCommand);
                            if (commandBalance(p) != before) {
                                plugin.getLogger().severe("No se pudo verificar el reembolso de una compra fallida para " + p.getName() + ".");
                            }
                        } else {
                            plugin.getLogger().severe("El comando de cobro modificó el saldo de forma distinta a la esperada y no hay currency.command.deposit para revertirlo. Jugador: " + p.getName());
                        }
                    }
                    plugin.getLogger().warning("Compra cancelada: el saldo no cambió exactamente en la cantidad solicitada. Revisa currency.command.withdraw.");
                    return false;
                }
                return true;
            }
            default -> {
                Store.PData d = plugin.store().of(p);
                synchronized (d) {
                    if (d.coins < amount) return false;
                    d.coins -= amount;
                }
                plugin.store().touch();
                return true;
            }
        }
    }

    /** Ingresa (solo vault / interna; en modo command usa currency.command.deposit si existe). */
    void deposit(Player p, long amount) {
        if (amount <= 0) return;
        switch (mode()) {
            case VAULT -> {
                if (!vaultReady()) return;
                try {
                    deposit.invoke(vault, p, (double) amount);
                } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
                    plugin.getLogger().warning("Vault falló al ingresar: " + ex);
                }
            }
            case COMMAND -> {
                String cmd = java.util.Objects.toString(plugin.getConfig().getString("currency.command.deposit", ""), "");
                if (cmd.isBlank()) return;
                cmd = cmd.replace("%player%", p.getName()).replace("%amount%", String.valueOf(amount));
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd.startsWith("/") ? cmd.substring(1) : cmd);
            }
            default -> {
                Store.PData d = plugin.store().of(p);
                synchronized (d) {
                    d.coins = d.coins > Long.MAX_VALUE - amount ? Long.MAX_VALUE : d.coins + amount;
                }
                plugin.store().touch();
            }
        }
    }

    String fmt(long amount) {
        return amount + " " + java.util.Objects.toString(plugin.getConfig().getString("currency.symbol", "⛁"), "⛁");
    }
}
