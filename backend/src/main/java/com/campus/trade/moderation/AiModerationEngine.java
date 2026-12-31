package com.campus.trade.moderation;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * AI 智能审核引擎（本地规则 + 图像特征检测，可选大模型增强）。
 * 物品审核：违禁词库 / 站外引流 / 夸大宣传 / 分类价格异常 / 图片质量与空白检测；
 * 实名审核：姓名格式与占位词 / 学号规则与重复占用 / 手机号号段 / 昵称合规 / 证件照质量与同图多账号检测。
 */
@Service
@RequiredArgsConstructor
public class AiModerationEngine {

    private static final Pattern PHONE = Pattern.compile("(?<!\\d)1[3-9]\\d{9}(?!\\d)");
    private static final Pattern WECHAT = Pattern.compile("(?:微信|vx|wx|v信|薇信|weixin|wechat)\\s*[:：]?\\s*[a-z0-9_-]{5,}");
    private static final Pattern ASK_ADD = Pattern.compile("加(?:我)?(?:微信|vx|wx|v信|qq|扣扣)|私聊|私我|联系方式|加好友");
    private static final Pattern URL = Pattern.compile("(?:https?://|www\\.)\\S+|[a-z0-9-]+\\.(?:com|cn|net|top|xyz|shop|club)(?![a-z])");
    private static final Pattern VALID_PHONE = Pattern.compile("^1(?:3\\d|4[5-9]|5[0-35-9]|6[2567]|7[0-8]|8\\d|9[0-35-9])\\d{8}$");
    private static final Pattern CN_NAME = Pattern.compile("^[\\u4e00-\\u9fa5·]{2,20}$");
    private static final Pattern STUDENT_NO = Pattern.compile("^\\d{8,12}$");

    private final LlmModerationClient llm;
    private final CardOcrClient ocrClient;
    private final VisionModerationClient vision;

    // ------------------------------------------------------------------ 物品合规审核

    public ModerationResult reviewItem(String title, String description, List<String> tags, List<String> images,
                                       BigDecimal price, BigDecimal categoryMedian, String categoryName) {
        long t0 = System.currentTimeMillis();
        ModerationResult r = new ModerationResult();
        String safeTitle = title == null ? "" : title.trim();
        String safeDesc = description == null ? "" : description.trim();
        String tagText = tags == null ? "" : String.join(" ", tags);
        String text = safeTitle + " " + safeDesc + " " + tagText;
        String norm = normalize(text);
        String comp = compact(norm);

        // 1) 词库扫描：违禁品 / 引导站外 / 夸大宣传
        scanRules(norm, comp, ModerationLexicon.ITEM_RULES, r);
        scanRules(norm, comp, ModerationLexicon.LURE_RULES, r);
        scanRules(norm, comp, ModerationLexicon.EXAGGERATION_RULES, r);

        // 2) 联系方式与外链检测（正则）
        if (PHONE.matcher(norm).find()) {
            r.addHit("C01", "疑似留下手机号站外联系", "MID", "正文出现 11 位手机号，可能引导脱离平台交易");
        }
        if (WECHAT.matcher(norm).find() || ASK_ADD.matcher(norm).find()) {
            r.addHit("C03", "引导脱离平台交易", "MID", "正文出现加微信/私聊/联系方式等站外引流表述");
        }
        if (URL.matcher(norm).find()) {
            r.addHit("C02", "疑似站外链接", "MID", "正文出现外部网址或域名");
        }

        // 3) 标题与描述完整性
        if (safeTitle.length() < 2 || !safeTitle.matches(".*[\\u4e00-\\u9fa5a-zA-Z].*")) {
            r.addHit("C05", "标题信息不足", "MID", "标题需包含可识别的物品名称");
        }
        if (safeDesc.isEmpty()) {
            r.addHit("C13", "未填写物品描述", "LOW", "描述为空，买家难以判断成色与瑕疵");
        }

        // 4) 价格异常：与同类中位价对比
        if (price != null && categoryMedian != null && categoryMedian.compareTo(BigDecimal.TEN) > 0) {
            BigDecimal floor = categoryMedian.multiply(new BigDecimal("0.12"));
            if (price.compareTo(floor) < 0) {
                r.addHit("C07", "价格显著低于同类", "MID",
                        "标价 ¥" + price.stripTrailingZeros().toPlainString()
                                + "，同类中位价 ¥" + categoryMedian.stripTrailingZeros().toPlainString()
                                + "，疑似低价引流或诈骗");
            }
        }
        if (price != null && price.compareTo(new BigDecimal("50000")) > 0) {
            r.addHit("C08", "价格异常偏高", "MID", "标价超过 ¥50000，需人工确认交易真实性");
        }

        // 5) 图片质量与内容安全检测
        if (images == null || images.isEmpty()) {
            r.addHit("C06", "缺少实物照片", "LOW", "未上传任何物品照片");
        } else {
            inspectItemImages(images, r);
        }

        // 6) 可选大模型增强（仅加严）
        mergeLlm(r, "ITEM", "分类：" + (categoryName == null ? "未分类" : categoryName)
                + "\n标题：" + safeTitle + "\n描述：" + safeDesc + "\n标签：" + tagText
                + "\n价格：" + (price == null ? "-" : price.toPlainString()));

        r.setSnapshot(("标题：" + safeTitle + "；描述：" + safeDesc).substring(0,
                Math.min(240, ("标题：" + safeTitle + "；描述：" + safeDesc).length())));
        r.setCostMs(System.currentTimeMillis() - t0);
        return r;
    }

