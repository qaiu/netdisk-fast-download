## 更新内容

- 蓝奏密码页跨站 ajax（#316）：
  - 密码页请求 ajax 时补齐与浏览器一致的跨站头：`Origin` 和 `Sec-Fetch-Site: cross-site`。原先空 body 会被报成空响应，甚至触发 NPE；现在空 body 不再按空响应处理。
  - 2026-11-29 14:19 Asia/Shanghai 在 249 用 `792d721` 解析 `https://wwaov.lanzouw.com/iNUOu4hbih4h`（密码 `1t54`），得到 `2311.exe` / 64.9 M / 68052582 字节，直链主机 `exe2.webgetstore.com`。只解析直链，没有完整下载文件体。
- 123 单文件分享下载改为 v2 App-Version 149（#313）。
- Maven 解析器模块版本改为 10.2.7。不使用 10.2.6：Maven Central 已有 `cn.qaiu:parser:10.2.6`，发布时间早于 #313 / #316。

## 限制

- 蓝奏加密分享的云端验证只解析了直链，没有完整下载并核对文件体。
- 本说明中的版本号变更，不等于已经把 parser 发布到 Maven Central。发布时需要发 10.2.7，不是 10.2.6。
