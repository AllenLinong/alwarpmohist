package com.alwarp.util;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.logging.Logger;

public class HistoricalMenuUpgradeSmokeTest {
    public static void main(String[] args) throws Exception {
        Path resources = Path.of("src/main/resources");
        Path fixtures = Path.of(args[0]);
        Path data = Files.createTempDirectory("alwarp-menu-upgrade");
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        Plugin plugin = (Plugin) Proxy.newProxyInstance(Plugin.class.getClassLoader(), new Class<?>[]{Plugin.class},
                (proxy, method, values) -> switch (method.getName()) {
                    case "getDataFolder" -> data.toFile();
                    case "getResource" -> HistoricalMenuUpgradeSmokeTest.class.getClassLoader().getResourceAsStream((String) values[0]);
                    case "getLogger" -> logger;
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        ConfigUtil loader = new ConfigUtil(plugin);
        int configurations = 0;
        int buttons = 0;
        int renewalLayouts = 0;
        try (var versions = Files.list(fixtures)) {
            for (Path version : versions.sorted().toList()) {
                for (String language : List.of("menus", "menus_en")) {
                    Files.createDirectories(data.resolve(language));
                    try (var files = Files.list(version.resolve(language))) {
                        for (Path fixture : files.sorted().toList()) {
                            String resourceName = language + "/" + fixture.getFileName();
                            Path path = data.resolve(resourceName);
                            Files.copy(fixture, path);
                            var oldConfig = YamlConfiguration.loadConfiguration(fixture.toFile());
                            var defaults = YamlConfiguration.loadConfiguration(resources.resolve(resourceName).toFile());
                            loader.loadMenuConfig(resourceName, resourceName);
                            var upgraded = YamlConfiguration.loadConfiguration(path.toFile());
                            String label = version.getFileName() + "/" + resourceName;
                            for (String menu : oldConfig.getKeys(false)) {
                                ConfigurationSection items = oldConfig.getConfigurationSection(menu + ".items");
                                if (items == null) continue;
                                for (String symbol : items.getKeys(false)) {
                                    String key = menu + ".items." + symbol + ".lore";
                                    if (defaults.getList(key) == null) continue;
                                    if (!Objects.equals(defaults.getList(key), upgraded.getList(key))) {
                                        throw new AssertionError(label + " " + key + " expected " + defaults.getList(key)
                                                + " but got " + upgraded.getList(key));
                                    }
                                    buttons++;
                                }
                                if (!menu.equals("landmark_manage")) continue;
                                for (String layout : List.of("shape", "admin_shape")) {
                                    var rows = upgraded.getStringList(menu + "." + layout);
                                    if (rows.isEmpty()) continue;
                                    if (rows.stream().noneMatch(row -> row.contains("R")) ||
                                            !"CLOCK".equals(upgraded.getString("landmark_manage.items.R.type"))) {
                                        throw new AssertionError(label + " missing renewal button in " + layout);
                                    }
                                    renewalLayouts++;
                                }
                            }
                            String firstSave = Files.readString(path);
                            loader.loadMenuConfig(resourceName, resourceName);
                            if (!firstSave.equals(Files.readString(path))) throw new AssertionError(label + " changed on second load");
                            Files.delete(path);
                            configurations++;
                        }
                    }
                }
            }
            for (String language : List.of("menus", "menus_en")) {
                String resourceName = language + "/custom-navigation.yml";
                Path path = data.resolve(resourceName);
                var combined = new YamlConfiguration();
                combined.set("config_version", 99);
                for (String fileName : List.of("main", "main2", "landmark_manage", "landmark_admins", "landmark_blacklist")) {
                    String menu = fileName.equals("main") ? "main_menu" : fileName;
                    var oldConfig = YamlConfiguration.loadConfiguration(fixtures.resolve("1.4.8")
                            .resolve(language).resolve(fileName + ".yml").toFile());
                    combined.createSection(menu, oldConfig.getConfigurationSection(menu).getValues(true));
                }
                combined.set("main_menu.items.C.type", "DIAMOND");
                combined.save(path.toFile());
                var upgraded = loader.loadMenuConfig(resourceName, resourceName);
                for (String check : List.of("main_menu.C", "main2.C", "landmark_manage.W", "landmark_manage.S",
                        "landmark_manage.H", "landmark_admins.T", "landmark_blacklist.T")) {
                    String[] parts = check.split("\\.");
                    String menu = parts[0];
                    String fileName = menu.equals("main_menu") ? "main" : menu;
                    String loreKey = menu + ".items." + parts[1] + ".lore";
                    var defaults = YamlConfiguration.loadConfiguration(resources.resolve(language).resolve(fileName + ".yml").toFile());
                    if (!defaults.getStringList(loreKey).equals(upgraded.getStringList(loreKey))) {
                        throw new AssertionError(resourceName + " did not upgrade " + loreKey);
                    }
                }
                if (!"DIAMOND".equals(upgraded.getString("main_menu.items.C.type"))
                        || !combined.getStringList("main_menu.shape").equals(upgraded.getStringList("main_menu.shape"))
                        || upgraded.getInt("config_version") != 99) {
                    throw new AssertionError(resourceName + " changed custom settings");
                }
                String firstSave = Files.readString(path);
                loader.loadMenuConfig(resourceName, resourceName);
                if (!firstSave.equals(Files.readString(path))) throw new AssertionError(resourceName + " changed on second load");
            }
        } finally {
            try (var paths = Files.walk(data)) {
                for (Path path : paths.sorted(java.util.Comparator.reverseOrder()).toList()) Files.delete(path);
            }
        }
        System.out.printf("Checked %d saved menu upgrades, %d button lore entries, %d renewal layouts%n",
                configurations, buttons, renewalLayouts);
    }
}