    private void inspectItemImages(List<String> images, ModerationResult r) {
        int idx = 0;
        Map<String, VisionModerationClient.Detection> weaponBest = new LinkedHashMap<>();
        Map<String, Integer> weaponIdx = new LinkedHashMap<>();
        for (String url : images) {
            idx++;
            if (url == null || url.isBlank()) continue;
            if (url.startsWith("http://") || url.startsWith("https://")) {
                continue; // 外链图片不落到本地，跳过像素检测
            }
            File f = resolveUpload(url);
            if (f == null || !f.exists() || !f.isFile()) {
                r.addHit("C09", "图片文件缺失", "LOW", "第 " + idx + " 张图片无法访问");
                continue;
            }
            BufferedImage img;
            try {
                img = ImageIO.read(f);
            } catch (Exception e) {
                img = null;
            }
            if (img == null) {
                r.addHit("C09", "图片无法解析", "LOW", "第 " + idx + " 张图片不是有效图片或格式不受支持");
                continue;
            }
            int w = img.getWidth(), h = img.getHeight();
            if (w < 80 || h < 80) {
                r.addHit("C10", "图片分辨率过低", "LOW", "第 " + idx + " 张图片仅 " + w + "×" + h);
            }
            double ratio = w * 1.0 / Math.max(1, h);
            if (ratio > 6.0 || ratio < 0.16) {
                r.addHit("C11", "图片比例异常", "LOW", "第 " + idx + " 张图片宽高比 " + String.format("%.2f", ratio));
            }
            if (isNearBlank(img)) {
                r.addHit("C12", "图片近似空白", "LOW", "第 " + idx + " 张图片近似纯色/空白，缺少有效内容");
            }
            // 本地视觉模型：识别图片中的刀具 / 枪械等违禁品（离线 ONNX，不联网）
            if (vision != null && vision.enabled()) {
                for (VisionModerationClient.Detection d : vision.detect(f)) {
                    VisionModerationClient.Detection old = weaponBest.get(d.label());
                    if (old == null || d.confidence() > old.confidence()) {
                        weaponBest.put(d.label(), d);
                        weaponIdx.put(d.label(), idx);
                    }
                }
            }
        }
        for (Map.Entry<String, VisionModerationClient.Detection> e : weaponBest.entrySet()) {
            VisionModerationClient.Detection d = e.getValue();
            int imageIdx = weaponIdx.getOrDefault(e.getKey(), 0);
            String conf = Math.round(d.confidence() * 100) + "%（置信度 " + String.format("%.2f", d.confidence()) + "）";
            if ("gun".equals(d.label())) {
                r.addHit("C21", "图片疑似枪械", "HIGH",
                        "第 " + imageIdx + " 张图片检测到枪械，" + conf + "，属于违禁品");
            } else if ("knife".equals(d.label())) {
                boolean high = d.confidence() >= vision.rejectConfidence();
                r.addHit("C20", "图片疑似刀具", high ? "HIGH" : "MID",
                        "第 " + imageIdx + " 张图片检测到刀具，" + conf
                                + (high ? "，达到自动驳回阈值" : "，建议人工复核确认是否属于管制刀具"));
            }
        }
    }

