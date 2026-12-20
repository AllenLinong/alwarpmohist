package com.alwarp.util;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 配置文件加载与自动升级工具。
 * 合并插件内置默认值，并尽量保留用户已有配置、注释和配置版本。
 */
public final class ConfigUtil {

    public static final String CONFIG_VERSION_KEY = "config_version";

    private final Plugin plugin;
    private YamlConfiguration menuLoreMigrations;

    public ConfigUtil(Plugin plugin) {
        this.plugin = plugin;
    }

    public FileConfiguration loadConfig(String fileName) {
        return loadConfig(fileName, fileName, true);
    }

    public FileConfiguration loadMenuConfig(String fileName, String resourceName) {
        return loadConfig(fileName, resourceName, false);
    }

    private FileConfiguration loadConfig(String fileName, String resourceName, boolean supplementDefaults) {
        File file = new File(plugin.getDataFolder(), fileName);
        file.getParentFile().mkdirs();

        YamlConfiguration jarDefaults = loadJarDefaults(resourceName);
        if (jarDefaults != null && !file.exists()) {
            try {
                saveRawResource(resourceName, file);
            } catch (IOException exception) {
                plugin.getLogger().severe("无法创建默认配置文件: " + fileName);
            }
            return jarDefaults;
        }

        YamlConfiguration userConfig = loadUserConfig(file);
        if (userConfig == null) return supplementDefaults && jarDefaults != null ? jarDefaults : new YamlConfiguration();
        int currentVersion = userConfig.getInt(CONFIG_VERSION_KEY, 1);
        int targetVersion = jarDefaults == null ? currentVersion : jarDefaults.getInt(CONFIG_VERSION_KEY, currentVersion);
        boolean versionUpgrade = currentVersion < targetVersion;


        int added = supplementDefaults && jarDefaults != null ? mergeDefaults(userConfig, jarDefaults, "") : 0;
        int restyled = 0;
        if (!supplementDefaults) {
            Set<String> menuResources = new LinkedHashSet<>();
            if (jarDefaults != null) menuResources.add(resourceName);
            String directory = resourceName.substring(0, resourceName.lastIndexOf('/') + 1);
            for (String key : userConfig.getKeys(false)) {
                if (!userConfig.isConfigurationSection(key + ".items")) continue;
                String menu = key.trim().replace('-', '_');
                menuResources.add(directory + ("main_menu".equals(menu) ? "main" : menu) + ".yml");
            }
            for (String menuResource : menuResources) {
                YamlConfiguration defaults = menuResource.equals(resourceName) ? jarDefaults : loadJarDefaults(menuResource);
                if (defaults == null) continue;
                added += migrateRenewalButton(userConfig, defaults);
                restyled += migrateMenuLore(userConfig, defaults, menuResource);
                added += migrateRenewalRightClick(userConfig, defaults);
            }
        }
        int removed = supplementDefaults ? 0 : removeInvalidExpirationLore(userConfig);
        if (versionUpgrade) {
            userConfig.set(CONFIG_VERSION_KEY, targetVersion);
            copyComments(userConfig, jarDefaults, CONFIG_VERSION_KEY);
            migrateVersionedComments(fileName, userConfig, jarDefaults, currentVersion, targetVersion);
        }

        if (added > 0 || removed > 0 || restyled > 0 || versionUpgrade) {
            try {
                userConfig.save(file);
                String versionMessage = versionUpgrade
                        ? "，配置版本 " + currentVersion + " -> " + targetVersion
                        : "";
                String removalMessage = removed > 0 ? "，清理 " + removed + " 行无效到期文案" : "";
                String loreMessage = restyled > 0 ? "，更新 " + restyled + " 个默认按钮说明" : "";
                plugin.getLogger().info(fileName + " 自动升级完成，新增 " + added + " 个配置项" + removalMessage + loreMessage + versionMessage);
            } catch (IOException exception) {
                plugin.getLogger().warning("自动升级配置文件失败 " + fileName + ": " + exception.getMessage());
            }
        }

        if (supplementDefaults && jarDefaults != null) userConfig.setDefaults(jarDefaults);
        return userConfig;
    }

    public static boolean isRenewalButton(String shiftLeft, String shiftRight) {
        return "increase_landmark_renewal".equals(shiftLeft) && "decrease_landmark_renewal".equals(shiftRight);
    }

