# -*- coding: utf-8 -*-
"""
食之以衡 · 本地知识库构建管线（框架可运行版）
================================================
职责: 读取来源数据 → 清洗归一 → 类别/营养校验 → 写入 SQLite → 导出数据包 CSV + 对账元信息。

设计原则:
  1. 营养事实只来自来源数据，模型不生成营养值；缺失一律置 NULL，不用 0 冒充。
  2. 来源分「种子手工 / USDA FDC / 中国成分表(合法获取)」三类，逐条留 source 与 review_status。
  3. 本脚本仅用 Python 标准库，便于在无第三方环境的机器上复跑。

目录约定(相对本脚本):
  ../02_数据模型/knowledge_schema.sql
  ../04_种子数据/foods_seed.csv
  ../04_种子数据/food_alias_seed.csv
  ../06_模型对齐/  (评测样本格式见该目录)

用法:
  python build_knowledge_base.py --out ../shiheng_kb.db
  python build_knowledge_base.py --out ../shiheng_kb.db --with-usda ../raw/usda
  python build_knowledge_base.py --out ../shiheng_kb.db --with-cn-fct ../raw/cn_fct
"""
import argparse
import csv
import hashlib
import io
import json
import re
import sqlite3
import zipfile
from datetime import datetime
from pathlib import Path

# -----------------------------------------------------------------------------
# 配置
# -----------------------------------------------------------------------------
BASE = Path(__file__).resolve().parent
SCHEMA_SQL = BASE / ".." / "02_数据模型" / "knowledge_schema.sql"
SEED_FOODS = BASE / ".." / "04_种子数据" / "foods_seed.csv"
SEED_ALIAS = BASE / ".." / "04_种子数据" / "food_alias_seed.csv"
SEED_CATMAP = BASE / ".." / "04_种子数据" / "category_map_seed.csv"
SEED_RULE = BASE / ".." / "04_种子数据" / "rule_seed.csv"
SEED_PORTION = BASE / ".." / "04_种子数据" / "portion_ref_seed.csv"
RAW_CN = BASE / "raw" / "cn_food"
RAW_USDA = BASE / "raw" / "usda"

VALID_FOOD_TYPE = {"raw", "dish", "beverage", "processed", "condiment", "snack"}
VALID_REGION = {"cn", "en", "mixed"}
VALID_CATEGORY = {
    "grain_staple", "vegetable", "fruit", "meat_livestock", "meat_poultry",
    "aquatic", "egg", "milk", "legume", "nut", "processed_sweet",
    "beverage", "condiment", "other",
}


# -----------------------------------------------------------------------------
# 工具函数
# -----------------------------------------------------------------------------
def read_csv(path: Path):
    if not path.exists():
        return []
    with open(path, "r", encoding="utf-8-sig", newline="") as f:
        return list(csv.DictReader(f))


def to_float(v):
    """空串/缺失 → None；否则转 float。禁止把缺失转成 0。"""
    if v is None or str(v).strip() == "":
        return None
    try:
        return float(v)
    except ValueError:
        return None


def to_int(v, default=0):
    if v is None or str(v).strip() == "":
        return default
    try:
        return int(float(v))
    except ValueError:
        return default


def norm_name(name: str) -> str:
    return re.sub(r"\s+", "", (name or "").strip().lower())


# -----------------------------------------------------------------------------
# 步骤 1: 建库
# -----------------------------------------------------------------------------
def init_db(db_path: Path) -> sqlite3.Connection:
    db_path.parent.mkdir(parents=True, exist_ok=True)
    if db_path.exists():
        db_path.unlink()
    conn = sqlite3.connect(db_path)
    conn.executescript(SCHEMA_SQL.read_text(encoding="utf-8"))
    return conn


