package net.momirealms.craftengine.core.item.network;
import net.momirealms.craftengine.core.item.ItemBuildContext;
import net.momirealms.craftengine.core.entity.player.Player;
import net.momirealms.craftengine.core.plugin.context.ContextHolder;
public final class NetworkItemBuildContext extends ItemBuildContext {
    public static NetworkItemBuildContext of(Player player, ContextHolder.Builder builder) {
        NetworkItemBuildContext context = new NetworkItemBuildContext(); context.values = builder.values; return context;
    }
}
