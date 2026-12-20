# ALwarp 1.4.6

本次更新重点为颜色显示修复，并包含此前的 CraftEngine（CE）菜单图标修复。

## HEX 颜色修复

- 普通消息、菜单标题、物品名称和 Lore 统一支持 HEX 颜色。
- 支持 `&#12ABEF`、`<#12ABEF>`、`&x&1&2&A&B&E&F`、`§#12ABEF` 和原生 `§x§1§2§a§b§e§f`，十六进制字母不区分大小写。
- 修复传统颜色与 MiniMessage 混用时标签不解析的问题，并支持占位符替换后解析颜色。
- MiniMessage 转换为物品使用的 Legacy 文本时保留完整 RGB，不再降为近似的传统颜色。
- 修复缺少 Adventure 时备用解析器中的损坏颜色映射。
- 旧的 `&a`、`&l` 和现有 MiniMessage 配置继续可用，无需删除配置或数据库。

## CraftEngine（CE）图标修复

- 补充修复 PlaceholderAPI Lore 的组件接口失败回退：使用正确的颜色字符串，不再把组件调试文本写进 Lore，保留 HEX 和 CE 图片标签。
- 修复 landmark.default_icon 使用 ce:default:gui_head_size_1 时动态头像的处理：应用 CE 客户端 profile 处理器，player.name 使用地标主人，并保留模型数据。
- CE 客户端显示转换失败时保留原物品和 CE 标识，不再移除标识导致模型丢失；离线主人无皮肤缓存时保留 UUID 和名称，并继续异步获取皮肤。
- 修复 favorite_action_add 等语言文本作为占位符插入后，<#0099DB>、&#0099DB 和 MiniMessage 颜色直接显示为字面文本的问题；保留已解析 RGB 和 CE 图片标签。
- 修复 Lore 中 `<image:命名空间:图片>` 与 HEX 颜色、收藏占位符混用时图片标签被删掉的问题；原有传统颜色写法继续可用。
- 修复 Adventure 反射调用因实现类不可访问而静默回退的问题，备用解析器也保留 CE 图片和位移标签。
- 包含此前版本对 CE 菜单图标材质显示的修复。
- CE 重载后清理插件物品缓存并重新加载菜单配置，避免继续使用旧图标数据。

## 配置示例

```yaml
title: '&#12ABEF玩家地标'
name: '<#FFAA33>传送按钮</#FFAA33>'
lore:
  - '&7点击传送到 &#55CCFF%name%'
```

YAML 中的颜色文本请用引号包裹。裸 `#12ABEF` 不作为颜色代码。

## 安装

停服并备份后，用 `target/ALwarp-1.4.6-shaded.jar` 替换旧插件；不要同时保留两个版本。完整包包含数据库依赖。

回归测试见 `tests/README.md`。本次自动检查不替代实际服务器上的 GUI 显示验证。