    // ------------------------------------------------------------------ 实名审核

    public ModerationResult reviewRealname(String realName, String studentNo, String regStudentNo,
                                           String phone, String nickname, String cardImageUrl,
                                           boolean studentNoTaken, boolean cardHashTaken) {
        long t0 = System.currentTimeMillis();
        ModerationResult r = new ModerationResult();
        String name = realName == null ? "" : realName.trim();
        String sno = studentNo == null ? "" : studentNo.trim();
        String nick = nickname == null ? "" : nickname.trim();

        // 1) 姓名
        if (name.isEmpty()) {
            r.addHit("R01", "真实姓名缺失", "HIGH", "未填写真实姓名");
        } else if (ModerationLexicon.NAME_REJECT.contains(name.toLowerCase())) {
            r.addHit("R02", "姓名疑似占位或虚假", "HIGH", "姓名「" + name + "」属于禁用占位词");
        } else if (!CN_NAME.matcher(name).matches()) {
            r.addHit("R01", "姓名格式不合规", "HIGH", "真实姓名须为 2-20 位中文汉字（少数民族姓名可含间隔号）");
        } else if (ModerationLexicon.NAME_REVIEW.contains(name)) {
            r.addHit("R03", "姓名疑似占位姓名", "MID", "姓名「" + name + "」为常见演示占位名，需人工核对证件");
        }

        // 2) 学号
        if (!STUDENT_NO.matcher(sno).matches()) {
            r.addHit("R04", "学号格式不合规", "HIGH", "学号须为 8-12 位数字");
        } else {
            if (regStudentNo != null && !regStudentNo.isBlank() && !regStudentNo.equals(sno)) {
                r.addHit("R05", "学号与注册账号不一致", "HIGH", "提交学号 " + sno + " 与注册学号 " + regStudentNo + " 不一致");
            }
            if (studentNoTaken) {
                r.addHit("R06", "学号已被其他账号实名", "HIGH", "学号 " + sno + " 已被其他账号用于实名认证");
            }
            if (isSuspiciousStudentNo(sno)) {
                r.addHit("R07", "学号疑似伪造", "MID", "学号 " + sno + " 为重复或连续数字，需人工核对");
            }
        }

        // 3) 手机号号段
        if (phone == null || !VALID_PHONE.matcher(phone.trim()).matches()) {
            r.addHit("R08", "手机号号段异常", "MID", "手机号不符合国内运营商号段规则");
        }

        // 4) 昵称合规
        if (!nick.isEmpty()) {
            String norm = normalize(nick);
            String comp = compact(norm);
            outer:
            for (ModerationLexicon.Rule rule : ModerationLexicon.ITEM_RULES) {
                for (String kw : rule.keywords()) {
                    if (containsKeyword(norm, comp, kw)) {
                        r.addHit("R09", "昵称含违规内容", "HIGH", "昵称命中「" + rule.name() + "」关键词：" + kw);
                        break outer;
                    }
                }
            }
            if (PHONE.matcher(norm).find() || WECHAT.matcher(norm).find() || ASK_ADD.matcher(norm).find()) {
                r.addHit("R09", "昵称含站外引流信息", "MID", "昵称疑似包含手机号或微信等联系方式");
            }
        }

        // 5) 证件照
        if (cardImageUrl == null || cardImageUrl.isBlank()) {
            r.addHit("R10", "未上传证件照", "HIGH", "实名认证必须上传学生证 / 校园卡照片");
        } else if (!cardImageUrl.startsWith("http://") && !cardImageUrl.startsWith("https://")) {
            File f = resolveUpload(cardImageUrl);
            if (f == null || !f.exists() || !f.isFile()) {
                r.addHit("R11", "证件照无法读取", "MID", "证件照文件不存在或无法访问");
            } else {
                BufferedImage img;
                try {
                    img = ImageIO.read(f);
                } catch (Exception e) {
                    img = null;
                }
                if (img == null) {
                    r.addHit("R11", "证件照无法解析", "MID", "证件照不是有效图片或格式不受支持，无法完成清晰度检测");
                } else {
                    int w = img.getWidth(), h = img.getHeight();
                    if (w < 300 || h < 200) {
                        r.addHit("R12", "证件照分辨率过低", "MID", "证件照仅 " + w + "×" + h + "，需能看清姓名与学号");
                    }
                    double ratio = w * 1.0 / Math.max(1, h);
                    if (ratio < 0.4 || ratio > 2.6) {
                        r.addHit("R13", "证件照比例异常", "MID", "宽高比 " + String.format("%.2f", ratio) + "，疑似非证件照");
                    }
                    if (isNearBlank(img)) {
                        r.addHit("R14", "证件照近似空白", "MID", "证件照近似纯色/空白，未拍到有效证件信息");
                    }

                    // 5.1) 证件照 OCR 内容核验：多轮识别的候选姓名 / 学号 + 置信度
                    CardOcrClient.OcrOutcome ocr = ocrClient.recognize(f);
                    if (!ocr.available()) {
                        r.addHit("R16", "证件照内容核验未完成", "MID",
                                "证件照文字识别未完成，需人工核对证件内容");
                    } else {
                        String ocrModel = ocr.engine() == null ? "" : ocr.engine().trim();
                        String engineTag = "local-rule+ocr-v4" + (ocrModel.isEmpty() ? "" : "/" + ocrModel);
                        r.setEngine(engineTag.length() > 32 ? engineTag.substring(0, 32) : engineTag);
                        Map<String, Double> nameCands = parseCands(ocr.names(), false);
                        Map<String, Double> snoCands = parseCands(ocr.studentNos(), true);
                        String normName = compact(normalize(name));
                        String nameStatus = candStatus(nameCands, normName, 0.85);
                        String snoStatus = candStatus(snoCands, sno, 0.75);

                        if ("NONE".equals(nameStatus) && "NONE".equals(snoStatus)) {
                            r.addHit("R17", "证件照与填写信息不符", "HIGH",
                                    "证件照中未识别到姓名「" + name + "」或学号「" + sno + "」，疑似非本人学生证 / 校园卡");
                        } else if ("MISMATCH".equals(snoStatus)) {
                            r.addHit("R19", "证件照学号与填写不一致", "HIGH",
                                    "证件照中识别到的学号为「" + soloKey(snoCands) + "」，与填写的「" + sno
                                            + "」不一致，请核对学号后重新上传清晰证件照");
                        } else if ("MISMATCH".equals(nameStatus)) {
                            r.addHit("R18", "证件照姓名与填写不一致", "HIGH",
                                    "证件照中识别到的姓名为「" + soloKey(nameCands) + "」，与填写的「" + name
                                            + "」不一致，请核对姓名后重新上传清晰证件照");
                        } else if (!"MATCH".equals(nameStatus) || !"MATCH".equals(snoStatus)) {
                            // 置信度不足、多轮候选互相矛盾或未识别到：不自动通过，转人工核对，
                            // 避免把 OCR 的某一次误读当成「与填写一致」放行
                            r.addHit("R20", "证件照识别结果不稳定", "MID",
                                    "证件照多轮识别结果无法自动确认与填写一致（姓名候选：" + candDesc(nameCands)
                                            + "；学号候选：" + candDesc(snoCands) + "），转人工核对证件");
                        }
                    }
                }
            }
            if (cardHashTaken) {
                r.addHit("R15", "证件照已被其他账号使用", "HIGH", "同一张证件照已用于其他账号的实名认证");
            }
        }

        // 6) 可选大模型增强（仅加严）
        mergeLlm(r, "REALNAME", "真实姓名：" + name + "\n学号：" + sno + "\n手机号：" + (phone == null ? "" : phone)
                + "\n昵称：" + nick);

        String snap = "姓名：" + name + "；学号：" + sno + "；昵称：" + nick;
        r.setSnapshot(snap.substring(0, Math.min(200, snap.length())));
        r.setCostMs(System.currentTimeMillis() - t0);
        return r;
    }

