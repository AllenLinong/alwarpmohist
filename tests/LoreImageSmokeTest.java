import com.alwarp.util.ItemUtil;
import com.alwarp.util.MessageUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

public class LoreImageSmokeTest {
    private static final String IMAGE = "<image:server_friend:right>";
    private static final String HEX = "§x§0§0§9§9§d§b";

    public static void main(String[] args) throws Exception {
        String input = "&f" + IMAGE + " <#0099DB>右键 <#0099DB>%favorite_action%";
        Object parsed = MessageUtil.deserialize(input);
        if (!(parsed instanceof Component component)) {
            throw new AssertionError("MiniMessage must deserialize through its public interface");
        }
        contains(PlainTextComponentSerializer.plainText().serialize(component), IMAGE + " 右键 %favorite_action%");
        String rendered = MessageUtil.colorize(input);
        contains(rendered, IMAGE);
        contains(rendered, HEX + "右键");
        contains(rendered, "%favorite_action%");

        var replace = ItemUtil.class.getDeclaredMethod("replacePlaceholderWithDefaultColor",
                String.class, String.class, String.class, String.class);
        replace.setAccessible(true);
        String replaced = (String) replace.invoke(null, rendered, "%favorite_action%", "取消收藏", "§f");
        var recolor = ItemUtil.class.getDeclaredMethod("colorizeIfNeeded", String.class);
        recolor.setAccessible(true);
        replaced = (String) recolor.invoke(null, replaced);
        contains(replaced, IMAGE);
        contains(replaced, "取消收藏");
        contains(MessageUtil.colorize(replaced), IMAGE);
        if (replaced.contains("%favorite_action%")) throw new AssertionError("Placeholder was not replaced");

        String favoriteTemplate = MessageUtil.colorize("&f" + IMAGE + " &7右键 %favorite_action%");
        for (String action : new String[]{"<#0099DB>收藏", "&#0099DB收藏", "§#0099DB收藏",
                "&x&0&0&9&9&D&B收藏", "<aqua>收藏</aqua>"}) {
            String favorite = (String) replace.invoke(null, favoriteTemplate, "%favorite_action%", action, "§f");
            favorite = (String) recolor.invoke(null, favorite);
            contains(favorite, IMAGE);
            contains(favorite, "收藏");
            if (favorite.contains("<#") || favorite.contains("&#") || favorite.contains("§#")
                    || favorite.contains("<aqua>")) throw new AssertionError("Unparsed action color: " + favorite);
            if (!action.startsWith("<aqua>")) contains(favorite.toLowerCase(java.util.Locale.ROOT), HEX + "收藏");
        }
        String alreadyColored = "§r" + HEX + "收藏";
        if (!alreadyColored.equals(recolor.invoke(null, alreadyColored))) throw new AssertionError("Legacy colors must stay unchanged");

        String legacy = "&f<image:custom_icon:leftclick>&6点击查看并管理你的地标";
        contains(MessageUtil.colorize(legacy), "<image:custom_icon:leftclick>");
        for (String color : new String[]{"<#0099DB>", "&#0099DB", "&x&0&0&9&9&D&B", "<aqua>"}) {
            contains(MessageUtil.colorize("&f" + IMAGE + color + "右键"), IMAGE);
        }

        var fallback = MessageUtil.class.getDeclaredMethod("miniMessageToLegacyFallback", String.class);
        fallback.setAccessible(true);
        String fallbackText = (String) fallback.invoke(null, "&f<shift:-2>" + IMAGE + " <#0099DB>右键 %favorite_action%");
        contains(fallbackText, "<shift:-2>" + IMAGE);
        contains(fallbackText, HEX + "右键");
        contains(fallbackText, "%favorite_action%");
        System.out.println("Lore images, HEX colors, placeholder replacements and fallback passed");
    }

    private static void contains(String actual, String expected) {
        if (!actual.contains(expected)) throw new AssertionError("Expected " + expected + " in " + actual);
    }
}
