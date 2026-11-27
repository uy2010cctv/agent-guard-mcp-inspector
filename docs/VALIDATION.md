# #NEW-JB-01 工程交付与验收记录

日期：2026-11-27。写入范围仅为本工程目录。未修改外层看板、账本、共享记忆、Git 元数据或系统工具链。

## 已交付

- Gradle 8.10.2 / Kotlin 2.0.21 / IntelliJ Platform Gradle Plugin 2.2.1 工程配置，JDK 21，最低平台 242，唯一模块依赖 `com.intellij.modules.platform`。
- 19 个主 Kotlin 源文件：不可变模型、严格 JSON 解析、共享规则、安全扫描、Token 分析、目录作用域漂移分析、脱敏导出、Marketplace 授权、IDE 检查与 QuickFix、ToolWindow、状态栏、设置、审计/导出/模板/授权操作。
- 5 个 JUnit 5 测试套件，28 个普通测试方法，加 25 个由共享 JSON 驱动的动态安全向量。测试代码已写出，**没有在本机运行 JVM 测试**。
- 插件描述符、8 个扩展/动作类引用、明暗两套 40×40 Marketplace 图标、16×16 IDE 图标、检查说明、三份安全初始化模板。
- CI 执行静态检查、校验器回归测试，然后执行 `test buildPlugin verifyPlugin`；成功后上传插件 ZIP，失败时保留验证报告。已配置 IC/PC/WS/GO 2024.2.4 的 Verifier 目标；Android Studio 仍需补充实际安装包目标验证。
- 英文商店文案、价格/试用配置步骤、夏树科技 Vendor/收款资料清单、README、发布清单、官方来源记录和第三方许可说明。

## 已实际执行

| 检查 | 实际结果 | 边界 |
| --- | --- | --- |
| `python3 -B scripts/static_verify.py` | 退出码 0 | 支持的 XML 结构契约、8 个类引用、24 个 Kotlin 文件词法/包声明、SVG、Gradle/CI/JDK 配置、授权门控、PEM 解析 |
| 共享安全向量 | 10 条正则规则、25 个向量通过 Python 对照校验 | 不等于 Kotlin 引擎已执行 |
| `python3 -B -m unittest discover -s scripts -p test_static_verify.py -v` | 13 项通过，退出码 0 | 能拒绝类路径、扩展点、包名、括号、图标、JDK、产品码、绕过开关和规则退化等破坏性变更 |
| `sh -n gradlew` | 退出码 0 | 仅验证 shell 启动器语法 |

完整输出：[static-verify.log](static-verify.log)、[validator-tests.log](validator-tests.log)。Python 校验不依赖第三方库，不启动网络，不产生 `.pyc`。回归测试临时目录位于本工程内并由测试清理；没有下载 IDE/JDK/Gradle，没有依赖副本或下载分片。

## 尚未验证，不能声称通过

**尚需在 JDK 21 / GitHub Actions 环境跑通 Gradle 编译与 JetBrains Plugin Verifier。** 本机没有 JDK/Gradle，未执行 `./gradlew test`、`buildPlugin`、`verifyPlugin` 或 `runIde`，未产出编译后的 Marketplace ZIP，未观察 IDE 界面或真实授权。不能据静态检查保证首次编译、所有 IDE/版本兼容或实际试用成功。

`gradlew` 是调用已安装 Gradle 的透明源码启动器，非含二进制 JAR 的标准 Gradle Wrapper。CI 通过 setup-gradle 安装固定版本，推送后无需本机安装 Java。README 提供在 JDK 主机生成官方 Wrapper 的命令。

Token 结果是明确标注的多语言加权估算，不是模型精确计费数。漂移检测是有限的显式指令分析，不是通用语义证明或合规认证。扫描截断和禁用规则会写入报告范围说明。

## 外部信息缺口与上架路径

真实 vendor 邮箱未提供，因此 `plugin.xml` 的可选 `email` 属性暂未设置，未编造邮箱。`AGUARD` 是申请使用的产品码，未获得 JetBrains 已批准的证据。后台尚未配置实际价格或试用；30 天试用不能通过 XML 自行生效。主页访问、真实 Vendor 身份、EULA、银行资格、签名、Marketplace 审核及任何收款均未验收。

下一步：以本目录内容为独立 GitHub 仓库根目录推送 → 等待 Actions 全绿并阅读报告 → 下载产物中的安装 ZIP → 完成 IDE/授权实测及真实邮箱、产品码、Vendor/Sales Info 配置 → 提交 Marketplace 审核。详见 [发布清单](../marketplace/RELEASE_CHECKLIST.md)。