    static int migrateRenewalButton(YamlConfiguration user, YamlConfiguration defaults) {
        ConfigurationSection defaultButton = defaults.getConfigurationSection("landmark_manage.items.R");
        if (defaultButton == null) return 0;
        int updated = 0;
        for (String menu : user.getKeys(false)) {
            if ("landmark_manage".equals(menu.trim().replace('-', '_')) && user.isConfigurationSection(menu)) {
                updated += migrateRenewalLayout(user, defaults, menu, defaultButton);
            }
        }
        return updated;
    }

    private static int migrateRenewalLayout(YamlConfiguration user, YamlConfiguration defaults, String menu,
                                            ConfigurationSection defaultButton) {
        String items = menu + ".items";

        ConfigurationSection existingItems = user.getConfigurationSection(items);
        if (existingItems == null && user.contains(items)) return 0;
        List<String> layouts = List.of(menu + ".shape", menu + ".admin_shape");
        StringBuilder occupied = new StringBuilder();
        for (String layout : layouts) for (String row : user.getStringList(layout)) occupied.append(row);
        ConfigurationSection defaultItems = defaults.getConfigurationSection("landmark_manage.items");
        for (String key : defaultItems.getKeys(false)) {
            if (!key.equals("R")) occupied.append(key);
        }
        String symbol = null;
        if (existingItems != null) {
            for (String key : existingItems.getKeys(false)) {
                occupied.append(key);
                ConfigurationSection item = existingItems.getConfigurationSection(key);
                if (key.length() == 1 && !"# ".contains(key) && item != null && isRenewalButton(
                        item.getString("shift_left_action"), item.getString("shift_right_action"))) {
                    symbol = key;
                    break;
                }
            }
        }
        boolean addButton = symbol == null;
        if (addButton && (existingItems == null || !existingItems.contains("R")) && occupied.indexOf("R") >= 0) {
            symbol = "R";
        }
        if (symbol == null) {
            for (char candidate : "RABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789".toCharArray()) {
                if (occupied.indexOf(String.valueOf(candidate)) < 0) {
                    symbol = String.valueOf(candidate);
                    break;
                }
            }
        }
        if (symbol == null) return 0;

        int updated = 0;
        for (String layout : layouts) {
            List<String> rows = user.getStringList(layout);
            if (placeRenewalButton(rows, symbol)) {
                user.set(layout, rows);
                updated++;
            }
        }
        String renewalSymbol = symbol;
        if (addButton && layouts.stream().flatMap(layout -> user.getStringList(layout).stream())
                .anyMatch(row -> row.contains(renewalSymbol))) {
            user.createSection(items + "." + symbol, defaultButton.getValues(false));
            updated++;
        }
        return updated;
    }

    private static boolean placeRenewalButton(List<String> rows, String symbol) {
        if (rows.isEmpty() || rows.stream().anyMatch(row -> row.contains(symbol))) return false;
        for (int rowIndex = 0; rowIndex < rows.size(); rowIndex++) {
            String row = rows.get(rowIndex);
            for (int column = 0; column < Math.min(row.length(), 9); column++) {
                char slot = row.charAt(column);
                if (slot == '#' || slot == ' ') {
                    rows.set(rowIndex, row.substring(0, column) + symbol + row.substring(column + 1));
                    return true;
                }
            }
        }
        if (rows.size() < 6) {
            rows.add(symbol + "########");
            return true;
        }
        return false;
    }

    static int removeInvalidExpirationLore(YamlConfiguration user) {
        int removed = 0;
        for (String menu : user.getKeys(false)) {
            if ("landmark_manage".equals(menu.trim().replace('-', '_'))) continue;
            ConfigurationSection items = user.getConfigurationSection(menu + ".items");
            if (items == null) continue;
            for (String key : items.getKeys(false)) {
                ConfigurationSection item = items.getConfigurationSection(key);
                if (item == null) continue;
                List<?> lore = item.getList("lore");
                if (lore == null) continue;
                List<?> cleaned = lore.stream().filter(line -> !(line instanceof String text)
                        || (!text.contains("%landmark_expiration_status%")
                        && !text.contains("%landmark_expiration_detail%"))).toList();
                if (lore.size() != cleaned.size()) {
                    item.set("lore", cleaned);
                    removed += lore.size() - cleaned.size();
                }
            }
        }
        return removed;
    }

