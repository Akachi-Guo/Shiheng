# 食之以衡（Shiheng · FIBER）

> 端侧离线饮食结构记录 Android 应用｜第二十届全国大学生软件创新大赛（软件设计创新赛）· 赛题四「AI+健康」

「食之以衡」取「衡量结构，而非称量热量」之意。用户用一句话记录一餐（例如「中午吃了糙米饭、红烧排骨和青菜，整体偏油偏咸」），应用在设备本地完成食物识别、份量归一与结构评估，输出七维膳食画像。全部数据保存在应用私有目录，**不申请网络权限**，无账号、无广告、无统计 SDK，也不调用云端模型。

## 仓库内容

| 路径 | 内容 | 版本 |
| --- | --- | --- |
| [`source/ShihengAndroid/`](source/ShihengAndroid/) | Android 原生工程（Kotlin + Jetpack Compose + LiteRT-LM + SQLite 端侧知识库） | **V1.4**（versionName 1.4 / versionCode 5，最新源码） |
| [`knowledge-base/`](knowledge-base/) | 端侧本地食物知识库：建设方案、数据模型、分类体系、种子数据、入库管线、对齐方案与数据包 | **KB-v0.2.0**（2026-12-24 构建） |
| [`apk/Shiheng-v1.3.apk`](apk/) | 已签名的 Release 安装包 | **v1.3**（versionName 1.3 / versionCode 4） |
| [`docs/运行说明.md`](docs/运行说明.md) | 构建命令、工程结构、双层食物匹配、端侧模型接入、数据备份与兼容说明 | 2026-12-25 |

> **源码与 APK 的版本关系**：仓库内源码为 V1.4，在 v1.3 基础上完成了端侧知识库接入改造（`KbDatabase` / `KbDictionary` + `assets/shiheng_kb.db` 精简包）并新增知识库离线用例；V1.4 的编译打包需要在配置好 Android 工具链的环境中执行，因此随仓发布的已构建 APK 为 **v1.3**。V1.4 的打包产物待构建后另行替换 `apk/`。
>
> **端侧模型**：APK 不内置模型权重（`Qwen3-0.6B.litertlm`，约 600 MB，超出 GitHub 单文件限制，故不随仓库分发）。可在应用内「我的 → 关于与隐私 → 导入端侧模型（可选）」导入自备的 `.litertlm` 文件；不导入时全部功能由本地词库 / 知识库 / 规则引擎提供。

## 一、APK

| 项目 | 值 |
| --- | --- |
| 文件 | `apk/Shiheng-v1.3.apk` |
| 包名 | `com.neu.shiheng` |
| 版本 | versionName `1.3` / versionCode `4` |
| 系统要求 | minSdk 24（Android 7.0+），targetSdk 35（Android 15） |
| 大小 | 61,675,216 字节 |
| SHA-256 | `c75904f45d29519c9ab35da34281c28331d1600551da3edff8788569c3faea58` |
| 签名 | APK Signature Scheme v2，Release 签名（`isDebuggable=false`），与 v1.2 同一证书，可直接覆盖升级 |
| 权限 | 清单未声明任何权限：无网络、无存储、无定位 |

v1.3 的端侧食物匹配为人工校验本地词库（898 条、10 个类别），并支持可选端侧小模型；未包含 V1.4 的知识库兜底。

## 二、源码（V1.4）

- **技术栈**：Kotlin 2.4.0、Jetpack Compose（BOM 2024.12.01）、LiteRT-LM 0.19.1、SQLite 本地知识库。
- **构建配置**：AGP 8.7.3，Gradle 8.9，JBR 21.0.13.1，compileSdk 35 / buildToolsVersion 35.0.0 / minSdk 24 / targetSdk 35，Java 17 字节码目标。
- **工程结构**：
  - `app/src/main/java/com/neu/shiheng/`：`MainActivity`、`JournalViewModel`、`llm/LlmManager`（端侧模型加载、推理、60 s 超时保护与降级）、`ui/`（今日 / 报告 / 我的三入口）、`data/`（`FoodDict` 词库、`KbDatabase` + `KbDictionary` 知识库、`LocalParser`、`ModelOutput` 容错解析、`Rules` 规则引擎、`Store` / `Exporter` 存储与导入导出、`Radar` 七维画像）。
  - `app/src/main/assets/shiheng_kb.db`：端侧知识库精简包（约 3.82 MB，启动时复制至私有目录只读加载）。
  - `app/src/test/`：JVM 单元测试（v1.3 基线 32 项 + V1.4 新增 3 项知识库离线用例）。
  - `app/src/debug/`：仅调试包的 `LlmEvalActivity`（Release 包不包含）。
