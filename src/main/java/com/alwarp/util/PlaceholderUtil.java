package com.alwarp.util;

import com.alwarp.ALwarp;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

public final class PlaceholderUtil {
    private static final Pattern PAPI_PLACEHOLDER = Pattern.compile("%[A-Za-z0-9]+(?:_[^%\r\n]+)?%");
    private static Method setPlaceholdersMethod;
    private static boolean available;

    private PlaceholderUtil() {}

    public static void initialize(ALwarp plugin) {
        available = false;
        setPlaceholdersMethod = null;
        if (!Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) return;
        try {
            Class<?> api = Class.forName("me.clip.placeholderapi.PlaceholderAPI");
            setPlaceholdersMethod = api.getMethod("setPlaceholders", OfflinePlayer.class, String.class);
            available = true;
            plugin.getLogger().info("PlaceholderAPI menu placeholders enabled");
        } catch (ReflectiveOperationException | LinkageError e) {
            plugin.getLogger().warning("PlaceholderAPI API unavailable; menu placeholders disabled");
        }
    }

    public static RenderContext createContext(Player player) { return new RenderContext(player); }

    public static void applyToInventory(RenderContext context, Inventory inventory) {
        if (context == null || inventory == null || !available) return;
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            ItemStack item = inventory.getItem(slot);
            if (item == null || item.getType().isAir()) continue;
            ItemMeta meta = item.getItemMeta();
            if (meta == null) continue;
            boolean changed = false;
            if (meta.hasDisplayName() && containsPapiPlaceholder(meta.getDisplayName())) {
                meta.setDisplayName(MessageUtil.colorize(context.parse(meta.getDisplayName())));
                changed = true;
            }
            List<String> originalLore = meta.hasLore() ? meta.getLore() : null;
            if (originalLore != null && originalLore.stream().anyMatch(PlaceholderUtil::containsPapiPlaceholder)) {
                List<Object> lore = new ArrayList<>();
                List<String> legacyLore = new ArrayList<>();
                for (String line : originalLore) {
                    String parsed = containsPapiPlaceholder(line) ? context.parse(line) : line;
                    for (String splitLine : parsed.split("\\R", -1)) {
                        Object component = MessageUtil.deserialize(splitLine);
                        lore.add(component == null ? MessageUtil.colorize(splitLine) : component);
                        legacyLore.add(MessageUtil.colorize(splitLine));
                    }
                }
                if (!setComponentLore(meta, lore)) {
                    meta.setLore(legacyLore);
                }
                changed = true;
            }
            if (changed) item.setItemMeta(meta);
        }
    }

    private static boolean setComponentLore(ItemMeta meta, List<Object> lore) {
        try {
            for (Method method : meta.getClass().getMethods()) {
                if (method.getName().equals("lore") && method.getParameterCount() == 1
                        && List.class.isAssignableFrom(method.getParameterTypes()[0])) {
                    method.invoke(meta, lore);
                    return true;
                }
            }
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
        }
        return false;
    }

    public static boolean containsPapiPlaceholder(String text) {
        return text != null && text.indexOf('%') >= 0 && PAPI_PLACEHOLDER.matcher(text).find();
    }

    public static final class RenderContext {
        private final Player player;
        private final Map<String, String> cache = new HashMap<>();
        private RenderContext(Player player) { this.player = player; }
        public String parse(String text) {
            if (!available || player == null || !containsPapiPlaceholder(text)) return text;
            return cache.computeIfAbsent(text, this::parseUncached);
        }
        private String parseUncached(String text) {
            try {
                Object result = setPlaceholdersMethod.invoke(null, player, text);
                return result instanceof String parsed ? parsed : text;
            } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
                return text;
            }
        }
        public void clear() { cache.clear(); }
    }
}
