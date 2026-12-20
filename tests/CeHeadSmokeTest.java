import com.alwarp.util.ItemUtil;
import net.momirealms.craftengine.bukkit.api.BukkitAdaptor;
import net.momirealms.craftengine.core.item.processor.ProfileProcessor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Server;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.bukkit.profile.PlayerProfile;
import org.bukkit.profile.PlayerTextures;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class CeHeadSmokeTest {
    public static void main(String[] args) throws Exception {
        PluginManager plugins = proxy(PluginManager.class, (method, values) -> switch (method) {
            case "isPluginEnabled" -> "CraftEngine".equals(values[0]);
            case "getPlugins" -> new Plugin[0];
            default -> null;
        });
        Server server = proxy(Server.class, (method, values) -> switch (method) {
            case "getPluginManager" -> plugins;
            case "createPlayerProfile" -> profile((UUID) values[0], (String) values[1]);
            default -> null;
        });
        var field = Bukkit.class.getDeclaredField("server");
        field.setAccessible(true);
        Object previous = field.get(null);
        field.set(null, server);
        try {
            BukkitAdaptor.template = new Head(meta(new HashMap<>()));
            ItemStack alice = build("ce:default:gui_head_size_1", "Alice");
            ItemStack bob = build("craftengine:default:gui_head_size_1", "Bob");
            equal(Material.PLAYER_HEAD, alice.getType());
            equal("Alice", ((SkullMeta) alice.getItemMeta()).getOwnerProfile().getName());
            equal("Bob", ((SkullMeta) bob.getItemMeta()).getOwnerProfile().getName());
            equal(77, alice.getItemMeta().getCustomModelData());
            equal(77, bob.getItemMeta().getCustomModelData());
            equal(4, BukkitAdaptor.removed);
            equal("Alice", ((SkullMeta) alice.getItemMeta()).getOwnerProfile().getName());
            equal(List.of("Alice", "Bob"), BukkitAdaptor.renderedOwners);
            equal(0, ProfileProcessor.prepared);
            equal(0, ProfileProcessor.applied);

            BukkitAdaptor.fail = true;
            int removedBeforeFailure = BukkitAdaptor.removed;
            same(alice, ItemUtil.freezeCraftEngineClientDisplay(alice, Map.of("player.name", "Alice")));
            equal(removedBeforeFailure, BukkitAdaptor.removed);
            BukkitAdaptor.fail = false;

            Head unchanged = new Head(meta(new HashMap<>(Map.of("model", 5))));
            BukkitAdaptor.failDuringApply = true;
            same(unchanged, ItemUtil.freezeCraftEngineClientDisplay(unchanged, Map.of("player.name", "Alice")));
            equal(5, unchanged.getItemMeta().getCustomModelData());
            equal(removedBeforeFailure, BukkitAdaptor.removed);
            BukkitAdaptor.failDuringApply = false;

            Head offline = new Head(meta(new HashMap<>()));
            UUID owner = UUID.randomUUID();
            equal(false, ItemUtil.applyPlayerHeadOwner(offline, owner, "OfflineOwner"));
            PlayerProfile pending = ((SkullMeta) offline.getItemMeta()).getOwnerProfile();
            equal(owner, pending.getUniqueId());
            equal("OfflineOwner", pending.getName());
            equal(false, ItemUtil.applyPlayerHeadOwner(offline, null, "OfflineOwner"));

            PlayerProfile viewer = texturedProfile(UUID.randomUUID(), "Viewer");
            Head wrongOwner = new Head(meta(new HashMap<>(Map.of("profile", viewer))));
            equal(false, ItemUtil.applyPlayerHeadOwner(wrongOwner, owner, "OfflineOwner"));
            equal(owner, ((SkullMeta) wrongOwner.getItemMeta()).getOwnerProfile().getUniqueId());
            equal("OfflineOwner", ((SkullMeta) wrongOwner.getItemMeta()).getOwnerProfile().getName());

            PlayerProfile correctOwner = texturedProfile(owner, "OfflineOwner");
            Head sameOwner = new Head(meta(new HashMap<>(Map.of("profile", correctOwner))));
            equal(true, ItemUtil.applyPlayerHeadOwner(sameOwner, owner, "OfflineOwner"));
            same(correctOwner, ((SkullMeta) sameOwner.getItemMeta()).getOwnerProfile());
            System.out.println("CE head references, owner profiles, profile processor isolation, model data, failure fallback and offline profiles passed");
        } finally { field.set(null, previous); }
    }

    private static ItemStack build(String reference, String owner) {
        Map<String, String> arguments = Map.of("player.name", owner);
        ItemStack item = ItemUtil.buildItem(reference, null, null, null, null, null, arguments);
        item = ItemUtil.freezeCraftEngineClientDisplay(item, arguments);
        ItemUtil.applyPlayerHeadOwner(item, UUID.nameUUIDFromBytes(owner.getBytes(java.nio.charset.StandardCharsets.UTF_8)), owner);
        return item;
    }

    public static final class Head extends ItemStack {
        private ItemMeta meta;
        Head(ItemMeta meta) { this.meta = meta; }
        @Override public Material getType() { return Material.PLAYER_HEAD; }
        @Override public boolean hasItemMeta() { return true; }
        @Override public ItemMeta getItemMeta() { return meta.clone(); }
        @Override public boolean setItemMeta(ItemMeta value) { meta = value.clone(); return true; }
        @Override public Head clone() { return new Head(meta.clone()); }
    }

    private static SkullMeta meta(Map<String, Object> state) {
        PersistentDataContainer data = proxy(PersistentDataContainer.class, (method, values) -> switch (method) {
            case "getKeys" -> Set.of();
            default -> null;
        });
        return proxy(SkullMeta.class, (method, values) -> switch (method) {
            case "clone" -> meta(new HashMap<>(state));
            case "getPersistentDataContainer" -> data;
            case "getOwnerProfile" -> state.get("profile");
            case "setOwnerProfile" -> { state.put("profile", values[0]); yield null; }
            case "getCustomModelData" -> state.get("model");
            case "setCustomModelData" -> { state.put("model", values[0]); yield null; }
            default -> null;
        });
    }

    private static PlayerProfile profile(UUID uuid, String name) {
        return proxy(PlayerProfile.class, (method, values) -> switch (method) {
            case "getUniqueId" -> uuid;
            case "getName" -> name;
            default -> null;
        });
    }

    private static PlayerProfile texturedProfile(UUID uuid, String name) throws Exception {
        java.net.URL skin = java.net.URI.create("https://textures.minecraft.net/texture/test").toURL();
        PlayerTextures textures = proxy(PlayerTextures.class, (method, values) -> switch (method) {
            case "getSkin" -> skin;
            default -> null;
        });
        return proxy(PlayerProfile.class, (method, values) -> switch (method) {
            case "getUniqueId" -> uuid;
            case "getName" -> name;
            case "getTextures" -> textures;
            default -> null;
        });
    }

    private interface Handler { Object call(String method, Object[] values); }

    private static <T> T proxy(Class<T> type, Handler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (instance, method, values) -> handler.call(method.getName(), values)));
    }

    private static void equal(Object expected, Object actual) {
        if (!java.util.Objects.equals(expected, actual)) throw new AssertionError("Expected " + expected + ", got " + actual);
    }

    private static void same(Object expected, Object actual) {
        if (expected != actual) throw new AssertionError("Failed conversion must keep the original CE item");
    }
}