    // ------------------------------------------------------------------ 通用工具

    private void scanRules(String norm, String comp, List<ModerationLexicon.Rule> rules, ModerationResult r) {
        for (ModerationLexicon.Rule rule : rules) {
            for (String kw : rule.keywords()) {
                if (containsKeyword(norm, comp, kw)) {
                    r.addHit(rule.code(), rule.name(), rule.level(), "命中关键词：「" + kw + "」");
                    break;
                }
            }
        }
    }

    private boolean containsKeyword(String norm, String comp, String keyword) {
        if (keyword == null || keyword.isBlank()) return false;
        String kw = keyword.toLowerCase();
        if (kw.matches("[a-z0-9]+")) {
            // 英文/数字短词按词边界匹配，避免误伤普通单词
            return Pattern.compile("(?<![a-z0-9])" + Pattern.quote(kw) + "(?![a-z0-9])").matcher(norm).find();
        }
        return norm.contains(kw) || comp.contains(compact(kw));
    }

    private void mergeLlm(ModerationResult r, String bizType, String content) {
        if (!llm.available()) {
            r.finalizeDecision();
            return;
        }
        llm.review(bizType, content).ifPresent(v -> {
            r.setEngine("llm:" + llm.modelName() + "+local-v1");
            for (ModerationResult.Hit h : v.hits()) {
                r.addHit(h.getCode() == null ? "LLM" : h.getCode(),
                        h.getName() == null ? "大模型风险提示" : h.getName(),
                        h.getLevel() == null ? "MID" : h.getLevel(),
                        h.getDetail() == null ? "" : h.getDetail());
            }
            if (v.result() == ModerationResult.REJECT
                    && r.getHits().stream().noneMatch(h -> "HIGH".equals(h.getLevel()))) {
                r.addHit("LLM-REJECT", "大模型判定高风险", "HIGH",
                        v.summary() == null || v.summary().isBlank() ? "大模型判定该内容不符合平台规范" : v.summary());
            } else if (v.result() == ModerationResult.REVIEW
                    && r.getHits().stream().noneMatch(h -> "HIGH".equals(h.getLevel()) || "MID".equals(h.getLevel()))) {
                r.addHit("LLM-REVIEW", "大模型建议人工复核", "MID",
                        v.summary() == null || v.summary().isBlank() ? "大模型建议人工复核" : v.summary());
            }
        });
        r.finalizeDecision();
    }

