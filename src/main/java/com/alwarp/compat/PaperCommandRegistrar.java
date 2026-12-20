package com.alwarp.compat;

import com.alwarp.ALwarp;
import com.alwarp.command.ALwarpCommand;
import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;

import java.util.Collection;
import java.util.List;

/**
 * Paper 原生插件的命令注册适配层。
 *
 * 该类与 Bukkit 插件主类分开，避免 Mohist 等核心在加载主类时解析 Paper
 * 专用类型。只有 Paper 原生插件路径才会调用这里。
 */
public final class PaperCommandRegistrar {
    private PaperCommandRegistrar() {
    }

    public static boolean register(ALwarp plugin, ALwarpCommand handler) {
        try {
            plugin.getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event ->
                    event.registrar().register("alwarp", "地标管理主命令", new BasicCommand() {
                        @Override
                        public void execute(CommandSourceStack stack, String[] args) {
                            handler.onCommand(stack.getSender(), null, "alwarp", args);
                        }

                        @Override
                        public Collection<String> suggest(CommandSourceStack stack, String[] args) {
                            String[] completionArgs = args.length == 0 ? new String[]{""} : args;
                            List<String> suggestions = handler.onTabComplete(stack.getSender(), null, "alwarp", completionArgs);
                            return suggestions == null ? List.of() : suggestions;
                        }
                    }));
            return true;
        } catch (LinkageError | RuntimeException error) {
            plugin.getLogger().warning("Paper command API unavailable, falling back to Bukkit command registration: "
                    + error.getClass().getSimpleName());
            return false;
        }
    }
}
