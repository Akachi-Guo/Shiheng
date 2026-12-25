-- =============================================================================
-- 食之以衡 · 本地食物知识库 Schema（SQLite / Room 可直接映射）
-- 版本: KB-v0.1.0   日期: 2026-12-24
-- 说明:
--   1. 事实数据（营养、类别、属性）只进知识库，端侧模型不生成营养数值。
--   2. 营养字段默认按「每 100 g 或 100 ml」计；饮品/液体按 100 ml。
--   3. 与开发文档数据类对齐：FoodItem(name, quantity, qLow, qHigh, method, category, confidence)
--   4. 本 schema 在原六子库（基础食物/菜品模板/份量参照/营养成分/分类映射/膳食规则）基础上扩展。
-- =============================================================================

PRAGMA foreign_keys = ON;

-- -----------------------------------------------------------------------------
-- 1. 规范食物主表（原料 / 菜品 / 饮品 / 加工食品 / 调味 / 零食）
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS food (
    food_id          TEXT PRIMARY KEY,              -- 规范 ID，如 cn-raw-000123 / en-fndds-12345
    name_std         TEXT NOT NULL,               -- 规范名（简体中文；外国食物附通用译名）
    food_type        TEXT NOT NULL,               -- raw 原料 | dish 菜品 | beverage 饮品 | processed 加工食品 | condiment 调味 | snack 零食
    category_code    TEXT NOT NULL,               -- 七维大类，见 taxonomy_cn.csv
    subcategory      TEXT,                        -- 细类（如 绿叶菜/红肉/焙烤面点）
    cuisine_region   TEXT NOT NULL DEFAULT 'cn', -- cn 中餐 | en 外国 | mixed 融合
    -- 营养成分（每 100 g/ml；缺失置 NULL，禁止用 0 冒充缺失）
    energy_kcal      REAL,
    protein_g        REAL,
    fat_g            REAL,
    carb_g           REAL,
    sodium_mg        REAL,
    fiber_g          REAL,                         -- 可选
    nutri_basis      TEXT,                        -- measured 检测 | calculated 计算 | estimated 估算 | unknown
    nutri_confidence TEXT,                        -- high | medium | low
    edible_part      REAL,                         -- 可食部比例 0–1（原料适用）
    -- 七维规则属性（布尔/标记，供规则引擎直接读取）
    attr_whole_grain INTEGER DEFAULT 0,           -- 全谷/杂粮
    attr_legume      INTEGER DEFAULT 0,           -- 大豆/杂豆
    attr_nut         INTEGER DEFAULT 0,            -- 坚果
    attr_dairy       INTEGER DEFAULT 0,           -- 奶类
    attr_dark_veg    INTEGER DEFAULT 0,           -- 深色蔬菜
    attr_processed_meat INTEGER DEFAULT 0,        -- 加工肉
    attr_fried       INTEGER DEFAULT 0,           -- 典型油炸/油煎
    attr_pickled     INTEGER DEFAULT 0,           -- 腌制/酱卤
    attr_sugary_drink INTEGER DEFAULT 0,           -- 含糖饮品
    -- 溯源与版本
    source           TEXT,                        -- 数据来源标识
    source_version   TEXT,
    review_status    TEXT NOT NULL DEFAULT 'pending', -- pending 待核 | verified 已核 | estimated 估算
    note             TEXT,
    extra_attrs      TEXT,                        -- JSON 预留位：未建模的自定义属性/标签
    created_at       TEXT,
    updated_at       TEXT,
    UNIQUE(name_std, food_type, cuisine_region)
);

CREATE INDEX IF NOT EXISTS idx_food_category ON food(category_code);
CREATE INDEX IF NOT EXISTS idx_food_region  ON food(cuisine_region);

