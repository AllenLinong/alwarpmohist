package com.alwarp.util;

import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.ComponentBuilder;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.ChatColor;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 消息格式化工具。同时支持 & 传统颜色码和 MiniMessage 格式。
 *
 * MiniMessage 示例：
 *   <green>成功</green> <bold>粗体</bold>
 *   <hover:show_text:'<red>详情'>悬停查看</hover>
 *   <click:run_command:/help>点击执行命令</click>
 *
 * 传统格式示例：&a成功 &c&l错误
 */
public final class MessageUtil {

    private static final Object MINI = createAdventureSingleton(
            "net.kyori.adventure.text.minimessage.MiniMessage", "miniMessage");
    private static final Object LEGACY = createLegacySerializer();
    private static final Pattern HEX_COLOR = Pattern.compile("(?i)[&\u00a7]#([0-9a-f]{6})");
    private static final Pattern LEGACY_COLOR = Pattern.compile(
            "(?i)\u00a7x(?:\u00a7[0-9a-f]){6}|\u00a7[0-9a-fk-or]");
    private static final Map<String, String> MINI_LEGACY_TAGS = Map.ofEntries(
            Map.entry("black", "\u00a70"), Map.entry("dark_blue", "\u00a71"),
            Map.entry("dark_green", "\u00a72"), Map.entry("dark_aqua", "\u00a73"),
            Map.entry("dark_red", "\u00a74"), Map.entry("dark_purple", "\u00a75"),
            Map.entry("gold", "\u00a76"), Map.entry("gray", "\u00a77"),
            Map.entry("dark_gray", "\u00a78"), Map.entry("blue", "\u00a79"),
            Map.entry("green", "\u00a7a"), Map.entry("aqua", "\u00a7b"),
            Map.entry("red", "\u00a7c"), Map.entry("light_purple", "\u00a7d"),
            Map.entry("yellow", "\u00a7e"), Map.entry("white", "\u00a7f"),
            Map.entry("bold", "\u00a7l"), Map.entry("italic", "\u00a7o"),
            Map.entry("underlined", "\u00a7n"), Map.entry("underline", "\u00a7n"),
            Map.entry("strikethrough", "\u00a7m"), Map.entry("obfuscated", "\u00a7k"),
            Map.entry("reset", "\u00a7r")
    );

    private final FileConfiguration messages;
    private final String prefix;

    public MessageUtil(FileConfiguration messages) {
        this.messages = messages;
        this.prefix = colorize(messages.getString("prefix", "&8[&6玩家地标&8] &r"));
    }

    /** 获取格式化后的消息（用于 sendMessage）。 */
    public String get(String key) {
        String msg = messages.getString(key, "&cMissing message: " + key);
        return colorize(msg.replace("%prefix%", prefix));
    }

    /** 获取消息并替换占位符。 */
    public String get(String key, String... replacements) {
        String msg = get(key);
        for (int i = 0; i < replacements.length - 1; i += 2) {
            msg = msg.replace(replacements[i], replacements[i + 1]);
        }
        return colorize(msg);
    }

    /** 获取消息并替换一个占位符。 */
    public String get(String key, String placeholder, String value) {
        return colorize(get(key).replace(placeholder, value));
    }

    public String getPrefix() { return prefix; }

    public List<String> getList(String key) {
        return messages.getStringList(key).stream()
                .map(line -> colorize(line.replace("%prefix%", prefix)))
                .toList();
    }

    // ── 颜色处理 ──────────────────────────────────────────

    /**
     * 将文本转换为带颜色的 Legacy 字符串。
     * 支持 & 传统颜色码和 MiniMessage 两种格式，自动检测。
     * 前置 §r 关闭 MC 1.21+ 默认斜体。
     */
    public static String colorize(String text) {
        if (text == null) return "";
        // 检测是否包含 MiniMessage 标签
        if (isMiniMessage(text)) {
            return mmToLegacy(text);
        }
        return "§r" + translateHexColors(ChatColor.translateAlternateColorCodes('&', text));
    }

    /**
     * 解析 MiniMessage 文本为 Adventure Component（用于 sendMessage 等）。
     */
    public static Object deserialize(String mmText) {
        if (mmText == null || mmText.isEmpty() || MINI == null) return null;
        // 先把 & 码转为 MiniMessage 标签
        try {
            return Class.forName("net.kyori.adventure.text.minimessage.MiniMessage")
                    .getMethod("deserialize", Object.class)
                    .invoke(MINI, "<!italic>" + legacyToMiniMessage(mmText));
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return null;
        }
    }

