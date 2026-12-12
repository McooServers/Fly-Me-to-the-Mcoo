# .aerobatics.2 固定翼镜头联调

## 现象

玩家低头或抬头后开启特技飞行，相机保留接管时的俯仰偏移。

## 根因与修复

第一人称以玩家的头部角度作为相机基准，再叠加机身姿态。第三人称也会叠加载具包的固定俯仰。临时相机句柄增加可选的俯仰锁定接口。Aerobatics 1.0.5 在固定翼接管时启用，使相机相对机身俯仰为 0°。飞行物理和线上的输入协议沿用 .aerobatics.2。

## 验证

- Minecraft Java 26.2，Fabric Loader 0.19.3，Fabric API 0.159.0+26.2。两个独立实例通过 127.0.0.1 联机。
- 房主用原 .aerobatics.2，客机使用本兼容版和 Aerobatics 1.0.5。玩家从低头 42° 接管时镜头归零，固定翼俯仰达到约 −134.5°，镜头继续跟随。换乘直升机后仍以普通三轴接管，保留 48° 俯仰限制。
- FlightAssistant 的俯仰梯在第一人称和 F5 后视分别读到水平 0° 与抬头约 23°。水平环顾时仍读取机身俯仰。F5 前视沿用 FlightAssistant 的镜像显示规则。
- 构建核验运行 test、docsCheck、verifyApiJar 和 verifyReleaseJar。
