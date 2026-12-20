package net.momirealms.craftengine.core.item.processor;
import net.momirealms.craftengine.core.item.ItemBuildContext;
import net.momirealms.craftengine.core.item.network.NetworkItemBuildContext;
import net.momirealms.sparrow.nbt.CompoundTag;
import org.bukkit.Bukkit;
import org.bukkit.inventory.meta.SkullMeta;
public final class ProfileProcessor implements ItemProcessor {
    public static int prepared;
    public static int applied;
    public void prepareNetworkItem(NetworkItemBuildContext context, CompoundTag data) { prepared++; }
    public void apply(ItemBuildContext context) {
        applied++;
        SkullMeta meta = (SkullMeta) context.item().getBukkitItem().getItemMeta();
        meta.setOwnerProfile(Bukkit.createPlayerProfile(null, "Viewer"));
        context.item().getBukkitItem().setItemMeta(meta);
    }
}
