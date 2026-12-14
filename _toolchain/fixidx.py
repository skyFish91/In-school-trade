import re
p = r"D:/学习/大三上/专业综合设计/系统开发/db/01-schema.sql"
s = open(p, encoding="utf-8").read()
s = s.replace("KEY `ft_title_desc` (`FULLTEXT(title,description)`)",
              "FULLTEXT KEY `ft_title_desc` (`title`,`description`)")
pat = re.compile(r"`([a-zA-Z_][a-zA-Z0-9_]*),([a-zA-Z_][a-zA-Z0-9_]*)`")
s2, n = pat.subn(r"`\1`,`\2`", s)
open(p, "w", encoding="utf-8").write(s2)
print("fixed", n)
