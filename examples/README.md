# 水滴航天器样例

将 `droplet` 目录内的文件打包为 `水滴.zip`，确保 `manifest.json` 和 `vehicle.json` 位于压缩包根目录。将 ZIP 放入服务器的 `config/flymetothemcoo/packs/`。水滴的载具 ID 为 `aerobatics:droplet`，可在末地召唤。中文 ZIP 名需 FlyMe `26.44.83+26.2` 或更新版本。

机库名称读取 `vehicle.json` 的 `display.name`，当前值为「Droplet / 水滴」。要设置固定简介，可填写 `display.description`。要区分游戏语言，可在包内添加 `lang/zh_cn.json` 和 `lang/en_us.json`，再配置 `display.name_key` 和 `display.description_key`。

Fly 客户端提供普通飞行、机身模型和尾部效果。独立的 Mcoo Aerobatics 客户端附属可提供三轴特技操纵和 Controlify 映射。