    /** 解析「文本|置信度」候选列表为 文本->最高置信度 */
    private static Map<String, Double> parseCands(List<String> raw, boolean digitsOnly) {
        Map<String, Double> m = new LinkedHashMap<>();
        if (raw == null) {
            return m;
        }
        for (String c : raw) {
            String[] p = c == null ? new String[0] : c.split("\\|");
            String txt = p.length > 0 && p[0] != null ? p[0].trim() : "";
            txt = digitsOnly ? txt.replaceAll("[^0-9]", "") : compact(normalize(txt));
            double sc = p.length > 1 ? parseConf(p[1]) : 0;
            if (txt.isEmpty()) {
                continue;
            }
            Double old = m.get(txt);
            if (old == null || sc > old) {
                m.put(txt, sc);
            }
        }
        return m;
    }

    /**
     * 判断 a 是否是 b 的"残缺误读"：a 为 b 的子串（如「佳丽」⊂「姜佳丽」），
     * 或 a 为 b 的子序列（漏字误读，如「姜丽」是「姜佳丽」漏掉「佳」）。
     */
    private static boolean isFragmentOf(String a, String b) {
        if (a.isEmpty() || b.isEmpty() || a.equals(b)) {
            return false;
        }
        if (b.contains(a)) {
            return true;
        }
        int i = 0;
        for (int j = 0; j < b.length() && i < a.length(); j++) {
            if (a.charAt(i) == b.charAt(j)) {
                i++;
            }
        }
        return i == a.length();
    }

    /** 剔除被更长候选覆盖且置信度不更高的碎片候选（只用于判断"填写值以外的唯一读数"） */
    private static void dropDominatedFragments(Map<String, Double> cands) {
        List<String> keys = new ArrayList<>(cands.keySet());
        for (String a : keys) {
            for (String b : keys) {
                if (!a.equals(b) && isFragmentOf(a, b)
                        && cands.getOrDefault(b, 0.0) >= cands.getOrDefault(a, 0.0) - 1e-9) {
                    cands.remove(a);
                    break;
                }
            }
        }
    }

