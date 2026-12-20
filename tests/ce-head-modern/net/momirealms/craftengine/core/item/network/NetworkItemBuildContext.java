package net.momirealms.craftengine.core.item.network;
import net.momirealms.craftengine.core.item.Item;
import net.momirealms.craftengine.core.item.ItemBuildContext;
import net.momirealms.craftengine.core.entity.player.Player;
import net.momirealms.craftengine.core.plugin.context.ContextHolder;
public final class NetworkItemBuildContext extends ItemBuildContext {
    public NetworkItemBuildContext(Player player, Item item, ContextHolder holder) {
        this.item = item;
        this.values = holder.values;
    }
    public static NetworkItemBuildContext of(Player player, Item item) {
        return new NetworkItemBuildContext(player, item, ContextHolder.builder().build());
    }
}
