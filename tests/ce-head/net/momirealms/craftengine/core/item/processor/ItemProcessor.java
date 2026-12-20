package net.momirealms.craftengine.core.item.processor;
import net.momirealms.craftengine.core.item.Item;
import net.momirealms.craftengine.core.item.ItemBuildContext;
import net.momirealms.craftengine.libraries.nbt.CompoundTag;
public interface ItemProcessor {
    default Item prepareNetworkItem(Item item, ItemBuildContext context, CompoundTag data) { return item; }
    Item apply(Item item, ItemBuildContext context);
}