    private int migrateMenuLore(YamlConfiguration user, YamlConfiguration defaults, String resourceName) {
        if (menuLoreMigrations == null) {
            menuLoreMigrations = loadJarDefaults("menu-lore-migrations.yml");
            if (menuLoreMigrations == null) menuLoreMigrations = new YamlConfiguration();
        }
        String key = resourceName.substring(0, resourceName.length() - ".yml".length()).replace('/', '.');
        ConfigurationSection variants = menuLoreMigrations.getConfigurationSection(key);
        if (variants == null) return 0;
        int updated = 0;
        for (String variant : variants.getKeys(false)) {
            ConfigurationSection previous = variants.getConfigurationSection(variant);
            if (previous != null) updated += migrateDefaultMenuLore(user, defaults, previous);
        }
        return updated;
    }

    static int migrateDefaultMenuLore(YamlConfiguration user, YamlConfiguration defaults, ConfigurationSection previous) {
        int updated = 0;
        List<String> actions = List.of("action", "left_action", "right_action", "shift_left_action", "shift_right_action");
        for (String menu : user.getKeys(false)) {
            String canonicalMenu = menu.trim().replace('-', '_');
            String defaultItems = canonicalMenu + ".items";
            if (!previous.isConfigurationSection(defaultItems)) continue;
            ConfigurationSection items = user.getConfigurationSection(menu + ".items");
            if (items == null) continue;
            for (String key : items.getKeys(false)) {
                ConfigurationSection item = items.getConfigurationSection(key);
                if (item == null) continue;
                String defaultKey = key;
                if ("landmark_manage".equals(canonicalMenu) && isRenewalButton(item.getString("shift_left_action"),
                        item.getString("shift_right_action"))) {
                    defaultKey = "R";
                } else if ("create_landmark_chat".equals(item.getString("action"))
                        && "create_landmark_chat".equals(previous.getString(defaultItems + ".C.action"))) {
                    defaultKey = "C";
                } else if ("landmark_manage".equals(canonicalMenu)) {
                    defaultKey = switch (item.getString("action", "")) {
                        case "set_icon" -> "W";
                        case "open_admin_interface" -> "S";
                        case "open_blacklist_interface" -> "H";
                        default -> key;
                    };
                } else if ("search".equals(item.getString("action")) && "clear_search".equals(item.getString("right_action"))
                        && "search".equals(previous.getString(defaultItems + ".Q.action"))) {
                    defaultKey = "Q";
                }
                String path = defaultItems + "." + defaultKey;
                ConfigurationSection oldItem = previous.getConfigurationSection(path);
                List<?> newLore = defaults.getList(path + ".lore");
                List<?> oldLore = oldItem == null ? null : oldItem.getList("lore");
                List<?> lore = item.getList("lore");
                if (oldItem == null || newLore == null || newLore.equals(lore)) continue;
                if (!java.util.Objects.equals(oldLore, lore)) continue;
                boolean upgradeIconReset = "landmark_manage".equals(canonicalMenu)
                        && "set_icon".equals(item.getString("action"))
                        && "reset_icon".equals(defaults.getString(path + ".right_action"))
                        && !oldItem.contains("right_action");
                boolean upgradeCardReviews = ("my_landmarks".equals(canonicalMenu) || "managed_landmarks".equals(canonicalMenu))
                        && "A".equals(defaultKey)
                        && "teleport:%landmark_id%".equals(item.getString("action"))
                        && "view_reviews:%landmark_id%".equals(defaults.getString(path + ".shift_left_action"))
                        && !oldItem.contains("shift_left_action");
                if (!actions.stream().allMatch(action -> oldItem.getString(action, "").equals(item.getString(action, ""))
                        || (upgradeIconReset && "right_action".equals(action) && "reset_icon".equals(item.getString(action)))
                        || (upgradeCardReviews && "shift_left_action".equals(action) && "view_reviews:%landmark_id%".equals(item.getString(action)))
                        || ("landmark_manage".equals(canonicalMenu) && isRenewalButton(item.getString("shift_left_action"), item.getString("shift_right_action")) && "right_action".equals(action)
                        && !oldItem.contains(action) && "clear_landmark_renewal".equals(item.getString(action))))) continue;
                ConfigurationSection triggers = item.getConfigurationSection("triggers");
                ConfigurationSection oldTriggers = oldItem.getConfigurationSection("triggers");
                if (!java.util.Objects.equals(triggers == null ? null : triggers.getValues(false),
                        oldTriggers == null ? null : oldTriggers.getValues(false))) continue;
                item.set("lore", newLore);
                if (upgradeIconReset && item.getString("right_action", "").isEmpty()) {
                    item.set("right_action", defaults.getString(path + ".right_action"));
                }
                if (upgradeCardReviews && item.getString("shift_left_action", "").isEmpty()) {
                    item.set("shift_left_action", defaults.getString(path + ".shift_left_action"));
                }
                updated++;
            }
        }
        return updated;
    }