- **构建命令**（需自备 Android SDK、JDK 21 与 Gradle 8.9）：

```bash
cd source/ShihengAndroid
gradle --no-daemon testDebugUnitTest   # JVM 单元测试
gradle --no-daemon assembleRelease     # 签名 Release 包（需自备 keystore.properties）
gradle --no-daemon assembleDebug       # 调试包
```

也可用 Android Studio 直接打开 `source/ShihengAndroid/` 同步运行。

> **签名密钥未随仓库发布**：原工程的 `keystore.properties`、`keystore/`、个人构建脚本 `build_cli.ps1` 与含本机路径的旧说明均已剔除。复现发布包时请提供自己的 `keystore.properties`（`storeFile`、`storePassword`、`keyAlias`、`keyPassword`）；未提供时按 `app/build.gradle.kts` 回退为 debug 签名。

## 三、知识库（KB-v0.2.0）

`knowledge-base/` 是 2026-12-24 构建的端侧本地食物知识库完整交付包，内容含方案文档、SQLite DDL 与字段字典、中英文分类体系、种子数据、入库管线、模型对齐方案、数据包（`shiheng_kb.db` 与分表 CSV）及架构流程图。

| 表 / 项目 | 数量 | 说明 |
| --- | ---: | --- |
| `food` 规范条目 | 9,515 | 中文 1,713（开源 cn-food-mcp 1,691 + 种子 22）／外国 7,802（USDA SR Legacy 7,793 + 种子 9） |
| `nutrition_ext` 扩展营养素 | 163,064 | 维生素、矿物质、脂肪酸等逐条存储（不随端侧精简包下发） |
| `food_alias` 别名 | 16 | 地方名 / 译名 / 简称 / 错写 |
| `category_map` 类别映射 | 14 | 七维画像维度映射 |
| `rule` 膳食规则 | 8 | 依据膳食指南 2022 |
| `portion_ref` 份量参照 | 12 | 常见容器 / 量词 → 克数区间 |
| `dish_template` 菜品模板 | 0 | 复合餐待 OOV 回流后建立 |

端侧精简包（`source/ShihengAndroid/app/src/main/assets/shiheng_kb.db`）可识别词条 7,692 条（十类），仅含名称、类别与别名，不携带营养数值。

**数据来源与许可**

- `cn-food-mcp`（开源中文营养库，MIT 协议，作者 ruffood）：可复用与再分发，快照见 `05_入库管线/raw/cn_food/foods.json`。
- USDA SR Legacy（FoodData Central 公开数据）：按 USDA 要求署名；已排除 Branded 品牌包装食品与质控材料。
- 《中国食物成分表》第 6 版为版权出版物：仅合法使用作结构核对，**不整表再分发**；家常菜营养由原料模板估算并标注 `estimated`。
- 不爬取任何商业 App 私有数据库。

**复跑入库管线**（仅依赖 Python 标准库）：

```bash
cd knowledge-base
python "05_入库管线/build_knowledge_base.py" --out "07_数据包/shiheng_kb.db" --export-dir "07_数据包/csv"
```

## 四、隐私与产品边界

- 记一餐全链路在本机完成：词库 / 知识库 / 推理均在端侧，推理超时 60 s 自动降级到词库。
- 知识库与模型只做识别与归类，不产出千卡、蛋白质等营养数值；评价由确定性规则引擎输出。
- 未提及的食物不补全；模糊量词只输出区间；缺失值置 `NULL`，不以 0 冒充；界面不新增营养数值展示。
- 数据以 JSON / CSV 导出与导入；导入做大小、日期、枚举与数量校验，校验失败不覆盖现有数据。
- 首次安装为空白账本，不预置任何示例记录；示例数据需在「我的 → 数据与备份」中主动载入并可一键退出。
- 本应用仅用于日常饮食结构记录，不提供疾病诊断、血糖预测或治疗建议。

## 五、许可与使用

本仓库为参赛作品，供大赛评审与学习交流查阅。除上述第三方数据按其原许可（cn-food-mcp：MIT；USDA：公开数据署名）使用外，项目代码与文档未另行声明开源许可；未经作者书面许可，请勿商用或二次分发。仓库内容按匿名评审口径整理，不含成员姓名、学校名称与签名密钥。

## 六、参考

- 运行、构建与兼容说明：[`docs/运行说明.md`](docs/运行说明.md)
- 知识库方案与复跑说明：[`knowledge-base/README.md`](knowledge-base/README.md)
