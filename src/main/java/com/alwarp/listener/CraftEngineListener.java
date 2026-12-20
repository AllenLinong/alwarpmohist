package com.alwarp.listener;

import com.alwarp.ALwarp;
import com.alwarp.util.ItemUtil;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

public final class CraftEngineListener {

    private static final String RELOAD_EVENT_CLASS =
            "net.momirealms.craftengine.bukkit.api.event.CraftEngineReloadEvent";

    private CraftEngineListener() {
    }

    @SuppressWarnings("unchecked")
    public static void register(ALwarp plugin) {
        try {
            Class<?> eventClass = Class.forName(RELOAD_EVENT_CLASS, false,
                    plugin.getServer().getPluginManager().getPlugin("CraftEngine").getClass().getClassLoader());
            if (!Event.class.isAssignableFrom(eventClass)) return;
            Listener listener = new Listener() {};
            plugin.getServer().getPluginManager().registerEvent(
                    (Class<? extends Event>) eventClass,
                    listener,
                    EventPriority.MONITOR,
                    (ignored, event) -> reloadCraftEngineItems(plugin),
                    plugin,
                    true
            );
        } catch (ClassNotFoundException | LinkageError ignored) {
        }
    }

    private static void reloadCraftEngineItems(ALwarp plugin) {
        ItemUtil.clearPluginItemCache();
        plugin.getScheduler().runTask(() -> {
            if (plugin.getShapeMenuManager() != null) {
                plugin.getShapeMenuManager().loadMenus();
            }
        });
    }
}