    static int migrateRenewalRightClick(YamlConfiguration user, YamlConfiguration defaults) {
        String action = defaults.getString("landmark_manage.items.R.right_action");
        if (action == null) return 0;
        int added = 0;
        for (String menu : user.getKeys(false)) {
            if (!"landmark_manage".equals(menu.trim().replace('-', '_'))) continue;
            ConfigurationSection items = user.getConfigurationSection(menu + ".items");
            if (items == null) continue;
            for (String key : items.getKeys(false)) {
                ConfigurationSection item = items.getConfigurationSection(key);
                if (item == null || item.contains("right_action") || item.contains("triggers.right")) continue;
                if (!isRenewalButton(item.getString("shift_left_action"), item.getString("shift_right_action"))) continue;
                item.set("right_action", action);
                added++;
            }
        }
        return added;
    }

    private YamlConfiguration loadJarDefaults(String fileName) {
        try (InputStream jarStream = plugin.getResource(fileName)) {
            if (jarStream == null) return null;
            YamlConfiguration config = new YamlConfiguration();
            config.options().parseComments(true);
            config.load(new InputStreamReader(jarStream, StandardCharsets.UTF_8));
            return config;
        } catch (IOException | InvalidConfigurationException exception) {
            plugin.getLogger().severe("无法加载内置配置 " + fileName + ": " + exception.getMessage());
            return null;
        }
    }

    private YamlConfiguration loadUserConfig(File file) {
        YamlConfiguration config = new YamlConfiguration();
        config.options().parseComments(true);
        if (!file.exists()) return config;
        try {
            config.load(file);
        } catch (IOException | InvalidConfigurationException exception) {
            plugin.getLogger().severe("无法加载配置 " + file.getName() + ": " + exception.getMessage());
            return null;
        }
        return config;
    }

    private int mergeDefaults(ConfigurationSection user, ConfigurationSection defaults, String path) {
        ConfigurationSection defaultSection = path.isEmpty()
                ? defaults
                : defaults.getConfigurationSection(path);
        if (defaultSection == null) return 0;

        int added = 0;
        for (String key : defaultSection.getKeys(false)) {
            String fullKey = path.isEmpty() ? key : path + "." + key;
            Object defaultValue = defaults.get(fullKey);
            if (defaultValue instanceof ConfigurationSection) {
                if (!user.contains(fullKey)) {
                    user.createSection(fullKey);
                    copyComments(user, defaults, fullKey);
                    added++;
                } else if (!user.isConfigurationSection(fullKey)) {
                    continue;
                }
                added += mergeDefaults(user, defaults, fullKey);
            } else if (defaultValue != null && !user.contains(fullKey)) {
                user.set(fullKey, defaultValue);
                copyComments(user, defaults, fullKey);
                added++;
            }
        }
        return added;
    }

