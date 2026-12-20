package net.momirealms.craftengine.core.item;
import java.util.Optional;
import org.bukkit.inventory.ItemStack;
public interface Item {
    Optional<?> getDefinition();
    ItemStack getBukkitItem();
    Item setJavaTag(Object value, Object... path);
    boolean removeTag(Object... path);
}
