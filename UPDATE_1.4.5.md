# ALwarp 1.4.5 更新公告

## 修复内容

- 修复 Paper/Folia 原生描述文件将 Folia 支持误写为嵌套 `folia.supported`，改为顶层 `folia-supported: true`，解决 Folia 及其分支在加载阶段拒绝插件的问题；原有 Folia 调度适配保留。
- 修复 Paper 原生插件在启用时调用 `JavaPlugin#getCommand()` 引发的 `UnsupportedOperationException`，对应 `error.log` 中 Paper 26.1.2 build 74 的启动失败。
- 将命令注册统一放到 `onEnable()`，使用实际加载的插件描述中的命令声明选择注册方式。Paper 原生插件通过 `LifecycleEvents.COMMANDS` 注册 `/alwarp`，`plugin.yml` 加载方式继续绑定 Bukkit 命令执行器及补全器。
- 主命令与自定义别名共用同一个命令处理器，保留现有权限检查、命令补全和配置重载行为。
- 适配 Paper 命令补全的空参数数组，使 `/alwarp ` 能正常提示子命令；`plugin.yml` 加载方式使用 YAML 中的权限声明，避免重复注册权限。
- 修复完整依赖包重定位 SQLite 类名后导致的 JNI `UnsatisfiedLinkError`。SQLite 保留原始 `org.sqlite` 包名，使其 Java 类与原生库符号一致。

## 验证结果

- Maven 编译及普通包、完整依赖包打包通过。
- Folia 声明修复后重新打包，已检查普通包和完整依赖包内的 `paper-plugin.yml`、`plugin.yml` 均含顶层 `folia-supported: true` 且与源文件一致；本次未在 Shiroha 上实机验证。
- 完整依赖包的 SQLite JNI 加载及内存数据库中文数据读写检查通过。
- Paper 26.1.2 build 74 原生插件加载方式检查通过。
- Paper 26.1.2 build 74 的 `plugin.yml` 加载方式检查通过。
- Paper 26.3 build 181 原生插件加载方式检查通过。
- 实际服务器检查覆盖插件启用、权限注册、主命令及命名空间命令、自定义别名、空前缀/部分前缀补全、配置重载及别名关闭/改名。可复用检查见 `tests/README.md`。

## 升级说明

- 替换旧 jar 后重启服务器，无需修改配置或数据库。
- 推荐使用 `target/ALwarp-1.4.5-shaded.jar`，已内嵌运行时依赖。
- `target/ALwarp-1.4.5.jar` 为普通包，继续使用现有依赖加载器。

参考：[Paper 官方命令注册说明](https://docs.papermc.io/paper/dev/command-api/basics/registration/)。