    private void migrateVersionedComments(String fileName, ConfigurationSection user,
                                          ConfigurationSection defaults, int fromVersion, int toVersion) {
        if (fromVersion < 4 && toVersion >= 4) {
            if ("messages/zh_CN.yml".equals(fileName)) {
                updateDefaultText(user, defaults, "review_report_hint", "&cShift+右键举报此评");
                updateDefaultText(user, defaults, "own_review_delete_hint", "&c删除方式：Shift+左键点击此物品");
            } else if ("messages/en_US.yml".equals(fileName)) {
                updateDefaultText(user, defaults, "review_report_hint", "&cShift+right click to report this review");
                updateDefaultText(user, defaults, "own_review_delete_hint", "&cDelete: Shift+left click this item");
            }
        }
        if (fromVersion < 8 && toVersion >= 8) {
            if ("messages/zh_CN.yml".equals(fileName)) {
                updateDefaultText(user, defaults, "server_migration_help",
                        "&a/alwarp mig <旧ID> <新ID> &8- &f预览并迁移地标归属");
                updateDefaultText(user, defaults, "server_migration_usage",
                        "%prefix%&e用法：/alwarp mig <旧ID> <新ID> [confirm]");
                updateDefaultText(user, defaults, "server_migration_preview",
                        "%prefix%&e将把 &f%from% &e的 &f%count% &e个地标迁移到 &f%to%&e，坐标不变。若已确认目标服和范围，请在 60 秒内执行：&f/alwarp mig %from% %to% confirm");
                updateDefaultText(user, defaults, "server_migration_no_preview",
                        "%prefix%&c没有匹配的预览或预览已过期，请重新运行不带确认的命令。");
                updateDefaultText(user, defaults, "server_migration_click_preview",
                        "%prefix%&e将把 &f%from% &e的 &f%count% &e个地标迁移到 &f%to%&e，坐标不变。请核对后在 60 秒内点击下方按钮。");
                updateDefaultText(user, defaults, "server_migration_invalid",
                        "%prefix%&c服务器 ID 无效或相同。ID 需要是 1–50 位英文字母、数字、下划线、点或连字符。");
            } else if ("messages/en_US.yml".equals(fileName)) {
                updateDefaultText(user, defaults, "server_migration_help",
                        "&a/alwarp mig <old ID> <new ID> &8- &fPreview and migrate landmark ownership");
                updateDefaultText(user, defaults, "server_migration_usage",
                        "%prefix%&eUsage: /alwarp mig <old ID> <new ID> [confirm]");
                updateDefaultText(user, defaults, "server_migration_preview",
                        "%prefix%&eMove &f%count% &elandmarks from &f%from% &eto &f%to%&e without changing coordinates. Check the destination and scope, then run within 60 seconds: &f/alwarp mig %from% %to% confirm");
                updateDefaultText(user, defaults, "server_migration_no_preview",
                        "%prefix%&cNo matching preview, or it has expired. Run the command again without confirm.");
                updateDefaultText(user, defaults, "server_migration_click_preview",
                        "%prefix%&eMove &f%count% &elandmarks from &f%from% &eto &f%to%&e without changing coordinates. Review the details and click a button below within 60 seconds.");
                updateDefaultText(user, defaults, "server_migration_invalid",
                        "%prefix%&cServer IDs must differ and use 1–50 letters, digits, underscores, dots or hyphens.");
            }
        }
        if (!"config.yml".equals(fileName)) return;
        if (fromVersion < 7 && toVersion >= 7) {
            copyComments(user, defaults, "serverid");
        }
        if (fromVersion < 2 && toVersion >= 2) {
            copyComments(user, defaults, "landmark.expiration");
            copyComments(user, defaults, "landmark.expiration.enabled");
            copyComments(user, defaults, "landmark.expiration.days");
        }
        if (fromVersion < 3 && toVersion >= 3) {
            copyComments(user, defaults, "landmark.expiration.renew_cost");
            copyComments(user, defaults, "landmark.expiration.block_owner_manager_teleport");
        }
        if (fromVersion < 4 && toVersion >= 4) {
            copyComments(user, defaults, "landmark.expiration.delete_after_days");
        }
    }

    private void updateDefaultText(ConfigurationSection user, ConfigurationSection defaults, String key, String oldValue) {
        if (oldValue.equals(user.getString(key))) user.set(key, defaults.getString(key));
    }

    private void copyComments(ConfigurationSection target, ConfigurationSection source, String path) {
        List<String> comments = source.getComments(path);
        if (comments != null && !comments.isEmpty()) {
            target.setComments(path, comments);
        }
        List<String> inlineComments = source.getInlineComments(path);
        if (inlineComments != null && !inlineComments.isEmpty()) {
            target.setInlineComments(path, inlineComments);
        }
    }

    private void saveRawResource(String fileName, File file) throws IOException {
        file.getParentFile().mkdirs();
        try (InputStream in = plugin.getResource(fileName)) {
            if (in == null) throw new FileNotFoundException(fileName);
            try (OutputStream out = new FileOutputStream(file)) {
                in.transferTo(out);
            }
        }
    }

    public void saveConfig(FileConfiguration config, String fileName) {
        File file = new File(plugin.getDataFolder(), fileName);
        try {
            config.save(file);
        } catch (IOException exception) {
            plugin.getLogger().severe("无法保存配置文件 " + fileName + ": " + exception.getMessage());
        }
    }

    public File getFile(String fileName) {
        return new File(plugin.getDataFolder(), fileName);
    }
}
