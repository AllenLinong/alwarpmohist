import com.alwarp.util.PlaceholderUtil;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.Material;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

public class PlaceholderColorSmokeTest {
    public static String expand(OfflinePlayer player, String text) {
        return text.replace("%test_action%", "<#0099DB>收藏");
    }

    public static void main(String[] args) throws Exception {
        var available = PlaceholderUtil.class.getDeclaredField("available");
        available.setAccessible(true);
        var parser = PlaceholderUtil.class.getDeclaredField("setPlaceholdersMethod");
        parser.setAccessible(true);
        Object previousParser = parser.get(null);
        boolean previousAvailable = available.getBoolean(null);
        available.setBoolean(null, true);
        parser.set(null, PlaceholderColorSmokeTest.class.getMethod("expand", OfflinePlayer.class, String.class));
        try {
            Head item = new Head();
            Inventory inventory = proxy(Inventory.class, (method, values) -> switch (method) {
                case "getSize" -> 1;
                case "getItem" -> item;
                default -> null;
            });
            Player player = proxy(Player.class, (method, values) -> null);
            PlaceholderUtil.applyToInventory(PlaceholderUtil.createContext(player), inventory);
            String hex = "§x§0§0§9§9§d§b";
            if (!item.name.contains(hex + "收藏")) throw new AssertionError(item.name);
            String line = item.lore.get(0);
            if (!line.contains(hex + "收藏") || !line.contains("<image:server_friend:right>")) throw new AssertionError(line);
            if (line.contains("<#0099DB>") || line.contains("TextComponentImpl")) throw new AssertionError(line);
            System.out.println("PAPI name colors, Lore fallback colors and CE image preservation passed");
        } finally {
            parser.set(null, previousParser);
            available.setBoolean(null, previousAvailable);
        }
    }

    private static final class Head extends ItemStack {
        String name = "%test_action%";
        List<String> lore = new ArrayList<>(List.of("&f<image:server_friend:right> &7右键 %test_action%"));
        private final ItemMeta meta = proxy(ItemMeta.class, (method, values) -> switch (method) {
            case "hasDisplayName", "hasLore" -> true;
            case "getDisplayName" -> name;
            case "getLore" -> lore;
            case "setDisplayName" -> { name = (String) values[0]; yield null; }
            case "setLore" -> {
                lore = ((List<?>) values[0]).stream().map(String.class::cast).toList(); yield null;
            }
            case "lore" -> throw new UnsupportedOperationException("Simulated legacy ItemMeta");
            default -> null;
        });
        @Override public Material getType() { return Material.PLAYER_HEAD; }
        @Override public ItemMeta getItemMeta() { return meta; }
        @Override public boolean setItemMeta(ItemMeta value) { return true; }
    }

    private interface Handler { Object call(String method, Object[] values); }
    private static <T> T proxy(Class<T> type, Handler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (instance, method, values) -> handler.call(method.getName(), values)));
    }
}
