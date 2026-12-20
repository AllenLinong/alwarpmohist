package net.momirealms.craftengine.core.item.processor;
import net.momirealms.craftengine.core.item.Item;
import net.momirealms.craftengine.core.item.ItemBuildContext;
import org.bukkit.Bukkit;
import org.bukkit.inventory.meta.SkullMeta;
import net.momirealms.craftengine.libraries.nbt.CompoundTag;
public final class ProfileProcessor implements ItemProcessor {
    public static int prepared;
    public static int applied;
    public Item prepareNetworkItem(Item item, ItemBuildContext context, CompoundTag data) {
        prepared++;
        return item;
    }
    public Item apply(Item item, ItemBuildContext context) {
        applied++;
        SkullMeta meta = (SkullMeta) item.getBukkitItem().getItemMeta();
        meta.setOwnerProfile(Bukkit.createPlayerProfile(null, "Viewer"));
        item.getBukkitItem().setItemMeta(meta);
        return item;
    }
}
