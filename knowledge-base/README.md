# 本地食物知识库 · 交付说明（KB-v0.2.0）

项目：食之以衡（FIBER）｜端侧离线饮食记录 App
目录：`_知识库建设方案_20261224/`

## 一、当前实跑对账

| 项目 | 数量 | 说明 |
| --- | --- | --- |
| food 规范条目 | 9,515 | 中文 1,713（cn-food-mcp 1,691 + 种子中文 22）／外国 7,802（USDA SR Legacy 7,793 + 种子外国 9） |
| nutrition_ext 扩展营养素 | 163,064 | 维生素/矿物质/脂肪酸等逐条存储 |
| food_alias 别名 | 16 | 地方名/译名/简称/错写，后续随 OOV 增补 |
| category_map 类别映射 | 14 | 七维大类 → 画像维度 |
| rule 膳食规则 | 8 | 依据膳食指南 2022 |
| portion_ref 份量参照 | 12 | 常见容器/量词 → 克数区间 |
| dish_template 菜品模板 | 0 | 复合餐待 OOV 回流后建模板 |

## 二、目录结构

```
01_方案_本地食物知识库建设规划.md   主方案（口径/规模/数据源/结构/管线/对齐）
02_数据模型/
  knowledge_schema.sql             SQLite/Room 建表 DDL（8 张表）
  字段字典.csv                      字段/类型/枚举/约束/备注
03_分类体系/
  taxonomy_cn.csv                  中餐大类/细类/维度/示例
  taxonomy_en.csv                  USDA 28 类 → 本库编码（Branded/质控排除）
04_种子数据/
  foods_seed.csv                   规范条目种子
  food_alias_seed.csv              别名种子
  category_map_seed.csv            类别映射种子
  rule_seed.csv                    膳食规则种子
  portion_ref_seed.csv             份量参照种子
05_入库管线/
  build_knowledge_base.py          读取—清洗—校验—入库—导出（仅标准库）
  raw/cn_food/foods.json           cn-food-mcp（MIT）中文源快照
  raw/usda/sr_legacy.zip           USDA SR Legacy 公开数据快照
06_模型对齐/
  模型识别与知识库对齐方案.md        L1/L2/L3 三层 + 分阶段路线 + 评测
  alignment_dataset_schema.json    抽取-对齐样本格式与示例
07_数据包/
  shiheng_kb.db                    正式 SQLite 库
  csv/*.csv                        分表导出（随包下发）
08_可视化/
  知识库架构与模型对齐流程.html      架构/链路/阶段示意图
```

## 三、复跑命令

```powershell
python 05_入库管线\build_knowledge_base.py `
  --out 07_数据包\shiheng_kb.db `
  --export-dir 07_数据包\csv
```

可选参数：
- `--no-cn-food`：不接入 cn-food-mcp 中文源
- `--with-usda <目录>`：指定 USDA 落地目录（默认 `raw/usda`）
- `--with-cn-fct <目录>`：接入合法获取的中文成分表（预留）

管线仅依赖 Python 标准库；`kb_meta` 记录版本、条目对账与校验值。

## 四、合规边界

- 中文源 `cn-food-mcp`：MIT 协议（作者 ruffood），可复用与再分发。
- USDA SR Legacy：FoodData Central 公开数据，按 USDA 要求署名；**Branded 品牌包装食品、质控材料已排除**。
- 中国食物成分表第 6 版为版权出版物：仅合法使用，不整表再分发；菜品营养由原料模板估算并标 `estimated`。
- 不爬取薄荷/下厨房等商业 App 私有库。

## 五、口径与原则（沿用现有产品边界）

- 模型只做语言抽取，**不产出营养数值**；事实由本地知识库提供，评价由确定性规则引擎出七维画像。
- 未提及不补全；模糊量词只出区间，不出单点克数；缺失一律置 `NULL`，不用 0 冒充。
- 微量营养素源数据中的 0 多为"未检出/未测定"，不落扩展表；宏量全 0 标低可信。
- 全链路离线；知识包与模型分别版本化下发。

## 六、待补 / 迭代项

1. 合法授权的中文成分表电子化条目接入（`--with-cn-fct` 预留）。
2. 家常菜菜品模板：由 OOV 与复合餐回流，补 `dish_template`。
3. 高频外国食物中文译名、中文地方名/别名扩充。
4. 中文源 `other` 队列人工复核归类；USDA 复合餐类别细化。
5. FNDDS 200M 调查食物数据包视需要在 P2 补入。
6. 模型侧：按 P1 评测指标（命中率@1/@5、OOV、校正项）再决定是否上 LoRA。