    /**
     * 候选与填写值的匹配状态：
     * MATCH 唯一候选且等于填写；CONFLICT 候选里既有填写值也有别的名字；
     * MISMATCH 唯一候选（置信度足够）是另一个值；UNCERTAIN 低置信/多候选不含填写；NONE 未识别到。
     */
    private static String candStatus(Map<String, Double> cands, String expect, double minConf) {
        if (cands.isEmpty()) {
            return "NONE";
        }
        if (cands.containsKey(expect)) {
            if (cands.size() == 1) {
                return "MATCH";
            }
            // 填写值在候选里：其余候选必须都是填写值的残缺误读（子串/漏字）且置信度不更高，
            // 才认为结果一致；若出现势均力敌的另一个结果（如真名「姜丽」vs 误读「姜佳丽」），转人工
            double expScore = cands.get(expect);
            for (Map.Entry<String, Double> e : cands.entrySet()) {
                if (e.getKey().equals(expect)) {
                    continue;
                }
                if (!isFragmentOf(e.getKey(), expect) || e.getValue() > expScore + 1e-9) {
                    return "CONFLICT";
                }
            }
            return "MATCH";
        }
        // 填写值不在候选里：先剔除被更长候选覆盖的碎片，再看是否只剩唯一高置信读数
        Map<String, Double> pruned = new LinkedHashMap<>(cands);
        dropDominatedFragments(pruned);
        if (pruned.size() == 1) {
            double sc = pruned.values().iterator().next();
            if (sc >= minConf) {
                return "MISMATCH";
            }
        }
        return "UNCERTAIN";
    }

    private static String soloKey(Map<String, Double> cands) {
        return cands.isEmpty() ? "" : cands.keySet().iterator().next();
    }

    private static String candDesc(Map<String, Double> cands) {
        if (cands.isEmpty()) {
            return "无";
        }
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Double> e : cands.entrySet()) {
            if (sb.length() > 0) {
                sb.append("、");
            }
            sb.append(e.getKey()).append(String.format("%.2f", e.getValue()));
        }
        return sb.toString();
    }

    private static double parseConf(String s) {
        try {
            return Double.parseDouble(s.trim());
        } catch (Exception e) {
            return 0;
        }
    }

    private static String normalize(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length());
        for (char c : s.toCharArray()) {
            if (c == '\u3000') {
                sb.append(' ');
            } else if (c >= '\uFF01' && c <= '\uFF5E') {
                sb.append((char) (c - 0xFEE0));
            } else if (c == '\u200B' || c == '\u200C' || c == '\u200D' || c == '\uFEFF') {
                // 零宽字符：用于绕过关键词检测，直接剔除
            } else {
                sb.append(c);
            }
        }
        return sb.toString().toLowerCase();
    }

    /** 去掉空格、标点、分隔符后的紧凑文本，用于对抗「代 考」「管*制*刀*具」等变体 */
    private static String compact(String normalized) {
        return normalized.replaceAll("[^a-z0-9\\u4e00-\\u9fa5]", "");
    }

    private static boolean isSuspiciousStudentNo(String sno) {
        if (sno.matches("(\\d)\\1+")) return true;
        String[] seq = {"01234567", "12345678", "23456789", "98765432", "87654321", "123456789", "987654321"};
        for (String s : seq) {
            if (sno.contains(s)) return true;
        }
        return false;
    }

    /** 将 /uploads/xxx 解析为本地上传目录下的文件；外链或非法路径返回 null */
    public File resolveUpload(String url) {
        if (url == null || !url.startsWith("/uploads/")) return null;
        String name = url.substring("/uploads/".length());
        if (name.isBlank() || name.contains("..") || name.contains("/") || name.contains("\\")) return null;
        return new File(System.getProperty("user.dir"), "uploads" + File.separator + name);
    }

    /** 计算上传文件 SHA-256，用于证件照同图多账号检测 */
    public String uploadSha256(String url) {
        File f = resolveUpload(url);
        if (f == null || !f.exists() || !f.isFile()) return null;
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(Files.readAllBytes(f.toPath())));
        } catch (Exception e) {
            return null;
        }
    }

    /** 抽样计算亮度标准差，判断图片是否近似纯色 / 空白 */
    private static boolean isNearBlank(BufferedImage img) {
        int w = img.getWidth(), h = img.getHeight();
        int stepX = Math.max(1, w / 32), stepY = Math.max(1, h / 32);
        long sum = 0, sq = 0;
        int n = 0;
        for (int y = 0; y < h; y += stepY) {
            for (int x = 0; x < w; x += stepX) {
                int rgb = img.getRGB(x, y);
                int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
                double lum = 0.299 * r + 0.587 * g + 0.114 * b;
                sum += (long) lum;
                sq += (long) (lum * lum);
                n++;
            }
        }
        if (n == 0) return true;
        double mean = sum * 1.0 / n;
        double var = sq * 1.0 / n - mean * mean;
        return Math.sqrt(Math.max(0, var)) < 4.0;
    }
}
