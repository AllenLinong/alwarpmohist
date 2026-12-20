# ALwarp 1.4.4 更新公告

## 更新内容

- triggers 中的 `close` 执行后自动停 1t 再执行后续动作，可与 delay 叠加（`close` + `delay: 2t` 共 3t），避免同 tick 关闭/打开界面冲突。

## 使用提示

- 要打开其他插件的菜单（如 TrMenu），**务必先写 `close`**，再执行打开命令：

  ```yaml
  triggers:
    left:
      - "close"
      - "delay: 2t"
      - "command: trmenu open mine"
  ```

## 升级说明

- 版本号更新至 `1.4.4`，替换 jar 后重启服务器即可，无需改动现有配置。
