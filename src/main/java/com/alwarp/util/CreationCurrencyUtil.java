package com.alwarp.util;

import com.alwarp.ALwarp;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;
import java.util.Locale;
import java.util.UUID;

public final class CreationCurrencyUtil {

    private CreationCurrencyUtil() {}

    public static String getCurrency(ALwarp plugin) {
        return normalize(plugin.getConfig().getString("economy.create_currency", "vault"));
    }

    public static String getDisplayName(ALwarp plugin) {
        String currency = getCurrency(plugin);
        String fallback = "playerpoints".equals(currency)
                ? plugin.localize("\u70b9\u5238", "points")
                : plugin.localize("\u91d1\u5e01", "coins");
        return plugin.getConfig().getString("economy.currency_names." + currency, fallback);
    }

    public static String formatCost(ALwarp plugin, double cost) {
        if ("playerpoints".equals(getCurrency(plugin))) {
            return String.valueOf((int) Math.ceil(Math.max(0.0, cost)));
        }
        return MessageUtil.formatDouble(Math.max(0.0, cost));
    }

    public static WithdrawResult withdraw(ALwarp plugin, Player player, double cost) {
        if (cost <= 0.0) return WithdrawResult.SUCCESS;

        if ("playerpoints".equals(getCurrency(plugin))) {
            int amount = (int) Math.ceil(cost);
            Object api = getPlayerPointsApi(plugin);
            if (api == null) return WithdrawResult.UNAVAILABLE;
            Integer balance = callInt(api, "look", player.getUniqueId());
            if (balance == null) return WithdrawResult.UNAVAILABLE;
            if (balance < amount) return WithdrawResult.INSUFFICIENT_FUNDS;
            return Boolean.TRUE.equals(callBoolean(api, "take", player.getUniqueId(), amount))
                    ? WithdrawResult.SUCCESS
                    : WithdrawResult.FAILED;
        }

        Economy economy = plugin.getEconomy();
        if (economy == null) return WithdrawResult.UNAVAILABLE;
        if (!economy.has(player, cost)) return WithdrawResult.INSUFFICIENT_FUNDS;
        return economy.withdrawPlayer(player, cost).transactionSuccess()
                ? WithdrawResult.SUCCESS
                : WithdrawResult.FAILED;
    }

    public static boolean refund(ALwarp plugin, Player player, double cost) {
        return refund(plugin, player, cost, getCurrency(plugin));
    }

    public static boolean refund(ALwarp plugin, Player player, double cost, String currency) {
        if (cost <= 0.0) return true;
        if ("playerpoints".equals(currency)) {
            Object api = getPlayerPointsApi(plugin);
            return api != null && Boolean.TRUE.equals(callBoolean(api, "give", player.getUniqueId(),
                    (int) Math.ceil(cost)));
        }
        Economy economy = plugin.getEconomy();
        return economy != null && economy.depositPlayer(player, cost).transactionSuccess();
    }

    private static String normalize(String currency) {
        if (currency == null) return "vault";
        String normalized = currency.trim().toLowerCase(Locale.ROOT);
        return switch (normalized) {
            case "points", "point", "playerpoint", "playerpoints", "pp", "\u70b9\u5238" -> "playerpoints";
            default -> "vault";
        };
    }

    private static Object getPlayerPointsApi(ALwarp plugin) {
        Plugin points = plugin.getServer().getPluginManager().getPlugin("PlayerPoints");
        if (points == null || !points.isEnabled()) return null;
        try {
            return points.getClass().getMethod("getAPI").invoke(points);
        } catch (ReflectiveOperationException ignored) {
            return null;
        }
    }

    private static Integer callInt(Object api, String methodName, UUID uuid) {
        try {
            Method method = api.getClass().getMethod(methodName, UUID.class);
            Object result = method.invoke(api, uuid);
            return result instanceof Number number ? number.intValue() : null;
        } catch (ReflectiveOperationException ignored) {
            return null;
        }
    }

    private static Boolean callBoolean(Object api, String methodName, UUID uuid, int amount) {
        try {
            Method method = api.getClass().getMethod(methodName, UUID.class, int.class);
            Object result = method.invoke(api, uuid, amount);
            return result instanceof Boolean value ? value : false;
        } catch (ReflectiveOperationException ignored) {
            return false;
        }
    }

    public enum WithdrawResult {
        SUCCESS,
        INSUFFICIENT_FUNDS,
        UNAVAILABLE,
        FAILED
    }
}
