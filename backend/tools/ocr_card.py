# -*- coding: utf-8 -*-
"""证件照 OCR 辅助脚本：识别学生证 / 校园卡图片中的文字，输出单行 JSON 供后端 AI 审核调用。

用法：python ocr_card.py <图片绝对路径>
输出：{"ok": true, "engine": "ppocr-v6", "texts": [...], "names": ["姜佳丽|0.962", ...], "studentNos": ["20122767|0.998", ...]}
失败：{"ok": false, "error": "原因"}

识别流程（v4）：
1. 优先使用 RapidOCR 3.x（内置 PP-OCRv6 检测 + 识别模型，开启字符级返回 word_results），
   环境缺失时自动回退到 rapidocr_onnxruntime（PP-OCRv3），保证老环境仍可用；
2. 多轮识别：整图 → 左下证件信息区放大/增强 → 依据「姓名 / 学号」标签框定位到的右侧值区域单独放大；
   整图找不到标签时再尝试 90° / 270° 旋转，覆盖横拍/竖拍的证件照；
3. 姓名 / 学号候选有两种抽取方式：
   a) 行文本正则（「姓名：XXX」「学号：XXXX」）；
   b) 字符级定位：找到「姓」「名」两个字符框后，取同一行其后的中文字符（或数字字符）拼成候选，
      置信度取这些字符置信度的平均值；
   两种方式都会结合几何位置（值写在标签下方 / 下一行）补充候选；
4. 每个候选记录多轮中的最高置信度，格式「文本|置信度」，由后端结合置信度与候选一致性做最终判定：
   高置信且唯一一致才自动通过；置信度低、候选矛盾则转人工复核，不会因为某一次误读正好等于填写内容就放行。
"""
import io
import json
import logging
import re
import sys

NAME_LABEL = re.compile(r"姓\s*名\s*[:：]?\s*([\u4e00-\u9fa5·]{2,4})")
SNO_LABEL = re.compile(r"学\s*号\s*[:：]?\s*([0-9OoIl|_/\\\-]{8,16})")
PURE_CN_NAME = re.compile(r"^[\u4e00-\u9fa5·]{2,4}$")
PURE_CN = re.compile(r"^[\u4e00-\u9fa5·]+$")
CN_CHAR = re.compile(r"[\u4e00-\u9fa5·]")
DIGIT_CHAR = re.compile(r"[0-9OoIl|]")
NAME_STOPWORDS = {
    "姓名", "性别", "学号", "学院", "专业", "学制", "年级", "班级", "家庭", "入学",
    "发证", "补办", "相片", "有效", "日期", "出生", "住址", "盖章", "钢印", "无效",
    "学生", "校园", "照片", "编号", "身份", "注册", "学校", "大学", "证明", "签发",
}


def emit(obj):
    sys.stdout.write(json.dumps(obj, ensure_ascii=False))
    sys.stdout.flush()


def put(cands, text, score):
    """记录候选项，保留多轮中的最高置信度"""
    if not text:
        return
    s = float(score) if score is not None else 0.0
    if text not in cands or s > cands[text]:
        cands[text] = s


def normalize_sno(raw):
    trans = str.maketrans({"O": "0", "o": "0", "I": "1", "l": "1", "|": "1", "_": "", "/": "", "\\": "", "-": ""})
    digits = "".join(ch for ch in raw.translate(trans) if ch.isdigit())
    return digits if 8 <= len(digits) <= 12 else None


# --------------------------------------------------------------------------- 识别结果结构

class Line(object):
    """一行识别结果：文本、置信度、外接框，以及（新引擎可选）字符级框与置信度"""
    __slots__ = ("text", "score", "box", "chars")

    def __init__(self, text, score, box, chars=None):
        self.text = text
        self.score = float(score)
        self.box = box  # (x0, y0, x1, y1)
        self.chars = chars or []  # [(ch, score, cx, cy, x0, y0, x1, y1), ...]

    def has_chars(self):
        return len(self.chars) == len(self.text)


def union_box(points):
    xs = [float(p[0]) for p in points]
    ys = [float(p[1]) for p in points]
    return min(xs), min(ys), max(xs), max(ys)


