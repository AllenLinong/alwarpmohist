import com.alwarp.util.MessageUtil;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.configuration.file.YamlConfiguration;

public class HexColorSmokeTest {
    private static final String HEX = "§x§1§2§a§b§e§f";

    public static void main(String[] args) throws Exception {
        if (!MessageUtil.isAdventureAvailable()) throw new AssertionError("Adventure unavailable");
        if (MessageUtil.deserialize("<green>你好") == null) {
            throw new AssertionError("Adventure deserialization must not silently fall back");
        }
        for (String prefix : new String[] {
                "&#12AbEf", "§#12AbEf", "&x&1&2&A&B&E&F", "§x§1§2§A§B§E§F", "<#12AbEf>"
        }) {
            String rendered = MessageUtil.colorize(prefix + "你好");
            contains(rendered.toLowerCase(java.util.Locale.ROOT), HEX + "你好");
            String repeated = MessageUtil.colorize(rendered);
            contains(repeated.toLowerCase(java.util.Locale.ROOT), HEX + "你好");
            equal("你好", plain(repeated));
        }
        contains(MessageUtil.mmToLegacy("<#12abef>你好"), HEX + "你好");
        String mixed = MessageUtil.colorize("&a前缀 <#12abef>你好</#12abef> &l粗体");
        contains(mixed, HEX + "你好");
        equal("前缀 你好 粗体", plain(mixed));
        contains(MessageUtil.mmToLegacy("&#12abef你好"), HEX + "你好");
        contains(MessageUtil.colorize("&a<bold>粗体</bold>"), "粗体");
        equal("§r&#GGGGGG", MessageUtil.colorize("&#GGGGGG"));
        equal("§r&#12345", MessageUtil.colorize("&#12345"));
        equal("§r#12abef", MessageUtil.colorize("#12abef"));
        equal("§r§a绿色", MessageUtil.colorize("&a绿色"));
        equal("", MessageUtil.colorize(null));
        var fallback = MessageUtil.class.getDeclaredMethod("miniMessageToLegacyFallback", String.class);
        fallback.setAccessible(true);
        contains((String) fallback.invoke(null, "<green>绿色 <#12abef>你好"), "§a绿色 " + HEX + "你好");
        var config = new YamlConfiguration();
        config.set("prefix", "&#12abef前缀 ");
        config.set("test", "%prefix%<green>你好 %name%");
        var messages = new MessageUtil(config);
        String message = messages.get("test", "%name%", "&#12abef玩家");
        contains(message, HEX + "玩家");
        equal("前缀 你好 玩家", plain(message));
        System.out.println("HEX colors, mixed formats, RGB round trips and fallback passed");
    }

    private static String plain(String text) {
        return net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText()
                .serialize(LegacyComponentSerializer.legacySection().deserialize(text));
    }

    private static void contains(String actual, String expected) {
        if (!actual.contains(expected)) throw new AssertionError("Expected " + expected + " in " + actual);
    }

    private static void equal(String expected, String actual) {
        if (!expected.equals(actual)) throw new AssertionError("Expected " + expected + " but got " + actual);
    }
}