# -----------------------------------------------------------------------------
# 步骤 2: 质量门 —— 单条食物记录校验
# -----------------------------------------------------------------------------
def validate_food(row: dict, errors: list) -> tuple[bool, dict]:
    name = row.get("name_std", "").strip()
    ftype = row.get("food_type", "").strip()
    cat = row.get("category_code", "").strip()
    region = row.get("cuisine_region", "cn").strip()

    problems = []
    if not name:
        problems.append("缺规范名")
    if ftype not in VALID_FOOD_TYPE:
        problems.append(f"food_type 非法: {ftype}")
    if cat not in VALID_CATEGORY:
        problems.append(f"category_code 非法: {cat}")
    if region not in VALID_REGION:
        problems.append(f"cuisine_region 非法: {region}")

    if problems:
        errors.append({"food_id": row.get("food_id", "?"), "problems": problems})
        return False, {}

    rec = {
        "food_id": row["food_id"].strip(),
        "name_std": name,
        "food_type": ftype,
        "category_code": cat,
        "subcategory": row.get("subcategory", "").strip() or None,
        "cuisine_region": region,
        "energy_kcal": to_float(row.get("energy_kcal")),
        "protein_g": to_float(row.get("protein_g")),
        "fat_g": to_float(row.get("fat_g")),
        "carb_g": to_float(row.get("carb_g")),
        "sodium_mg": to_float(row.get("sodium_mg")),
        "fiber_g": to_float(row.get("fiber_g")),
        "nutri_basis": row.get("nutri_basis", "unknown").strip() or "unknown",
        "nutri_confidence": row.get("nutri_confidence", "").strip() or None,
        "edible_part": to_float(row.get("edible_part")),
        "attr_whole_grain": to_int(row.get("attr_whole_grain")),
        "attr_legume": to_int(row.get("attr_legume")),
        "attr_nut": to_int(row.get("attr_nut")),
        "attr_dairy": to_int(row.get("attr_dairy")),
        "attr_dark_veg": to_int(row.get("attr_dark_veg")),
        "attr_processed_meat": to_int(row.get("attr_processed_meat")),
        "attr_fried": to_int(row.get("attr_fried")),
        "attr_pickled": to_int(row.get("attr_pickled")),
        "attr_sugary_drink": to_int(row.get("attr_sugary_drink")),
        "source": row.get("source", "").strip() or None,
        "source_version": row.get("source_version", "").strip() or None,
        "review_status": row.get("review_status", "pending").strip() or "pending",
        "note": row.get("note", "").strip() or None,
        "extra_attrs": row.get("extra_attrs", "").strip() or None,
        "created_at": datetime.now().isoformat(timespec="seconds"),
        "updated_at": datetime.now().isoformat(timespec="seconds"),
    }
    return True, rec


INSERT_FOOD = """
INSERT INTO food(food_id,name_std,food_type,category_code,subcategory,cuisine_region,
 energy_kcal,protein_g,fat_g,carb_g,sodium_mg,fiber_g,nutri_basis,nutri_confidence,edible_part,
 attr_whole_grain,attr_legume,attr_nut,attr_dairy,attr_dark_veg,attr_processed_meat,
 attr_fried,attr_pickled,attr_sugary_drink,source,source_version,review_status,note,extra_attrs,created_at,updated_at)
 VALUES(:food_id,:name_std,:food_type,:category_code,:subcategory,:cuisine_region,
 :energy_kcal,:protein_g,:fat_g,:carb_g,:sodium_mg,:fiber_g,:nutri_basis,:nutri_confidence,:edible_part,
 :attr_whole_grain,:attr_legume,:attr_nut,:attr_dairy,:attr_dark_veg,:attr_processed_meat,
 :attr_fried,:attr_pickled,:attr_sugary_drink,:source,:source_version,:review_status,:note,:extra_attrs,:created_at,:updated_at)
"""

INSERT_EXT = """
INSERT OR IGNORE INTO nutrition_ext(ext_id,food_id,nutrient_code,name_cn,value,unit,source,source_version)
VALUES(?,?,?,?,?,?,?,?)
"""


def insert_foods(conn: sqlite3.Connection, rows: list[dict], errors: list) -> int:
    n = 0
    seen = set()
    for row in rows:
        ok, rec = validate_food(row, errors)
        if not ok:
            continue
        key = (rec["name_std"], rec["food_type"], rec["cuisine_region"])
        if key in seen:  # 库内去重
            errors.append({"food_id": rec["food_id"], "problems": ["库内重复"]})
            continue
        seen.add(key)
        conn.execute(INSERT_FOOD, rec)
        n += 1
    return n


