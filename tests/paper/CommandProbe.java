package test;

import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

public final class CommandProbe extends JavaPlugin {
    @Override
    public void onEnable() {
        Bukkit.getScheduler().runTaskLater(this, () -> {
            try {
                Plugin plugin = Bukkit.getPluginManager().getPlugin("ALwarp");
                require(plugin != null && plugin.isEnabled(), "ALwarp enabled");
                getLogger().info("LOADED_META=" + plugin.getPluginMeta().getClass().getName());
                require(Bukkit.getPluginManager().getPermission("alwarp.use") != null, "permission registered");
                check("alwarp");
                check("alwarp:alwarp");
                check("warpfix");
                check("alwarp:warpfix");
                require(Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "alwarp reload"), "reload dispatch");
                check("alwarp");
                check("warpfix");
                plugin.getConfig().set("custom_commands.enabled", false);
                plugin.saveConfig();
                require(Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "alwarp reload"), "disable aliases reload");
                Command disabledAlias = Bukkit.getCommandMap().getCommand("warpfix");
                require(disabledAlias == null || disabledAlias.tabComplete(
                        Bukkit.getConsoleSender(), "warpfix", new String[]{"h"}, null).isEmpty(),
                        "disabled alias has no completions");
                check("alwarp");
                plugin.getConfig().set("custom_commands.enabled", true);
                plugin.getConfig().set("custom_commands.aliases", List.of("warpfix2"));
                plugin.saveConfig();
                require(Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "alwarp reload"), "rename alias reload");
                check("warpfix2");
                check("alwarp");
                getLogger().info("ALWARP_COMPATIBILITY_PASS");
            } catch (Throwable ex) {
                getLogger().log(java.util.logging.Level.SEVERE, "ALWARP_COMPATIBILITY_FAIL", ex);
            } finally {
                Bukkit.shutdown();
            }
        }, 60L);
    }

    private void check(String label) {
        Command command = Bukkit.getCommandMap().getCommand(label);
        require(command != null, label + " registered");
        getLogger().info("COMMAND_CLASS " + label + " " + command.getClass().getName());
        require(command.execute(Bukkit.getConsoleSender(), label, new String[]{"help"}), label + " execution");
        List<String> emptyCompletions = command.tabComplete(Bukkit.getConsoleSender(), label, new String[]{""}, null);
        getLogger().info("COMPLETIONS " + label + " " + emptyCompletions);
        require(emptyCompletions.contains("help"), label + " empty prefix completion");
        require(command.tabComplete(Bukkit.getConsoleSender(), label, new String[]{"h"}, null).contains("help"),
                label + " partial prefix completion");
    }

    private void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        getLogger().info("PASS " + message);
    }
}
