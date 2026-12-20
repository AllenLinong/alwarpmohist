package net.momirealms.craftengine.bukkit.api;
public final class CraftEngineItems {
    public static BukkitAdaptor.Definition byId(String id) {
        return "default:gui_head_size_1".equals(id) ? new BukkitAdaptor.Definition() : null;
    }
}
