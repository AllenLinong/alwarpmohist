package com.alwarp.util;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.logging.Logger;

public class MenuLoreMigrationSmokeTest {
    public static void main(String[] args) throws Exception {
        Path folder = Files.createTempDirectory("alwarp-menu-lore-");
        Path file = folder.resolve("custom.yml");
        try {
            Plugin plugin = (Plugin) Proxy.newProxyInstance(Plugin.class.getClassLoader(), new Class<?>[]{Plugin.class},
                    (proxy, method, arguments) -> switch (method.getName()) {
                        case "getDataFolder" -> folder.toFile();
                        case "getResource" -> MenuLoreMigrationSmokeTest.class.getClassLoader().getResourceAsStream((String) arguments[0]);
                        case "getLogger" -> Logger.getAnonymousLogger();
                        default -> throw new UnsupportedOperationException(method.getName());
                    });
            Files.writeString(file, """
                    config_version: 99
                    main_menu:
                      shape: ['#S#######']
                      items:
                        S:
                          action: search
                          lore: ['Search: %current_search%', '&d%landmark_expiration_status%', 'Old: %landmark_expiration_detail%']
                    my_landmarks:
                      items:
                        Q:
                          action: claim_income
                          lore: ['%pending_income%', '%landmark_expiration_status%']
                    landmark-manage:
                      items:
                        Q:
                          lore: ['&a▸ %landmark_expiration_status%', '%landmark_expiration_detail%']
                    """);
            new ConfigUtil(plugin).loadMenuConfig("custom.yml", "menus/custom.yml");
            YamlConfiguration saved = YamlConfiguration.loadConfiguration(file.toFile());
            check(saved.getStringList("main_menu.items.S.lore").equals(List.of("Search: %current_search%")), "search cleanup persisted without resource");
            check(saved.getStringList("my_landmarks.items.Q.lore").equals(List.of("%pending_income%")), "income cleanup persisted");
            check(saved.getStringList("landmark-manage.items.Q.lore").size() == 2, "management placeholders kept");
            check(saved.getStringList("main_menu.shape").equals(List.of("#S#######")), "layout kept");
            check(saved.getInt("config_version") == 99 && ConfigUtil.removeInvalidExpirationLore(saved) == 0, "idempotent cleanup");
            if (args.length > 0) {
                Path serverMenus = Path.of(args[0]);
                for (String menuFile : List.of("main.yml", "landmark_manage.yml")) {
                    Path source = serverMenus.resolve(menuFile);
                    if (!Files.exists(source)) source = serverMenus.resolve(menuFile.replace('_', '-'));
                    Files.copy(source, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    String resourcePath = "menus/" + menuFile;
                    var migrated = new ConfigUtil(plugin).loadMenuConfig("custom.yml", resourcePath);
                    String button = menuFile.equals("main.yml") ? "main_menu.items.C.lore" : "landmark_manage.items.W.lore";
                    var defaults = resource(resourcePath);
                    check(migrated.getStringList(button).equals(defaults.getStringList(button)), "upgrade local server menu: " + button);
                    check(YamlConfiguration.loadConfiguration(file.toFile()).getInt("config_version") == defaults.getInt("config_version"),
                            "persist local server menu version: " + menuFile);
                    if (menuFile.equals("landmark_manage.yml")) {
                        check("reset_icon".equals(migrated.getString("landmark_manage.items.W.right_action")), "restore default icon action");
                    }
                }
                auditServerMenus(plugin, folder, file, serverMenus);
            }
        } finally {
            Files.deleteIfExists(file);
            Files.delete(folder);
        }

        for (String language : List.of("menus", "menus_en")) {
            String iconResource = language + "/landmark_manage.yml";
            var oldIcon = legacy("v6", iconResource);
            var currentIcon = resource(iconResource);
            var icon = legacy("v6", iconResource);
            String iconPath = "landmark_manage.items.W";
            icon.set(iconPath + ".right_action", "custom_action");
            check(ConfigUtil.migrateDefaultMenuLore(icon, currentIcon, oldIcon) == 0, "preserve custom right-click action");
            icon.set(iconPath + ".right_action", null);
            check(ConfigUtil.migrateDefaultMenuLore(icon, currentIcon, oldIcon) == 1, "upgrade old icon lore");
            check("reset_icon".equals(icon.getString(iconPath + ".right_action")), "persist missing reset action");
            check(ConfigUtil.migrateDefaultMenuLore(icon, currentIcon, oldIcon) == 0, "idempotent icon upgrade");
            for (String menuFile : List.of("main.yml", "main2.yml")) {
                String resourcePath = language + "/" + menuFile;
                String menuKey = menuFile.equals("main.yml") ? "main_menu" : "main2";
                String itemsPath = menuKey + ".items.";
                var previousCreate = legacy("v5", resourcePath);
                var currentCreate = resource(resourcePath);
                var moved = new YamlConfiguration();
                moved.set(itemsPath + "Y.action", "create_landmark_chat");
                moved.set(itemsPath + "Y.lore", previousCreate.getStringList(itemsPath + "C.lore"));
                moved.set(itemsPath + "Y.type", "DIAMOND");
                check(ConfigUtil.migrateDefaultMenuLore(moved, currentCreate, previousCreate) == 1, "migrate moved create button");
                check(moved.getStringList(itemsPath + "Y.lore").equals(currentCreate.getStringList(itemsPath + "C.lore")), "new create lore");
                check("DIAMOND".equals(moved.getString(itemsPath + "Y.type")), "keep the create icon");
                moved.set(itemsPath + "Y.lore", List.of("Custom create lore"));
                check(ConfigUtil.migrateDefaultMenuLore(moved, currentCreate, previousCreate) == 0, "preserve custom create lore");
                if (language.equals("menus")) {
                    var oldCoins = legacy("v6", resourcePath);
                    moved.set("config_version", currentCreate.getInt("config_version"));
                    moved.set(itemsPath + "Y.lore", oldCoins.getStringList(itemsPath + "C.lore"));
                    check(ConfigUtil.migrateDefaultMenuLore(moved, currentCreate, oldCoins) == 1, "upgrade old fixed-currency lore");
                    check(moved.getStringList(itemsPath + "Y.lore").equals(currentCreate.getStringList(itemsPath + "C.lore")), "restore currency placeholder");
                }
            }
            for (String menu : List.of("landmark_color_select", "pin_purchase")) {
                String menuPath = language + "/" + menu + ".yml";
                YamlConfiguration oldControls = legacy("v4", menuPath);
                YamlConfiguration updatedControls = legacy("v4", menuPath);
                YamlConfiguration newControls = resource(menuPath);
                List<String> buttons = menu.equals("landmark_color_select") ? List.of("P", "N") : List.of("C");
                check(ConfigUtil.migrateDefaultMenuLore(updatedControls, newControls, oldControls) == buttons.size(), "upgrade controls: " + menuPath);
                for (String button : buttons) {
                    String lorePath = menu + ".items." + button + ".lore";
                    check(updatedControls.getStringList(lorePath).equals(newControls.getStringList(lorePath)), "new controls: " + lorePath);
                    updatedControls.set(lorePath, List.of("Custom controls"));
                    ConfigUtil.migrateDefaultMenuLore(updatedControls, newControls, oldControls);
                    check(updatedControls.getStringList(lorePath).equals(List.of("Custom controls")), "retain controls: " + lorePath);
                }
            }
            String incomePath = language + "/my_landmarks.yml";
            String incomeLore = "my_landmarks.items.Q.lore";
            YamlConfiguration oldIncome = legacy("v3", incomePath);
            YamlConfiguration incomeDefaults = resource(incomePath);
            YamlConfiguration income = legacy("v3", incomePath);
            check(ConfigUtil.migrateDefaultMenuLore(income, incomeDefaults, oldIncome) > 0, "income information upgrade");
            check(income.getStringList(incomeLore).equals(incomeDefaults.getStringList(incomeLore)), "income uses new formatting");
            income.set(incomeLore, List.of("Custom: %pending_income%"));
            ConfigUtil.migrateDefaultMenuLore(income, incomeDefaults, oldIncome);
            check(income.getStringList(incomeLore).equals(List.of("Custom: %pending_income%")), "custom income lore preserved");

            String path = language + "/landmark_manage.yml";
            YamlConfiguration previous = legacy("v1", path);
            YamlConfiguration user = legacy("v1", path);
            YamlConfiguration defaults = resource(path);
            String items = "landmark_manage.items.";
            YamlConfiguration missingRenewal = new YamlConfiguration();
            missingRenewal.set("landmark-manage.shape", List.of("R###Z####"));
            missingRenewal.set("landmark-manage.admin_shape", List.of("####Z####"));
            missingRenewal.set("landmark-manage.items.Z.type", "DIAMOND");
            check(ConfigUtil.migrateRenewalButton(missingRenewal, defaults) == 2, "recover missing renewal definition and admin slot");
            check("CLOCK".equals(missingRenewal.getString("landmark-manage.items.R.type")), "recover orphaned R slot");
            check("DIAMOND".equals(missingRenewal.getString("landmark-manage.items.Z.type")), "keep custom icons");
            check(ConfigUtil.migrateRenewalButton(missingRenewal, defaults) == 0, "idempotent orphan repair");
            YamlConfiguration occupiedRenewal = new YamlConfiguration();
            occupiedRenewal.set("landmark_manage.shape", List.of("RZZZZZZZZ"));
            occupiedRenewal.set("landmark_manage.items.R.type", "DIAMOND");
            check(ConfigUtil.migrateRenewalButton(occupiedRenewal, defaults) == 2, "add safe row when no spare slot exists");
            check("DIAMOND".equals(occupiedRenewal.getString(items + "R.type")), "keep occupied custom R slot");
            check(occupiedRenewal.getStringList("landmark_manage.shape").get(0).equals("RZZZZZZZZ"), "preserve full custom row");
            user.set(items + "A.lore", List.of("My own lore"));
            user.set(items + "S.action", "custom_action");
            user.set(items + "W.type", "DIAMOND");
            check(ConfigUtil.migrateDefaultMenuLore(user, defaults, previous) == 11, "migrate unchanged lore only: " + language);
            check(user.getStringList(items + "W.lore").equals(defaults.getStringList(items + "W.lore")), "icon receives new lore");
            check(user.getString(items + "W.type").equals("DIAMOND"), "custom material kept");
            check(user.getStringList(items + "A.lore").equals(List.of("My own lore")), "custom lore kept");
            check(user.getStringList(items + "S.lore").equals(previous.getStringList(items + "S.lore")), "changed action keeps its lore");
            check(ConfigUtil.migrateDefaultMenuLore(user, defaults, previous) == 0, "idempotent restyle");
            check(ConfigUtil.migrateRenewalRightClick(user, defaults) == 1, "add normal right click");
            check("clear_landmark_renewal".equals(user.getString(items + "R.right_action")), "clear action");
            check(ConfigUtil.migrateRenewalRightClick(user, defaults) == 0, "idempotent right click upgrade");
            YamlConfiguration custom = legacy("v2", path);
            custom.set(items + "R.triggers.right", List.of("custom_action"));
            check(ConfigUtil.migrateRenewalRightClick(custom, defaults) == 0, "custom right click preserved");
            ConfigUtil.migrateDefaultMenuLore(custom, defaults, legacy("v2", path));
            check(!custom.getStringList(items + "R.lore").equals(defaults.getStringList(items + "R.lore")), "no misleading clear hint");

            for (String name : List.of("main", "main2", "my_favorites", "admin_landmarks")) {
                String resourcePath = language + "/" + name + ".yml";
                String searchItem = (name.equals("main") ? "main_menu" : name) + ".items.Q";
                YamlConfiguration oldSearch = legacy("v1", resourcePath);
                YamlConfiguration migrated = legacy("v1", resourcePath);
                YamlConfiguration newSearch = resource(resourcePath);
                check(ConfigUtil.migrateDefaultMenuLore(migrated, newSearch, oldSearch) == 1, "migrate default search: " + resourcePath);
                check(migrated.getStringList(searchItem + ".lore").equals(newSearch.getStringList(searchItem + ".lore")), "search formatting");
            }
        }
        System.out.println("Search and income cleanup, management placeholders and bilingual lore migration passed");
    }

    private static void auditServerMenus(Plugin plugin, Path folder, Path copy, Path serverMenus) throws Exception {
        try (var files = Files.list(serverMenus)) {
            int menus = 0;
            int buttons = 0;
            ConfigUtil loader = new ConfigUtil(plugin);
            for (Path source : files.filter(path -> path.getFileName().toString().endsWith(".yml")).sorted().toList()) {
                String resourcePath = "menus/" + source.getFileName().toString().replace('-', '_');
                var defaults = resource(resourcePath);
                Files.copy(source, copy, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                var original = YamlConfiguration.loadConfiguration(copy.toFile());
                loader.loadMenuConfig(folder.relativize(copy).toString(), resourcePath);
                var upgraded = YamlConfiguration.loadConfiguration(copy.toFile());
                for (String menu : original.getKeys(false)) {
                    var items = original.getConfigurationSection(menu + ".items");
                    if (items == null) continue;
                    String canonicalMenu = menu.replace('-', '_');
                    for (String layout : List.of("shape", "shape2", "admin_shape")) {
                        check(Objects.equals(original.get(menu + "." + layout), upgraded.get(menu + "." + layout)), "preserve layout in " + source);
                    }
                    for (String symbol : items.getKeys(false)) {
                        String defaultItem = canonicalMenu + ".items." + symbol;
                        if (!defaults.isConfigurationSection(defaultItem)) continue;
                        String actualItem = menu + ".items." + symbol;
                        for (String field : List.of("lore", "action", "right_action", "shift_left_action", "shift_right_action", "triggers")) {
                            check(Objects.equals(defaults.get(defaultItem + "." + field), upgraded.get(actualItem + "." + field)),
                                    source.getFileName() + ": " + actualItem + "." + field);
                        }
                        buttons++;
                    }
                }
                String firstSave = Files.readString(copy);
                loader.loadMenuConfig(folder.relativize(copy).toString(), resourcePath);
                check(firstSave.equals(Files.readString(copy)), "idempotent server menu upgrade: " + source);
                menus++;
            }
            System.out.printf("Audited %d server menus and %d button definitions%n", menus, buttons);
        }
    }

    private static YamlConfiguration legacy(String variant, String path) throws Exception {
        String key = path.substring(0, path.length() - ".yml".length()).replace('/', '.') + "." + variant;
        var baseline = resource("menu-lore-migrations.yml").getConfigurationSection(key);
        check(baseline != null, "missing migration baseline: " + key);
        var copy = new YamlConfiguration();
        baseline.getValues(true).forEach((name, value) -> {
            if (!(value instanceof org.bukkit.configuration.ConfigurationSection)) copy.set(name, value);
        });
        return copy;
    }

    private static YamlConfiguration resource(String path) throws Exception {
        try (InputStream stream = MenuLoreMigrationSmokeTest.class.getClassLoader().getResourceAsStream(path);
             InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return YamlConfiguration.loadConfiguration(reader);
        }
    }

    private static void check(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
    }
}