def insert_aliases(conn: sqlite3.Connection, rows: list[dict], errors: list) -> int:
    n = 0
    for row in rows:
        food_id = row.get("food_id", "").strip()
        alias = row.get("alias", "").strip()
        if not food_id or not alias:
            errors.append({"alias": alias, "problems": ["缺 food_id 或 alias"]})
            continue
        if conn.execute("SELECT 1 FROM food WHERE food_id=?", (food_id,)).fetchone() is None:
            errors.append({"alias": alias, "problems": [f"food_id 不存在: {food_id}"]})
            continue
        conn.execute(
            "INSERT OR IGNORE INTO food_alias(alias_id,food_id,alias,alias_type,lang,source) "
            "VALUES(?,?,?,?,?,?)",
            (row.get("alias_id", f"al-{n:06d}"), food_id, alias,
             row.get("alias_type", "alias"), row.get("lang", "zh"),
             row.get("source", "").strip() or None),
        )
        n += 1
    return n


def load_seed_tables(conn: sqlite3.Connection, errors: list) -> dict:
    """载入类别映射 / 膳食规则 / 份量参照三类种子表（结构表，不走食物质量门）。"""
    counts = {"category_map": 0, "rule": 0, "portion_ref": 0}

    for r in read_csv(SEED_CATMAP):
        if not r.get("category_code"):
            continue
        conn.execute(
            "INSERT OR IGNORE INTO category_map(category_code,dimension,label_cn,sort_order) "
            "VALUES(?,?,?,?)",
            (r["category_code"], r.get("dimension", ""), r.get("label_cn", ""),
             to_int(r.get("sort_order"))))
        counts["category_map"] += 1

    for r in read_csv(SEED_RULE):
        if not r.get("rule_id"):
            continue
        conn.execute(
            "INSERT OR IGNORE INTO rule(rule_id,dimension,guide_ref,threshold,advice_text,audience,rule_version,enabled) "
            "VALUES(?,?,?,?,?,?,?,?)",
            (r["rule_id"], r.get("dimension", ""), r.get("guide_ref", ""),
             r.get("threshold", ""), r.get("advice_text", ""), r.get("audience", "adult"),
             r.get("rule_version", "R-v1.0"), to_int(r.get("enabled", 1))))
        counts["rule"] += 1

    for r in read_csv(SEED_PORTION):
        if not r.get("portion_id"):
            continue
        conn.execute(
            "INSERT OR IGNORE INTO portion_ref(portion_id,food_id,category_code,container,q_low_g,q_high_g,scene,source) "
            "VALUES(?,?,?,?,?,?,?,?)",
            (r["portion_id"], r.get("food_id") or None, r.get("category_code") or None,
             r.get("container", ""), to_float(r.get("q_low_g")), to_float(r.get("q_high_g")),
             r.get("scene", ""), r.get("source", "manual")))
        counts["portion_ref"] += 1
    return counts