class RapidV3Engine(object):
    """RapidOCR 3.x（PP-OCRv6）适配器，带字符级结果"""

    name = "ppocr-v6"

    def __init__(self):
        from rapidocr import RapidOCR
        logging.basicConfig(level=logging.ERROR)
        self._eng = RapidOCR()

    def run(self, data):
        out = self._eng(data, return_word_box=True)
        txts = getattr(out, "txts", None)
        if not txts:
            return []
        scores = getattr(out, "scores", None) or ()
        boxes = getattr(out, "boxes", None)
        wrs = getattr(out, "word_results", None) or ()
        lines = []
        for i, t in enumerate(txts):
            text = str(t or "").strip()
            if not text:
                continue
            sc = float(scores[i]) if i < len(scores) and scores[i] is not None else 0.0
            box = None
            if boxes is not None and i < len(boxes):
                try:
                    box = union_box(boxes[i])
                except Exception:
                    box = None
            chars = []
            if i < len(wrs) and wrs[i]:
                for w in wrs[i]:
                    try:
                        ch = str(w[0])
                        csc = float(w[1])
                        cbox = union_box(w[2])
                    except Exception:
                        continue
                    if len(ch) != 1:
                        ch = ch[:1] if ch else ""
                        if not ch:
                            continue
                    cx = (cbox[0] + cbox[2]) / 2.0
                    cy = (cbox[1] + cbox[3]) / 2.0
                    chars.append((ch, csc, cx, cy, cbox[0], cbox[1], cbox[2], cbox[3]))
            if box is None and chars:
                box = (min(c[4] for c in chars), min(c[5] for c in chars),
                       max(c[6] for c in chars), max(c[7] for c in chars))
            if box is None:
                box = (0.0, 0.0, 0.0, 0.0)
            lines.append(Line(text, sc, box, chars))
        return lines

    def close(self):
        pass


class RapidV1Engine(object):
    """旧版 rapidocr_onnxruntime（PP-OCRv3）回退适配器，无字符级结果"""

    name = "ppocr-v3"

    def __init__(self):
        from rapidocr_onnxruntime import RapidOCR
        logging.basicConfig(level=logging.ERROR)
        self._eng = RapidOCR()

    def run(self, data):
        result, _elapse = self._eng(data)
        lines = []
        for item in (result or []):
            try:
                text = str(item[1]).strip()
                score = float(item[2])
                box = union_box(item[0])
            except Exception:
                continue
            if text:
                lines.append(Line(text, score, box))
        return lines

    def close(self):
        pass


def build_engine():
    try:
        return RapidV3Engine()
    except Exception:
        pass
    return RapidV1Engine()


# --------------------------------------------------------------------------- 图像预处理

def to_png(img):
    buf = io.BytesIO()
    img.save(buf, format="PNG")
    return buf.getvalue()


def enhance_variants(crop):
    """对局部裁剪图生成多个增强变体：原图 3x 放大、灰度自动对比度 3x、锐化灰度 4x"""
    from PIL import Image, ImageEnhance, ImageFilter, ImageOps
    out = []
    big = crop.resize((crop.width * 3, crop.height * 3), Image.LANCZOS)
    out.append(big)
    gray = ImageOps.autocontrast(ImageOps.grayscale(big))
    out.append(gray)
    sharp = ImageOps.autocontrast(ImageOps.grayscale(big)).filter(ImageFilter.SHARPEN)
    out.append(ImageEnhance.Contrast(sharp).enhance(1.5))
    return out


# --------------------------------------------------------------------------- 候选抽取

def scan_line_regex(line, names, snos):
    """从一行文本中用标签正则抽取姓名 / 学号候选"""
    c = re.sub(r"\s+", "", line.text)
    for m in NAME_LABEL.finditer(c):
        v = m.group(1).strip()
        if v and v not in NAME_STOPWORDS:
            put(names, v, line.score)
    for m in SNO_LABEL.finditer(c):
        v = normalize_sno(m.group(1))
        if v:
            put(snos, v, line.score)


def label_char_index(line, word):
    """在字符序列中定位标签（如「姓名」）的起始下标；找不到返回 -1。
    允许标签字符之间有空格/标点（OCR 偶尔把标签拆开）。"""
    if not line.has_chars():
        return -1
    chars = line.chars
    n = len(chars)
    for i in range(n):
        if chars[i][0] != word[0]:
            continue
        j = i + 1
        k = 1
        while j < n and k < len(word):
            ch = chars[j][0]
            if ch == word[k]:
                k += 1
                j += 1
            elif ch in " \u3000:：":
                j += 1
            else:
                break
        if k == len(word):
            return i
    return -1


def label_box_of(line, start_idx, n_label):
    """标签字符的外接框"""
    seg = line.chars[start_idx:start_idx + n_label]
    return (min(c[4] for c in seg), min(c[5] for c in seg),
            max(c[6] for c in seg), max(c[7] for c in seg))


