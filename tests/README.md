# 兼容性回归检查

先执行 `mvn package`。

## HEX 颜色检查

执行 `mvn dependency:build-classpath -Dmdep.outputFile=target/test-classpath.txt` 后，在 PowerShell 中运行：

```powershell
$classpath = (Get-Content -Encoding UTF8 target/test-classpath.txt -Raw).Trim()
java '-Dfile.encoding=UTF-8' -cp "target/classes;$classpath" tests/HexColorSmokeTest.java
```

覆盖 HEX 格式、MiniMessage/传统颜色混用、RGB 序列化与重复解析、消息前缀及占位符、非法输入和备用解析器。通过时输出 `HEX colors, mixed formats, RGB round trips and fallback passed`。

## Lore 图片标签检查

使用上面的依赖 classpath，在 PowerShell 中运行：

```powershell
java '-Dfile.encoding=UTF-8' -cp "target/classes;$classpath" tests/LoreImageSmokeTest.java
```

覆盖 CE 图片标签与 HEX、传统颜色混用，收藏占位符替换、重复渲染及备用解析器保留图片和位移标签。通过时输出 `Lore images, HEX colors, placeholder replacements and fallback passed`。此检查验证标签保留，实际图片需在已安装对应 CE 图片和资源包的服务器上确认。

## CE 默认头像检查

使用同一依赖 classpath，在 PowerShell 中运行：

```powershell
$sources = @(Get-ChildItem tests/ce-head -Recurse -Filter *.java | ForEach-Object { $_.FullName })
javac -proc:none -encoding UTF-8 -cp "target/classes;$classpath" -d target/ce-head-tests @sources tests/CeHeadSmokeTest.java
java -Dfile.encoding=UTF-8 -cp "tests/ce-head;target/ce-head-tests;target/classes;$classpath" CeHeadSmokeTest
```

检查 CE 两种 ID 前缀、不同地标拥有者的独立头像及参数、跳过 ProfileProcessor 的网络准备和应用阶段、其他处理器的模型数据保留、转换失败不移除 CE 标识，以及无缓存离线主人的 UUID/名称回退。tests/ce-head 中是按本地 CE API 签名建立的测试替身，不会打入插件包，也不能代替真实 CE 和资源包的客户端显示验证。

新版 CE（处理器使用上下文中的物品、NBT 使用 Sparrow 包）还需单独运行：

```powershell
$legacyRoot = (Resolve-Path tests/ce-head).Path
$modernRoot = (Resolve-Path tests/ce-head-modern).Path
$sources = @(Get-ChildItem tests/ce-head -Recurse -Filter *.java | Where-Object {
    $relative = $_.FullName.Substring($legacyRoot.Length + 1)
    -not $relative.StartsWith('net\momirealms\craftengine\libraries\') -and -not (Test-Path (Join-Path $modernRoot $relative))
} | ForEach-Object { $_.FullName })
$sources += @(Get-ChildItem tests/ce-head-modern -Recurse -Filter *.java | ForEach-Object { $_.FullName })
javac -proc:none -encoding UTF-8 -cp "target/classes;$classpath" -d target/ce-head-modern-tests @sources tests/CeHeadSmokeTest.java
java -Dfile.encoding=UTF-8 -cp "tests/ce-head;target/ce-head-modern-tests;target/classes;$classpath" CeHeadSmokeTest
```

两组检查同时覆盖渲染中途异常不污染原物品、已有打开者皮肤必须替换为拥有者，以及已有拥有者皮肤保持不变。新版测试也验证处理器替换上下文物品后仍保留模型数据。

## PlaceholderAPI 颜色回退检查

编译上述 CE 头像测试替身后运行：

```powershell
java -Dfile.encoding=UTF-8 -cp "tests/ce-head;target/ce-head-tests;target/classes;$classpath" tests/PlaceholderColorSmokeTest.java
```

此检查模拟 PAPI 返回带 HEX 的收藏动作，并强制组件 Lore 接口失败，验证名称和备用 Lore 仍解析颜色且保留 CE 图片，而不是显示组件调试文本。

## 完整包 SQLite 检查

```bash
java -cp target/ALwarp-1.4.8-shaded.jar tests/SQLiteShadedSmokeTest.java
```

此检查使用完整包中的 SQLite 驱动和原生库，在内存数据库中写入并读取中文地标名及价格。成功时输出 `Shaded SQLite JNI and database access passed`。

## Paper 启动及命令检查

`paper/CommandProbe.java` 是测试插件，仅用于隔离测试服。它会修改 ALwarp 的自定义命令配置，并在检查结束后关闭测试服。

在装有 Java 25、已启动过一次的 Paper 测试服上，将 `PAPER_TEST_SERVER` 设置为该测试服目录，然后编译测试插件：

```bash
PAPER_TEST_CLASSPATH=$(rg --files "$PAPER_TEST_SERVER/libraries" -g '*.jar' | paste -sd: -)
mkdir -p target/paper-test-classes
javac --release 21 -cp "$PAPER_TEST_CLASSPATH" -d target/paper-test-classes tests/paper/CommandProbe.java
jar --create --file target/ALwarpCommandProbe.jar -C target/paper-test-classes . -C tests/paper plugin.yml
```

将 `ALwarpCommandProbe.jar` 和 `ALwarp-1.4.8-shaded.jar` 放入测试服 `plugins/`，在 `plugins/ALwarp/config.yml` 中设置：

```yaml
custom_commands:
  enabled: true
  aliases: [warpfix]
```

启动测试服，检查日志出现 `ALWARP_COMPATIBILITY_PASS`，且没有 `ALWARP_COMPATIBILITY_FAIL`。检查覆盖插件启用、权限注册、主命令及带命名空间的命令、自定义别名、空前缀及部分前缀补全、配置重载和别名关闭/改名。

对 `paper-plugin.yml` 原生加载方式和移除该描述文件后的 `plugin.yml` 加载方式分别检查。