    /**
     * MiniMessage → Legacy § 码（用于 ItemMeta displayName/Lore）。
     */
    public static String mmToLegacy(String mmText) {
        if (mmText == null || mmText.isEmpty()) return "";
        Object component = deserialize(mmText);
        if (component != null && LEGACY != null) {
            try {
                Class<?> serializerType = Class.forName("net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer");
                Class<?> componentType = Class.forName("net.kyori.adventure.text.Component");
                Object serialized = serializerType.getMethod("serialize", componentType).invoke(LEGACY, component);
                if (serialized != null) return "§r" + serialized;
            } catch (ReflectiveOperationException | LinkageError ignored) {
            }
        }
        return miniMessageToLegacyFallback(mmText);
    }

    /**
     * 向玩家发送 MiniMessage 格式的消息（无需经过 legacy 中转）。
     */
    public static void send(Player player, String mmText) {
        Object component = deserialize(mmText);
        if (component != null) {
            try {
                for (Method method : player.getClass().getMethods()) {
                    if (!"sendMessage".equals(method.getName()) || method.getParameterCount() != 1) continue;
                    if (!method.getParameterTypes()[0].isInstance(component)) continue;
                    method.invoke(player, component);
                    return;
                }
            } catch (ReflectiveOperationException | LinkageError ignored) {
            }
        }
        player.sendMessage(colorize(mmText));
    }

    public static boolean isAdventureAvailable() {
        return MINI != null && LEGACY != null;
    }

    private static Object createAdventureSingleton(String className, String factoryMethod) {
        try {
            Class<?> type = Class.forName(className);
            return type.getMethod(factoryMethod).invoke(null);
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return null;
        }
    }

    private static Object createLegacySerializer() {
        try {
            Class<?> type = Class.forName("net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer");
            Class<?> builderType = Class.forName("net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer$Builder");
            Object builder = type.getMethod("builder").invoke(null);
            builderType.getMethod("character", char.class).invoke(builder, '\u00a7');
            builderType.getMethod("hexColors").invoke(builder);
            builderType.getMethod("useUnusualXRepeatedCharacterHexFormat").invoke(builder);
            return builderType.getMethod("build").invoke(builder);
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return null;
        }
    }

    private static String miniMessageToLegacyFallback(String text) {
        String result = text;
        for (Map.Entry<String, String> entry : MINI_LEGACY_TAGS.entrySet()) {
            result = result.replaceAll("(?i)<" + entry.getKey() + ">", entry.getValue());
            result = result.replaceAll("(?i)</" + entry.getKey() + ">", "\u00a7r");
        }
        result = result.replaceAll("(?i)<#([0-9a-f]{6})>", "&#$1");
        result = result.replaceAll("(?i)</#[0-9a-f]{6}>", "\u00a7r");
        result = result.replaceAll("(?i)</?(?:hover|click|gradient|rainbow|transition|font|keybind|translatable)(?::[^>]*)?>", "");
        return "\u00a7r" + translateHexColors(ChatColor.translateAlternateColorCodes('&', result));
    }

    private static String translateHexColors(String text) {
        Matcher matcher = HEX_COLOR.matcher(text);
        StringBuilder result = new StringBuilder(text.length());
        while (matcher.find()) {
            StringBuilder color = new StringBuilder("\u00a7x");
            for (char digit : matcher.group(1).toLowerCase(Locale.ROOT).toCharArray()) {
                color.append('\u00a7').append(digit);
            }
            matcher.appendReplacement(result, Matcher.quoteReplacement(color.toString()));
        }
        matcher.appendTail(result);
        return result.toString();
    }

    /** Sends a confirmation prompt with clickable chat actions. */
    public void sendConfirmation(Player player, String promptKey,
                                 String confirmCommand, String confirmHoverKey,
                                 String cancelCommand, String cancelHoverKey,
                                 String... replacements) {
        player.sendMessage(get(promptKey, replacements));
        sendClickableActions(player,
                getUsableMessage("confirm_button", "&a[确认]"), confirmCommand,
                getUsableMessage(confirmHoverKey, "&7Click to confirm, or type confirm"),
                getUsableMessage("cancel_button", "&c[取消]"), cancelCommand,
                getUsableMessage(cancelHoverKey, "&7Click to cancel, or type Q/cancel"));
    }