def chars_after_label(line, start_idx, n_label, kind):
    """取标签之后同一行内的字符：
    kind='name' 取连续中文字符（最多 4 个）；kind='sno' 取连续数字类字符（8-16 个）。
    返回 (text, score) 或 None。"""
    chars = line.chars
    i = start_idx + n_label
    n = len(chars)
    # 跳过冒号 / 空格等分隔符
    while i < n and chars[i][0] in " \u3000:：.-—_":
        i += 1
    picked = []
    if kind == "name":
        while i < n and len(picked) < 4 and CN_CHAR.match(chars[i][0]):
            picked.append(chars[i])
            i += 1
        if len(picked) < 2:
            return None
        text = "".join(c[0] for c in picked)
        if text in NAME_STOPWORDS:
            return None
        score = min(line.score, sum(c[1] for c in picked) / len(picked))
        return text, score
    # 学号
    raw = []
    while i < n and len(raw) < 16 and DIGIT_CHAR.match(chars[i][0]):
        c = chars[i]
        # 只接受真数字或易混淆字母（O/o/I/l/|），其它字符停止
        if c[0] in "OoIl|" and c[1] < 0.55:
            break
        raw.append(c)
        i += 1
    if len(raw) < 8:
        return None
    digits = normalize_sno("".join(c[0] for c in raw))
    if not digits:
        return None
    score = min(line.score, sum(c[1] for c in raw) / len(raw))
    return digits, score


def scan_line_chars(line, names, snos):
    """字符级扫描：定位标签后取同一行后续字符作为候选"""
    if not line.has_chars():
        return
    for word, kind, bag in (("姓名", "name", names), ("学号", "sno", snos)):
        idx = label_char_index(line, word)
        if idx < 0:
            continue
        got = chars_after_label(line, idx, len(word), kind)
        if got:
            put(bag, got[0], got[1])


def find_label_in_lines(lines, word):
    """在一组识别行中定位标签，返回 (line, label_box) 或 None"""
    for line in lines:
        if word in re.sub(r"\s+", "", line.text):
            if line.has_chars():
                idx = label_char_index(line, word)
                if idx >= 0:
                    return line, label_box_of(line, idx, len(word))
            return line, line.box
        idx = label_char_index(line, word) if line.has_chars() else -1
        if idx >= 0:
            return line, label_box_of(line, idx, len(word))
    return None


def adjacent_value_candidates(lines, word, kind, bag):
    """几何补充：当姓名/学号的值不在标签同一行，而是在标签下方/右侧另一识别框内时，
    按标签框位置就近寻找候选。"""
    found = find_label_in_lines(lines, word)
    if not found:
        return
    label_line, lbox = found
    lx0, ly0, lx1, ly1 = lbox
    lw = max(1.0, lx1 - lx0)
    lh = max(1.0, ly1 - ly0)
    for line in lines:
        if line is label_line:
            continue
        c = re.sub(r"\s+", "", line.text)
        bx0, by0, bx1, by1 = line.box
        bcx = (bx0 + bx1) / 2.0
        bcy = (by0 + by1) / 2.0
        # 值应在标签右侧或下方，距离在 3 个标签宽度 / 2.5 个标签高度以内
        if bcx < lx0 - lw * 0.2 or bcx > lx1 + lw * 3.2:
            continue
        if bcy < ly0 - lh * 0.8 or bcy > ly1 + lh * 2.6:
            continue
        if bcx < lx1 - lw * 0.1 and bcy < ly1 + lh * 0.3:
            continue
        if kind == "name":
            if PURE_CN_NAME.match(c) and c not in NAME_STOPWORDS:
                put(bag, c, line.score)
            else:
                m = NAME_LABEL.search(c)
                if m and m.group(1) not in NAME_STOPWORDS:
                    put(bag, m.group(1), line.score)
        else:
            if re.match(r"^[0-9OoIl|_/\\\-]{8,16}$", c):
                v = normalize_sno(c)
                if v:
                    put(bag, v, line.score)


def scan_lines(lines, names, snos):
    for line in lines:
        scan_line_regex(line, names, snos)
        scan_line_chars(line, names, snos)
    adjacent_value_candidates(lines, "姓名", "name", names)
    adjacent_value_candidates(lines, "学号", "sno", snos)


def parse_name_region(lines, names):
    """值区域裁剪图（不含标签）识别出的纯中文短文本作为姓名候选"""
    for line in lines:
        c = re.sub(r"\s+", "", line.text)
        if PURE_CN_NAME.match(c):
            if c not in NAME_STOPWORDS:
                put(names, c, line.score)
            continue
        m = NAME_LABEL.search(c)
        if m and m.group(1) not in NAME_STOPWORDS:
            put(names, m.group(1), line.score)


