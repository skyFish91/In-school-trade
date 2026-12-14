# -*- coding: utf-8 -*-
"""从 01-schema.sql 解析生成 MyBatis-Plus 实体类"""
import re, os

SCHEMA = r"D:/学习/大三上/专业综合设计/系统开发/db/01-schema.sql"
OUT = r"D:/学习/大三上/专业综合设计/系统开发/backend/src/main/java/com/campus/trade/entity"

TYPE_MAP = {
    "BIGINT": "Long", "INT": "Integer", "TINYINT": "Integer", "SMALLINT": "Integer",
    "DECIMAL": "BigDecimal", "DOUBLE": "Double", "FLOAT": "Float",
    "VARCHAR": "String", "CHAR": "String", "TEXT": "String", "JSON": "String",
    "DATETIME": "LocalDateTime", "TIMESTAMP": "LocalDateTime",
    "DATE": "LocalDate", "TIME": "LocalTime",
}

def camel(name):
    parts = name.split("_")
    return parts[0] + "".join(p.capitalize() for p in parts[1:])

def pascal(table):
    base = table[2:] if table.startswith("t_") else table
    return "".join(p.capitalize() for p in base.split("_"))

sql = open(SCHEMA, encoding="utf-8").read()
blocks = re.findall(
    r"CREATE TABLE `(t_\w+)` \((.*?)\n\) ENGINE=InnoDB[^;]*COMMENT='([^']*)';",
    sql, re.S)
print("tables:", len(blocks))

os.makedirs(OUT, exist_ok=True)
made = []

for table, body, comment in blocks:
    cls = pascal(table)
    fields, imports = [], set()
    pk = "id"
    for line in body.splitlines():
        line = line.strip().rstrip(",")
        m = re.match(r"`(\w+)`\s+(\w+)(\([\d,]+\))?(.*)$", line)
        if not m:
            continue
        col, raw_type, _, rest = m.groups()
        if col.upper() in ("PRIMARY", "UNIQUE", "KEY", "FULLTEXT", "CONSTRAINT", "INDEX"):
            continue
        base = raw_type.upper()
        jt = TYPE_MAP.get(base)
        if not jt:
            continue
        if "AUTO_INCREMENT" in rest:
            pk = col
        if jt == "BigDecimal":
            imports.add("java.math.BigDecimal")
        elif jt == "LocalDateTime":
            imports.add("java.time.LocalDateTime")
        elif jt == "LocalDate":
            imports.add("java.time.LocalDate")
        elif jt == "LocalTime":
            imports.add("java.time.LocalTime")
        cm = re.search(r"COMMENT '([^']*)'", rest)
        note = cm.group(1) if cm else ""
        fields.append((col, jt, note))

    imp = "".join(f"import {i};\n" for i in sorted(imports))
    lines = [
        "package com.campus.trade.entity;",
        "",
        "import com.baomidou.mybatisplus.annotation.IdType;",
        "import com.baomidou.mybatisplus.annotation.TableId;",
        "import com.baomidou.mybatisplus.annotation.TableName;",
        "import lombok.Data;",
        imp.rstrip() if imp else "",
        "",
        "/**",
        f" * {comment}（{table}）",
        " */",
        "@Data",
        f'@TableName("{table}")',
        f"public class {cls} {{",
        "",
    ]
    for col, jt, note in fields:
        if note:
            lines.append(f"    /** {note} */")
        if col == pk:
            lines.append(f'    @TableId(value = "{col}", type = IdType.AUTO)')
        lines.append(f"    private {jt} {camel(col)};")
        lines.append("")
    lines.append("}")
    path = os.path.join(OUT, cls + ".java")
    open(path, "w", encoding="utf-8").write("\n".join(lines))
    made.append(cls)

print("generated:", len(made))
print(", ".join(made))