    public void sendChatCancel(Player player, String command) {
        TextComponent button = new TextComponent(TextComponent.fromLegacyText(get("cancel_button")));
        button.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command));
        button.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                new ComponentBuilder(get("chat_input_cancel_hover")).create()));
        TextComponent message = new TextComponent(TextComponent.fromLegacyText(prefix));
        message.addExtra(button);
        player.spigot().sendMessage(message);
    }

    public void sendClickableActions(Player player,
                                     String confirmText, String confirmCommand, String confirmHover,
                                     String cancelText, String cancelCommand, String cancelHover) {
        BaseComponent[] prefixComponents = TextComponent.fromLegacyText(prefix);
        TextComponent confirm = new TextComponent(TextComponent.fromLegacyText(confirmText));
        confirm.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, confirmCommand));
        confirm.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                new ComponentBuilder(confirmHover).create()));

        TextComponent cancel = new TextComponent(TextComponent.fromLegacyText(cancelText));
        cancel.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, cancelCommand));
        cancel.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                new ComponentBuilder(cancelHover).create()));

        BaseComponent separator = new TextComponent(" §8丨 ");
        BaseComponent[] message = new BaseComponent[prefixComponents.length + 3];
        System.arraycopy(prefixComponents, 0, message, 0, prefixComponents.length);
        message[prefixComponents.length] = confirm;
        message[prefixComponents.length + 1] = separator;
        message[prefixComponents.length + 2] = cancel;
        player.spigot().sendMessage(message);
    }

    private String getUsableMessage(String key, String fallback) {
        String value = get(key);
        String plain = ChatColor.stripColor(value);
        if (plain == null || plain.isBlank() || plain.contains("??") || plain.contains("Missing message:")) {
            return colorize(fallback);
        }
        return value;
    }

    // ── 内部方法 ──────────────────────────────────────────

    /** 检测文本是否包含 MiniMessage 尖括号标签。 */
    static boolean hasUnparsedFormatting(String text) {
        if (text == null) return false;
        if (isMiniMessage(text) || HEX_COLOR.matcher(text).find()) return true;
        for (int index = 0; index + 1 < text.length(); index++) {
            if (text.charAt(index) == '&'
                    && "0123456789abcdefklmnorxABCDEFKLMNORX".indexOf(text.charAt(index + 1)) >= 0) return true;
        }
        return false;
    }

    private static boolean isMiniMessage(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        if (lower.matches(".*<#[0-9a-f]{6}>.*")) return true;
        if (lower.contains("<hover:")
                || lower.contains("<click:")
                || lower.contains("<gradient:")
                || lower.contains("<rainbow")
                || lower.contains("<transition:")
                || lower.contains("<font:")
                || lower.contains("<keybind:")
                || lower.contains("<translatable:")
                || lower.contains("<selector:")
                || lower.contains("<score:")
                || lower.contains("<nbt:")) {
            return true;
        }

        String[] tags = {
                "black", "dark_blue", "dark_green", "dark_aqua", "dark_red", "dark_purple",
                "gold", "gray", "dark_gray", "blue", "green", "aqua", "red", "light_purple",
                "yellow", "white", "bold", "strikethrough", "underlined", "italic",
                "obfuscated", "reset", "newline", "br"
        };
        for (String tag : tags) {
            if (lower.contains("<" + tag + ">") || lower.contains("</" + tag + ">")) {
                return true;
            }
        }
        return false;
    }

    private static String legacyToMiniMessage(String text) {
        if (text == null) return "";
        String normalized = translateHexColors(ChatColor.translateAlternateColorCodes('&', text));
        Matcher matcher = LEGACY_COLOR.matcher(normalized);
        StringBuilder result = new StringBuilder(normalized.length());
        while (matcher.find()) {
            String code = matcher.group().toLowerCase(Locale.ROOT);
            String tag = code;
            if (code.charAt(1) == 'x') {
                tag = "<#" + code.substring(2).replace("\u00a7", "") + ">";
            } else {
                for (Map.Entry<String, String> entry : MINI_LEGACY_TAGS.entrySet()) {
                    if (entry.getValue().charAt(1) == code.charAt(1)) {
                        tag = "<" + entry.getKey() + ">";
                        break;
                    }
                }
            }
            matcher.appendReplacement(result, Matcher.quoteReplacement(tag));
        }
        matcher.appendTail(result);
        return result.toString();
    }

    // ── 评分/数字 ──────────────────────────────────────────

    public static String formatRating(double avg, int maxScore) {
        int safeMaxScore = Math.max(1, maxScore);
        double clamped = Math.max(0.0, Math.min(safeMaxScore, avg));
        double starValue = clamped * 5.0 / safeMaxScore;
        int fullStars = (int) Math.floor(starValue);
        boolean halfStar = starValue - fullStars >= 0.5 && fullStars < 5;

        StringBuilder sb = new StringBuilder();
        sb.append("§6");
        for (int i = 0; i < fullStars; i++) sb.append("★");
        if (halfStar) sb.append("⯨");
        sb.append("§f(§d").append(formatRatingNumber(clamped)).append("§f)");
        return sb.toString();
    }

    private static String formatRatingNumber(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    public static String formatDouble(double v) {
        if (v == Math.floor(v) && !Double.isInfinite(v)) return String.format("%.0f", v);
        return String.format("%.2f", v);
    }
}