-- -----------------------------------------------------------------------------
-- 2. 别名表（别名 / 俗称 / 地方名 / 外文译名 / 简称 / 常见错写）
--    归一匹配入口：原文 → 别名 → food_id
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS food_alias (
    alias_id    TEXT PRIMARY KEY,
    food_id     TEXT NOT NULL,
    alias       TEXT NOT NULL,
    alias_type  TEXT NOT NULL,                    -- alias 别名 | local 地方名 | foreign 外文/译名 | short 简称 | typo 错写
    lang        TEXT DEFAULT 'zh',
    source      TEXT,
    FOREIGN KEY (food_id) REFERENCES food(food_id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_alias_text ON food_alias(alias);
CREATE INDEX IF NOT EXISTS idx_alias_food ON food_alias(food_id);

-- -----------------------------------------------------------------------------
-- 2b. 营养素扩展表（预留扩展空间）
--     主表只存核心宏量；其余维生素/矿物质/水分等逐条存此表，新增营养素无需改表结构。
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS nutrition_ext (
    ext_id       TEXT PRIMARY KEY,
    food_id      TEXT NOT NULL,
    nutrient_code TEXT NOT NULL,                  -- 如 vitamin_c / calcium / iron
    name_cn      TEXT,
    value        REAL,                            -- 缺失置 NULL，禁止用 0 冒充
    unit         TEXT,
    source       TEXT,
    source_version TEXT,
    FOREIGN KEY (food_id) REFERENCES food(food_id) ON DELETE CASCADE,
    UNIQUE(food_id, nutrient_code)
);

CREATE INDEX IF NOT EXISTS idx_ext_food ON nutrition_ext(food_id);

-- -----------------------------------------------------------------------------
-- 3. 菜品模板表（复合菜品 → 原料集合 + 典型做法 + 变异提示）
--    整菜不强行绑定单一营养值；七维画像按原料类别聚合。
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS dish_template (
    template_id     TEXT PRIMARY KEY,
    food_id         TEXT NOT NULL,                -- 对应 food 表中 food_type='dish'
    ingredient_ids  TEXT,                         -- JSON 数组：原料 food_id 列表（可含比例）
    typical_method  TEXT,                         -- 典型烹饪方式：蒸/煮/炒/红烧/油炸/烤/拌…
    variant_note    TEXT,                         -- 配方变异提示（重油/重糖/荤素版本差异）
    nutrition_basis TEXT,                         -- dish 营养估算口径：原料加权 / 参照相似菜 / unknown
    source          TEXT,
    FOREIGN KEY (food_id) REFERENCES food(food_id) ON DELETE CASCADE
);

-- -----------------------------------------------------------------------------
-- 4. 份量参照表（口语量词/容器 → 克数区间，不输出单点精确值）
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS portion_ref (
    portion_id   TEXT PRIMARY KEY,
    food_id      TEXT,                            -- NULL 表示通用参照；非空表示适用该食物/类别
    category_code TEXT,                           -- 适用大类（food_id 为空时使用）
    container    TEXT NOT NULL,                  -- 碗/杯/个/盘/块/勺/串…
    q_low_g      REAL NOT NULL,                   -- 区间下界（g）
    q_high_g     REAL NOT NULL,                   -- 区间上界（g）
    scene        TEXT,                            -- 场景：家常/外卖/餐厅…
    source       TEXT
);

CREATE INDEX IF NOT EXISTS idx_portion_food ON portion_ref(food_id);
CREATE INDEX IF NOT EXISTS idx_portion_cat ON portion_ref(category_code);

-- -----------------------------------------------------------------------------
-- 5. 分类映射表（大类 → 七维维度的归属映射；规则引擎读取，避免散落在代码里）
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS category_map (
    category_code TEXT PRIMARY KEY,
    dimension     TEXT NOT NULL,                  -- diversity 多样性 | veg_fruit 蔬果 | staple 主食 | protein 蛋白来源 | dairy_nut 奶豆坚果 | oil_salt_sugar 油盐糖 | hydration 饮水
    label_cn      TEXT NOT NULL,
    sort_order    INTEGER DEFAULT 0
);

-- -----------------------------------------------------------------------------
-- 6. 膳食规则库（沿用现有设计：规则 ID + 指南依据 + 阈值 + 解释 + 版本）
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS rule (
    rule_id      TEXT PRIMARY KEY,
    dimension    TEXT NOT NULL,
    guide_ref    TEXT,                            -- 参考指南条目（如 膳食指南2022 第X条）
    threshold    TEXT,                            -- 阈值/条件（JSON 或自然语言）
    advice_text  TEXT,                            -- 解释/建议文案
    audience     TEXT DEFAULT 'adult',
    rule_version TEXT NOT NULL,
    enabled      INTEGER DEFAULT 1
);

-- -----------------------------------------------------------------------------
-- 7. 知识库版本元信息（随包下发，导入时做版本/校验比对）
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS kb_meta (
    kb_version   TEXT PRIMARY KEY,
    built_at     TEXT,
    food_count  INTEGER,
    alias_count INTEGER,
    source_note  TEXT,
    checksum    TEXT
);
