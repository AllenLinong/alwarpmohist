package net.momirealms.craftengine.bukkit.api;
import java.util.Optional;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import net.momirealms.craftengine.core.item.Item;
import net.momirealms.craftengine.core.item.ItemBuildContext;
import net.momirealms.craftengine.core.item.processor.ItemProcessor;
import net.momirealms.craftengine.core.item.processor.ProfileProcessor;
public final class BukkitAdaptor {
    public static boolean fail;
    public static boolean failDuringApply;
    public static int removed;
    public static ItemStack template;
    public static final List<String> renderedOwners = new ArrayList<>();
    public static Item adapt(ItemStack stack) {
        if (fail) throw new IllegalStateException("Simulated incompatible CE API");
        return new Wrapped(stack);
    }
    public static final class Wrapped implements Item {
        private final ItemStack stack;
        public Wrapped(ItemStack stack) { this.stack = stack; }
        public Optional<?> getDefinition() { return Optional.of(new Definition()); }
        public ItemStack getBukkitItem() { return stack; }
        public Item setJavaTag(Object value, Object... path) { return this; }
        public boolean removeTag(Object... path) { removed++; return true; }
    }
    public static final class Definition {
        public ItemProcessor[] clientBoundProcessors() { return new ItemProcessor[]{new ProfileProcessor(), new ModelProcessor()}; }
        public ItemStack buildBukkitItem(ItemBuildContext context, int amount) { return template.clone(); }
    }
    public static final class ModelProcessor implements ItemProcessor {
        public void apply(ItemBuildContext context) {
            renderedOwners.add((String) context.values.get("player.name"));
            ItemStack stack = context.item().getBukkitItem().clone();
            ItemMeta meta = stack.getItemMeta();
            meta.setCustomModelData(77);
            stack.setItemMeta(meta);
            context.setItem(new Wrapped(stack));
            if (failDuringApply) throw new IllegalStateException("Simulated processor failure");
        }
    }
}