# -----------------------------------------------------------------------------
# 中文源（cn-food-mcp, MIT, ~1725 foods）名称分类关键词规则
# 有序判定：先调味/饮品，再具体大类，最后蔬菜/谷薯/加工；未命中归 other 待复核。
# -----------------------------------------------------------------------------
CN_RULES = [
    ("condiment", ["酱油", "醋", "大酱", "豆瓣酱", "味精", "食盐", "白糖", "白砂糖", "冰糖", "果酱",
                   "香油", "花生油", "菜籽油", "豆油", "米糠油", "大麻油", "大油", "八角", "白芷",
                   "陈皮", "桂皮", "花椒", "大料", "薄荷", "甘草", "丁香", "高良姜", "甘露"]),
    ("beverage", ["啤酒", "白酒", "春酒", "露酒", "茶", "可乐", "葡萄酒", "黄酒", "乳饮料", "宝宝福", "汁"]),
    ("milk", ["酸奶", "牛乳", "牛奶", "奶酪", "干酪", "奶豆腐", "羊奶"]),
    ("legume", ["豆腐", "豆干", "臭干", "百叶", "百页", "腐竹", "豆浆", "芸豆", "鹰嘴豆", "扁豆",
                "豌豆", "黄豆", "绿豆", "红豆", "赤豆", "红小豆", "蚕豆", "豆角", "刀豆", "豇豆", "发芽豆",
                "大豆", "黑豆", "花豆", "胡麻", "豆奶", "豆豉", "腐乳", "豆粕", "豆沙", "豆汁", "油豆腐", "荷兰豆"]),
    ("egg", ["鸡蛋", "鸭蛋", "鹌鹑蛋", "蛋黄", "皮蛋", "咸鸭蛋", "蟹黄"]),
    ("aquatic", ["鱼", "虾", "蟹", "贝", "蛤", "蚌", "蚬", "鱿", "乌贼", "墨鱼", "鲍",
                 "海参", "蜇", "鳗", "鲅", "鲈", "鲫", "鲤", "鲋", "螺", "蚝", "蛏",
                 "鲳", "鳕", "鲑", "带鱼", "沙丁", "鲐", "鲆", "鲷", "鲨", "鲩", "鲢",
                 "鳟", "鳜", "鳙", "鲮", "鲌", "鳊", "鲚", "鲥", "缸", "蛄", "蚶", "鲎",
                 "鲇", "鲶", "鲂", "蛎"]),
    ("nut", ["核桃", "芝麻", "花生", "长生果", "杏仁", "腰果", "开心果", "榛子", "松籽",
             "瓜子", "胡桃", "巴旦木", "山核桃", "白果", "板栗", "板粟"]),
    ("meat_poultry", ["鸡", "鸭", "鹅", "鸽", "鹌鹑", "斑鸠", "肫", "鸭胗"]),
    ("meat_livestock", ["猪", "牛", "羊", "驴", "马", "兔", "狗肉", "腊肉", "火腿", "方腿", "腊肠", "香肠",
                        "小肚", "板油", "肥牛", "叉烧", "肝", "蹄", "肠"]),
    ("fruit", ["梨", "桔", "橘", "柑", "橙", "苹果", "桃", "李", "杏", "葡萄", "蕉", "莓",
               "猕猴桃", "柿", "枣", "樱桃", "荔枝", "离枝", "红果", "山楂", "地果", "番石榴", "橄榄",
               "桂圆", "龙眼", "海棠", "枸杞"]),
    ("grain_staple", ["米", "稻", "面", "麦", "莜麦", "粉", "粥", "馍", "饼", "糕", "薯",
                      "芋", "土豆", "山药", "玉米", "高粱", "谷子", "花卷", "面筋", "麸", "糠", "疙瘩", "面包", "百合", "茯苓"]),
    ("vegetable", ["菜", "菇", "蘑", "菌", "侧耳", "笋", "芹", "菠", "油麦", "莴苣", "萝卜", "茄",
                   "瓜", "葱", "蒜", "韭", "椒", "藕", "莲", "海带", "木耳", "白木耳", "藻", "苔",
                   "马兰", "苋", "芥", "蓝", "莴", "西兰花", "花菜", "薹", "茎", "葫芦", "菊花", "地姜", "地衣"]),
    ("processed_sweet", ["蛋糕", "巧克力", "糖果", "彩球糖", "蜜饯", "果丹皮", "罐头", "酥", "点心",
                         "冰棍", "冰淇淋", "冰砖", "春卷", "麻脆", "脯", "糖"]),
]

CN_NUTRI_MAIN = {
    "energy": ("energy_kcal", "能量", "kcal"),
    "protein": ("protein_g", "蛋白质", "g"),
    "fat": ("fat_g", "脂肪", "g"),
    "carbohydrate": ("carb_g", "碳水化合物", "g"),
    "sodium": ("sodium_mg", "钠", "mg"),
    "fiber": ("fiber_g", "膳食纤维", "g"),
}

CN_NUTRI_EXT = {
    "water": ("水分", "g"), "ash": ("灰分", "g"), "vitamin_a": ("维生素A", "μg"),
    "carotene": ("胡萝卜素", "μg"), "retinol_equivalent": ("视黄醇当量", "μg"),
    "vitamin_b1": ("维生素B1", "mg"), "vitamin_b2": ("维生素B2", "mg"),
    "niacin": ("烟酸", "mg"), "vitamin_c": ("维生素C", "mg"), "vitamin_e": ("维生素E", "mg"),
    "potassium": ("钾", "mg"), "calcium": ("钙", "mg"), "magnesium": ("镁", "mg"),
    "iron": ("铁", "mg"), "manganese": ("锰", "mg"), "zinc": ("锌", "mg"),
    "copper": ("铜", "mg"), "phosphorus": ("磷", "mg"), "selenium": ("硒", "μg"),
}


def classify_cn(name: str) -> str:
    for cat, kws in CN_RULES:
        if any(k in name for k in kws):
            return cat
    return "other"