def parse_sno_region(lines, snos):
    """值区域裁剪图（不含标签）识别出的纯数字串作为学号候选"""
    for line in lines:
        c = re.sub(r"\s+", "", line.text)
        if re.match(r"^[0-9OoIl|_/\\\-]{8,16}$", c):
            v = normalize_sno(c)
            if v:
                put(snos, v, line.score)
            continue
        m = SNO_LABEL.search(c)
        if m:
            v = normalize_sno(m.group(1))
            if v:
                put(snos, v, line.score)


# --------------------------------------------------------------------------- 主流程

def value_crop(img, lbox):
    """依据标签框裁剪右侧的值区域（含一定上下留白）"""
    w, h = img.size
    x0, y0, x1, y1 = lbox
    lw = max(8.0, x1 - x0)
    lh = max(8.0, y1 - y0)
    cx0 = max(0, int(x1 - lw * 0.15))
    cx1 = min(w, int(x1 + lw * 2.6))
    cy0 = max(0, int(y0 - lh * 0.45))
    cy1 = min(h, int(y1 + lh * 0.45))
    if cx1 - cx0 < 12 or cy1 - cy0 < 8:
        return None
    return img.crop((cx0, cy0, cx1, cy1))


def recognize(engine, path):
    from PIL import Image, ImageOps

    texts = []
    names = {}
    snos = {}

    def seen(lines):
        for ln in lines:
            t = re.sub(r"\s+", "", ln.text)
            if t and t not in texts:
                texts.append(t)

    try:
        img = Image.open(path)
        img = ImageOps.exif_transpose(img)
        img = img.convert("RGB")
    except Exception:
        return texts, names, snos
    w, h = img.size
    if w < 40 or h < 40:
        return texts, names, snos

    # 轮次 1：整图
    lines0 = engine.run(to_png(img))
    seen(lines0)
    scan_lines(lines0, names, snos)

    # 整图没找到任何标签时，尝试旋转 90° / 270°（横拍/竖拍证件照）
    if find_label_in_lines(lines0, "姓名") is None and find_label_in_lines(lines0, "学号") is None:
        for angle in (90, 270):
            rot = img.rotate(angle, expand=True)
            lr = engine.run(to_png(rot))
            seen(lr)
            scan_lines(lr, names, snos)
            if find_label_in_lines(lr, "姓名") is not None or find_label_in_lines(lr, "学号") is not None:
                lines0 = lr
                img = rot
                w, h = img.size
                break

    try:
        # 轮次 2：左下证件信息区（姓名/学号通常在左下）放大 + 增强
        crop = img.crop((int(w * 0.03), int(h * 0.45), int(w * 0.65), h))
        for v in enhance_variants(crop):
            lc = engine.run(to_png(v))
            seen(lc)
            scan_lines(lc, names, snos)

        # 轮次 3：按「姓名」「学号」标签框定位值区域，单独放大识别
        for word, kind in (("姓名", "name"), ("学号", "sno")):
            found = find_label_in_lines(lines0, word)
            if not found:
                continue
            region = value_crop(img, found[1])
            if region is None:
                continue
            for v in enhance_variants(region):
                lr = engine.run(to_png(v))
                seen(lr)
                if kind == "name":
                    parse_name_region(lr, names)
                else:
                    parse_sno_region(lr, snos)
                # 裁剪图里也可能完整带出标签
                scan_lines(lr, names, snos)
    except Exception:
        # 预处理失败不影响整图识别结果
        pass
    return texts, names, snos


def dedup_drop_fragments(cands):
    """去掉被更长候选包含的碎片（如「佳丽」⊂「姜佳丽」），保留更高的置信度"""
    keys = list(cands.keys())
    for a in keys:
        for b in keys:
            if a != b and a in b:
                if cands[a] <= cands[b]:
                    cands.pop(a, None)
                break
    return cands


def main():
    if len(sys.argv) < 2:
        emit({"ok": False, "error": "missing image path"})
        return
    path = sys.argv[1]
    try:
        engine = build_engine()
    except Exception as e:  # 运行环境缺少 OCR 依赖
        emit({"ok": False, "error": "ocr engine unavailable: %s" % str(e)[:200]})
        return
    try:
        texts, names, snos = recognize(engine, path)
        dedup_drop_fragments(names)
        emit({
            "ok": True,
            "engine": engine.name,
            "texts": texts,
            "names": ["%s|%.3f" % (k, v) for k, v in names.items()],
            "studentNos": ["%s|%.3f" % (k, v) for k, v in snos.items()],
        })
    except Exception as e:
        emit({"ok": False, "error": str(e)[:300]})
    finally:
        try:
            engine.close()
        except Exception:
            pass


if __name__ == "__main__":
    main()
