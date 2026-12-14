import re
p = r"D:/学习/大三上/专业综合设计/系统开发/db/01-schema.sql"
s = open(p, encoding="utf-8").read()
s = s.replace("KEY `ft_title_desc` (`FULLTEXT(title,description)`)",
              "FULLTEXT KEY `ft_title_desc` (`title`,`description`)")

ident = r"[a-zA-Z_][a-zA-Z0-9_]*"
pat = re.compile(r"`(" + ident + r"(?:," + ident + r")+)`")

def repl(m):
    cols = [c for c in m.group(1).split(",")]
    if all(re.fullmatch(ident, c) for c in cols):
        return ",".join(f"`{c}`" for c in cols)
    return m.group(0)

s2, n = pat.subn(repl, s)
open(p, "w", encoding="utf-8").write(s2)
print("done, file len", len(s2))
print([l.strip() for l in s2.splitlines() if "uk_point_date_start" in l])
