# 中文载具包文件名

版本 `26.44.83+26.2`。Minecraft Java 26.2，Fabric Loader 0.19.3，Fabric API 0.161.0+26.2，Java 25。

## 现象

将有效载具包的 ZIP 文件改为中文名后，服务器在加载前以 `UNSAFE_ARCHIVE` 拒收。

## 根因

`PackSecurity.validateArchiveFileName` 给外部 ZIP 文件名应用了仅含 ASCII 字符的白名单。`PackZipLoader` 在读取清单前执行该校验。

## 修复

在外部 ZIP 文件名白名单中加入汉字范围。既有小写英文文件名仍可用。清单与定义 ID、包内资源路径、符号链接检查和 ZIP 限额沿用原规则。

## 验证

- `./gradlew --offline --no-daemon test build docsCheck verifyApiJar verifyReleaseJar` 通过，447 项测试零失败。包名测试覆盖中文 ZIP、中文加数字、英文旧包、空格、路径分隔符和双向控制字符。
- 在仅回环访问的 Minecraft 专用服，把 16 个用中文重命名的现有 ZIP 放入 `packs/`。运行日志记录 `event=pack.loaded pack=水滴.zip id=aerobatics:droplet type=AIR assets=3`，其余 15 个名称均有相同的加载成功记录。汇总为 `16 definition(s), 110 pack asset(s), 0 removed, 0 error(s)`，服务端正常启动和退出。
- 测试 JAR 的 SHA-256 为 `fa5e5143c3415998525ca62a227d5af6e2c704fc02e1549144d95747842253f7`。本地 ZIP 副本逐一核对 SHA-256，与对应原包一致。