def ingest_cn_food(conn: sqlite3.Connection, raw_dir: Path, errors: list) -> int:
    fp = raw_dir / "foods.json"
    if not fp.exists():
        errors.append({"source": "cn-food", "problems": [f"未找到 {fp}，跳过中文源"]})
        return 0
    data = json.loads(fp.read_text(encoding="utf-8"))
    seen = {  # 跨源去重：先收录库内已有条目
        (r[0], r[1], r[2]) for r in conn.execute(
            "SELECT name_std, food_type, cuisine_region FROM food")
    }
    n = 0
    for item in data:
        name = (item.get("name") or "").strip()
        if not name:
            continue
        cat = classify_cn(name)
        food_type = "beverage" if cat == "beverage" else ("condiment" if cat == "condiment" else "raw")
        if (name, food_type, "cn") in seen:
            continue
        seen.add((name, food_type, "cn"))
        food_id = f"cn-food-{int(item.get('id', n) or n):06d}"
        main = {k: to_float(item.get(k)) for k in CN_NUTRI_MAIN}
        macro_zero = all(main[k] in (None, 0) for k in ("energy", "protein", "fat", "carbohydrate"))
        conf = "low" if macro_zero else "medium"
        row = {
            "food_id": food_id, "name_std": name, "food_type": food_type,
            "category_code": cat, "subcategory": "cn-food-mcp", "cuisine_region": "cn",
            "energy_kcal": main["energy"], "protein_g": main["protein"], "fat_g": main["fat"],
            "carb_g": main["carbohydrate"], "sodium_mg": main["sodium"], "fiber_g": main["fiber"],
            "nutri_basis": "measured", "nutri_confidence": conf, "edible_part": None,
            "attr_whole_grain": 1 if cat == "grain_staple" else 0,
            "attr_legume": 1 if cat == "legume" else 0,
            "attr_nut": 1 if cat == "nut" else 0,
            "attr_dairy": 1 if cat == "milk" else 0,
            "attr_dark_veg": 0, "attr_processed_meat": 0, "attr_fried": 0,
            "attr_pickled": 0, "attr_sugary_drink": 1 if cat == "beverage" else 0,
            "source": "cn-food-mcp", "source_version": "MIT 1.0.0 (1725 foods)",
            "review_status": "pending", "note": "关键词分类待人工复核",
        }
        ok, rec = validate_food(row, errors)
        if not ok:
            continue
        conn.execute(INSERT_FOOD, rec)
        for code, (cn, unit) in CN_NUTRI_EXT.items():
            v = to_float(item.get(code))
            if v is None or v == 0:  # 微量 0 视为未测定，不落库
                continue
            conn.execute(INSERT_EXT,
                         (f"ext-{food_id}-{code}", food_id, code, cn, v, unit,
                          "cn-food-mcp", "1.0.0"))
        n += 1
    return n


# -----------------------------------------------------------------------------
# 步骤 3: 数据源接入 —— USDA FoodData Central (SR Legacy / FNDDS)
# -----------------------------------------------------------------------------
# 合规: USDA FDC 为公开数据, https://fdc.nal.usda.gov/download-datasets/ 下载。
# SR Legacy zip 内: food.csv(fdc_id,data_type,description,food_category_id,publication_date)
#   food_nutrient.csv(fdc_id,nutrient_id,amount)  nutrient.csv(id,name,unit_name)
#   food_category.csv(id,code,description)
# 排除: 26 Branded Food Products(品牌包装食品, 按口径不纳入)、27 Quality Control Materials(质控材料)。
# 营养口径: SR Legacy 标准为每 100 g。

