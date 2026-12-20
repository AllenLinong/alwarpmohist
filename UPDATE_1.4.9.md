# ALwarp 1.4.9

- 修复墨端加载插件时缺少 `BasicCommand` 导致的 `NoClassDefFoundError`。
- Paper 继续使用原生命令注册，Bukkit、Spigot 和墨端使用 Bukkit 命令回退路径。
- Paper 专用命令类与插件主类隔离，避免非 Paper 核心在加载主类时解析 Paper API。

升级时请停服备份，并使用 `target/ALwarp-1.4.9-shaded.jar` 替换旧插件包。
