package net.momirealms.craftengine.core.item;
import java.util.Map;
import net.momirealms.craftengine.core.entity.player.Player;
import net.momirealms.craftengine.core.plugin.context.ContextHolder;
public class ItemBuildContext {
    public Map<String, Object> values;
    protected Item item;
    public Item item() { return item; }
    public void setItem(Item value) { item = value; }
    public static ItemBuildContext of(Player player, ContextHolder.Builder builder) {
        ItemBuildContext context = new ItemBuildContext(); context.values = builder.values; return context;
    }
}