# food_category_id -> (category_code, food_type)
USDA_CAT_MAP = {
    1:  ("milk", "raw"),          # Dairy and Egg Products（描述含 egg 再细分）
    2:  ("condiment", "condiment"),  # Spices and Herbs
    3:  ("other", "processed"),   # Baby Foods
    4:  ("condiment", "condiment"),  # Fats and Oils
    5:  ("meat_poultry", "raw"),  # Poultry Products
    6:  ("condiment", "processed"),  # Soups, Sauces, and Gravies
    7:  ("meat_livestock", "processed"),  # Sausages and Luncheon Meats
    8:  ("grain_staple", "processed"),  # Breakfast Cereals
    9:  ("fruit", "raw"),         # Fruits and Fruit Juices（含 juice 再调 beverage）
    10: ("meat_livestock", "raw"),  # Pork Products
    11: ("vegetable", "raw"),     # Vegetables and Vegetable Products
    12: ("nut", "raw"),           # Nut and Seed Products
    13: ("meat_livestock", "raw"),  # Beef Products
    14: ("beverage", "beverage"),  # Beverages
    15: ("aquatic", "raw"),       # Finfish and Shellfish Products
    16: ("legume", "raw"),        # Legumes and Legume Products
    17: ("meat_livestock", "raw"),  # Lamb, Veal, and Game Products
    18: ("grain_staple", "processed"),  # Baked Products
    19: ("processed_sweet", "processed"),  # Sweets
    20: ("grain_staple", "raw"),  # Cereal Grains and Pasta
    21: ("other", "dish"),       # Fast Foods（复合餐，待菜品模板）
    22: ("other", "dish"),       # Meals, Entrees, and Side Dishes
    23: ("processed_sweet", "snack"),  # Snacks
    24: ("other", "dish"),         # American Indian/Alaska Native Foods
    25: ("other", "dish"),        # Restaurant Foods
    28: ("beverage", "beverage"),  # Alcoholic Beverages
}
USDA_EXCLUDE_CAT = {26, 27}

# 主表六核心营养素（USDA nutrient_id -> 主表字段）
USDA_MAIN = {
    1008: "energy_kcal", 1003: "protein_g", 1004: "fat_g",
    1005: "carb_g", 1079: "fiber_g", 1093: "sodium_mg",
}
# 扩展营养素白名单（id -> code, 中文名）；其余微量暂不入库，控制包体。
USDA_EXT = {
    1009: ("starch", "淀粉", "g"), 1007: ("ash", "灰分", "g"), 1018: ("water", "水分", "g"),
    1087: ("calcium", "钙", "mg"), 1089: ("iron", "铁", "mg"), 1090: ("magnesium", "镁", "mg"),
    1091: ("phosphorus", "磷", "mg"), 1092: ("potassium", "钾", "mg"), 1095: ("zinc", "锌", "mg"),
    1098: ("copper", "铜", "mg"), 1103: ("selenium", "硒", "μg"), 1105: ("vitamin_a_rae", "维生素A(RAE)", "μg"),
    1106: ("vitamin_c", "维生素C", "mg"), 1108: ("thiamin_b1", "维生素B1", "mg"),
    1109: ("riboflavin_b2", "维生素B2", "mg"), 1124: ("niacin", "烟酸", "mg"),
    1162: ("vitamin_e", "维生素E", "mg"), 1158: ("vitamin_b6", "维生素B6", "mg"),
    1178: ("cholesterol", "胆固醇", "mg"), 1170: ("saturated_fat", "饱和脂肪", "g"),
    1257: ("monounsaturated_fat", "单不饱和脂肪", "g"), 1253: ("polyunsaturated_fat", "多不饱和脂肪", "g"),
    1258: ("trans_fat", "反式脂肪", "g"),
}


def _load_usda_tables(raw_dir: Path):
    """兼容 zip 落地或解压目录两种形态，返回 food/food_nutrient/nutrient/food_category 行表。"""
    zip_path = raw_dir / "sr_legacy.zip"
    table = {}
    if zip_path.exists():
        z = zipfile.ZipFile(zip_path)
        for n in z.namelist():
            if n.endswith(".csv"):
                table[Path(n).name] = list(
                    csv.DictReader(io.StringIO(z.read(n).decode("utf-8-sig"))))
    else:
        for fname in ["food.csv", "food_nutrient.csv", "nutrient.csv", "food_category.csv"]:
            fp = raw_dir / fname
            table[fname] = read_csv(fp) if fp.exists() else []
    return (table.get("food.csv", []), table.get("food_nutrient.csv", []),
            table.get("nutrient.csv", []), table.get("food_category.csv", []))


def ingest_usda(conn: sqlite3.Connection, raw_dir: Path, errors: list) -> int:
    food_rows, fn_rows, nut_rows, cat_rows = _load_usda_tables(raw_dir)
    if not food_rows:
        errors.append({"source": "usda", "problems": ["未找到 USDA food.csv / sr_legacy.zip，跳过 USDA 接入"]})
        return 0

    cat_desc = {r["id"]: r["description"] for r in cat_rows}
    nut_meta = {r["id"]: (r.get("name", ""), r.get("unit_name", "")) for r in nut_rows}

    # 聚合营养: fdc_id -> {nutrient_id: amount}
    fn_by_fdc: dict[str, dict[str, str]] = {}
    for r in fn_rows:
        fn_by_fdc.setdefault(r["fdc_id"], {})[r["nutrient_id"]] = r["amount"]

    seen = {  # 跨源去重
        (r[0], r[1], r[2]) for r in conn.execute(
            "SELECT name_std, food_type, cuisine_region FROM food")
    }
    n = 0
    skipped_cat = 0
    for row in food_rows:
        desc = (row.get("description") or "").strip()
        if not desc:
            continue
        try:
            cat_id = int(row.get("food_category_id", "").strip())
        except (ValueError, TypeError):
            skipped_cat += 1
            continue
        if cat_id in USDA_EXCLUDE_CAT:
            skipped_cat += 1
            continue
        if cat_id not in USDA_CAT_MAP:
            skipped_cat += 1
            continue
        cat_code, ftype = USDA_CAT_MAP[cat_id]
        desc_l = desc.lower()
        # 描述级细分
        if cat_id == 1 and "egg" in desc_l:
            cat_code, ftype = "egg", "raw"
        if cat_id == 9 and "juice" in desc_l:
            cat_code, ftype = "beverage", "beverage"

        key = (desc, ftype, "en")
        if key in seen:
            continue
        seen.add(key)

        nuts = fn_by_fdc.get(row["fdc_id"], {})
        main = {f: to_float(nuts.get(str(nid))) for nid, f in USDA_MAIN.items()}
        macro_zero = all(main[k] in (None, 0) for k in ("energy_kcal", "protein_g", "fat_g", "carb_g"))
        conf = "low" if macro_zero else "medium"

        sugary = 1 if (cat_code == "beverage" and any(
            w in desc_l for w in ("juice", "soda", "cola", "lemonade", "ade", "syrup"))) else 0
        rec = {
            "food_id": f"en-sr-{row['fdc_id']}", "name_std": desc, "food_type": ftype,
            "category_code": cat_code, "subcategory": cat_desc.get(cat_id, ""), "cuisine_region": "en",
            "energy_kcal": main["energy_kcal"], "protein_g": main["protein_g"],
            "fat_g": main["fat_g"], "carb_g": main["carb_g"], "sodium_mg": main["sodium_mg"],
            "fiber_g": main["fiber_g"], "nutri_basis": "measured", "nutri_confidence": conf,
            "edible_part": None,
            "attr_whole_grain": 0, "attr_legume": 1 if cat_code == "legume" else 0,
            "attr_nut": 1 if cat_code == "nut" else 0, "attr_dairy": 1 if cat_code == "milk" else 0,
            "attr_dark_veg": 0, "attr_processed_meat": 1 if cat_id == 7 else 0,
            "attr_fried": 0, "attr_pickled": 0, "attr_sugary_drink": sugary,
            "source": "USDA SR Legacy", "source_version": "2018-04",
            "review_status": "pending", "note": "USDA 每100g，类别/译名待人工复核",
        }
        ok, rec = validate_food(rec, errors)
        if not ok:
            continue
        conn.execute(INSERT_FOOD, rec)
        for nid, (code, cn, unit) in USDA_EXT.items():
            v = to_float(nuts.get(str(nid)))
            if v is None:
                continue
            en_name, en_unit = nut_meta.get(nid, ("", ""))
            conn.execute(INSERT_EXT,
                         (f"ext-{rec['food_id']}-{code}", rec["food_id"], code,
                          cn or en_name, v, unit or en_unit, "USDA SR Legacy", "2018-04"))
        n += 1
    if skipped_cat:
        errors.append({"source": "usda", "problems": [f"排除 Branded/质控/未映射类别条目 {skipped_cat} 条"]})
    return n


# -----------------------------------------------------------------------------
# 步骤 4: 数据源接入 —— 中国食物成分表(合法获取的电子化条目)
# -----------------------------------------------------------------------------
# 合规边界: 《中国食物成分表》为版权出版物, 仅可使用合法获得的个人/教学用途条目,
# 不得整表再分发; 菜品级营养由原料模板估算并标 estimated。
# 落地 CSV 建议列: name_std, category_code, energy_kcal, protein_g, fat_g, carb_g, sodium_mg ...
def ingest_cn_fct(conn: sqlite3.Connection, raw_dir: Path, errors: list) -> int:
    food_csv = raw_dir / "cn_fct.csv"
    if not food_csv.exists():
        errors.append({"source": "cn-fct", "problems": [f"未找到 {food_csv}，跳过中国成分表接入"]})
        return 0
    rows = read_csv(food_csv)
    for i, row in enumerate(rows):
        row.setdefault("food_id", f"cn-fct-{i:06d}")
        row.setdefault("food_type", "raw")
        row.setdefault("cuisine_region", "cn")
        row.setdefault("source", "cn-fct6")
        row.setdefault("review_status", "verified")
    return insert_foods(conn, rows, errors)


# -----------------------------------------------------------------------------
# 步骤 5: 导出数据包 + 元信息对账
# -----------------------------------------------------------------------------
def export_package(conn: sqlite3.Connection, out_dir: Path):
    out_dir.mkdir(parents=True, exist_ok=True)
    tables = ["food", "food_alias", "nutrition_ext", "dish_template",
              "portion_ref", "category_map", "rule"]
    for t in tables:
        cur = conn.execute(f"SELECT * FROM {t}")
        cols = [d[0] for d in cur.description]
        with open(out_dir / f"{t}.csv", "w", encoding="utf-8-sig", newline="") as f:
            w = csv.writer(f)
            w.writerow(cols)
            w.writerows(cur.fetchall())

    food_count = conn.execute("SELECT COUNT(*) FROM food").fetchone()[0]
    alias_count = conn.execute("SELECT COUNT(*) FROM food_alias").fetchone()[0]
    ext_count = conn.execute("SELECT COUNT(*) FROM nutrition_ext").fetchone()[0]
    blob = json.dumps({"food": food_count, "alias": alias_count, "ext": ext_count}, ensure_ascii=False)
    checksum = hashlib.sha256(blob.encode("utf-8")).hexdigest()[:16]
    conn.execute(
        "INSERT INTO kb_meta(kb_version,built_at,food_count,alias_count,source_note,checksum) "
        "VALUES(?,?,?,?,?,?)",
        ("KB-v0.2.0", datetime.now().isoformat(timespec="seconds"), food_count,
         alias_count, "seed + cn-food-mcp + USDA SR Legacy", checksum),
    )
    return food_count, alias_count, ext_count


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", required=True, help="输出 SQLite 路径")
    ap.add_argument("--with-usda", help="USDA 落地目录(可选，默认 raw/usda)")
    ap.add_argument("--with-cn-fct", help="中国成分表落地目录(可选)")
    ap.add_argument("--no-cn-food", action="store_true", help="不接入 cn-food 中文源")
    ap.add_argument("--export-dir", help="数据包 CSV 导出目录(可选)")
    args = ap.parse_args()

    errors: list = []
    conn = init_db(Path(args.out))

    n_seed = insert_foods(conn, read_csv(SEED_FOODS), errors)
    n_alias = insert_aliases(conn, read_csv(SEED_ALIAS), errors)
    seed_tables = load_seed_tables(conn, errors)

    n_cnfood = ingest_cn_food(conn, RAW_CN, errors) if not args.no_cn_food else 0
    n_usda = ingest_usda(conn, Path(args.with_usda) if args.with_usda else RAW_USDA, errors)
    n_cn = ingest_cn_fct(conn, Path(args.with_cn_fct), errors) if args.with_cn_fct else 0

    conn.commit()

    export_dir = Path(args.export_dir) if args.export_dir else Path(args.out).with_suffix("")
    food_count, alias_count, ext_count = export_package(conn, export_dir)
    conn.commit()

    print("=== 知识库构建完成 ===")
    print(f"种子食物: {n_seed}  别名: {n_alias}  结构表: {seed_tables}")
    print(f"中文源: {n_cnfood}  USDA: {n_usda}  成分表: {n_cn}")
    print(f"库内合计: food={food_count}  alias={alias_count}  nutrition_ext={ext_count}")
    if errors:
        print(f"\n质量门告警 {len(errors)} 条:")
        for e in errors[:50]:
            print(" -", e)
    conn.close()


if __name__ == "__main__":
    main()
