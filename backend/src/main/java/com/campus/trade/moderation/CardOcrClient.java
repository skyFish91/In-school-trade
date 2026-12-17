package com.campus.trade.moderation;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 证件照 OCR 客户端：调用本地 Python OCR 脚本识别证件照文字，用于实名认证 AI 审核时
 * 核对「证件照里是否真的出现填写的姓名 / 学号」。
 *
 * 脚本与解释器路径可用 application.yml 的 campus.ocr.* 或环境变量 OCR_PYTHON / OCR_PYTHONPATH / OCR_SCRIPT 覆盖。
 */
@Slf4j
@Component
public class CardOcrClient {

    private static final String DEFAULT_PYTHON = "C:/Users/Lenovo/.workbuddy/binaries/python/versions/3.13.12/python.exe";
    private static final String DEFAULT_PYTHONPATH = "C:/Users/Lenovo/.workbuddy/binaries/python/envs/default/Lib/site-packages";

    @Value("${campus.ocr.enabled:true}")
    private boolean enabled;

    @Value("${campus.ocr.python:}")
    private String pythonProp;

    @Value("${campus.ocr.pythonpath:}")
    private String pythonPathProp;

    @Value("${campus.ocr.script:}")
    private String scriptProp;

    @Value("${campus.ocr.timeout-ms:25000}")
    private long timeoutMs;

    /**
     * 一次 OCR 调用结果；available=false 表示环境不可用/超时，调用方应转人工而不是直接放行。
     * names / studentNos 为多轮识别抽取的候选，格式「文本|置信度」（如 姜佳丽|0.700）；
     * engine 为脚本实际使用的识别模型（如 ppocr-v6 / ppocr-v3）。
     */
    public record OcrOutcome(boolean available, List<String> texts, List<String> names,
                             List<String> studentNos, String engine, String error) {
        public String joined() {
            return texts == null ? "" : String.join("", texts);
        }
    }

    private transient String pythonCache;
    private transient String pythonPathCache;
    private transient String scriptCache;
    private transient Boolean engineHealthy;

    /** 识别图片中的全部文字 */
    public OcrOutcome recognize(File image) {
        if (!enabled) {
            return new OcrOutcome(false, List.of(), List.of(), List.of(), "", "ocr disabled");
        }
        if (image == null || !image.isFile()) {
            return new OcrOutcome(false, List.of(), List.of(), List.of(), "", "image missing");
        }
        String python = resolvePython();
        String script = resolveScript();
        if (python == null || script == null) {
            return new OcrOutcome(false, List.of(), List.of(), List.of(), "", "ocr runtime not found");
        }
        Process proc = null;
        try {
            ProcessBuilder pb = new ProcessBuilder(python, script, image.getAbsolutePath());
            pb.redirectErrorStream(true);
            pb.directory(new File(System.getProperty("user.dir")));
            String pp = resolvePythonPath();
            if (pp != null) {
                pb.environment().put("PYTHONPATH", pp);
            }
            pb.environment().put("PYTHONIOENCODING", "utf-8");
            pb.environment().put("PYTHONUTF8", "1");
            proc = pb.start();
            StringBuilder out = new StringBuilder();
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(proc.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) {
                    out.append(line).append('\n');
                }
            }
            if (!proc.waitFor(timeoutMs, TimeUnit.MILLISECONDS)) {
                proc.destroyForcibly();
                return new OcrOutcome(false, List.of(), List.of(), List.of(), "", "ocr timeout");
            }
            String text = out.toString().trim();
            String json = null;
            for (String line : text.split("\\R")) {
                String t = line.trim();
                if (t.startsWith("{") && t.endsWith("}")) {
                    json = t;
                }
            }
            if (json == null) {
                return new OcrOutcome(false, List.of(), List.of(), List.of(), "", "ocr bad output: " + shorten(text));
            }
            List<String> texts = parseArray(json, "texts");
            if (texts == null) {
                log.warn("[ocr] failed: {}", json);
                return new OcrOutcome(false, List.of(), List.of(), List.of(), "", json);
            }
            List<String> names = parseArray(json, "names");
            List<String> studentNos = parseArray(json, "studentNos");
            String engine = parseString(json, "engine");
            engineHealthy = true;
            return new OcrOutcome(true, texts,
                    names == null ? List.of() : names,
                    studentNos == null ? List.of() : studentNos,
                    engine == null ? "" : engine, null);
        } catch (Exception e) {
            log.warn("[ocr] invoke failed: {}", e.getMessage());
            return new OcrOutcome(false, List.of(), List.of(), List.of(), "", e.getClass().getSimpleName());
        } finally {
            if (proc != null && proc.isAlive()) {
                proc.destroyForcibly();
            }
        }
    }

    /** 极简 JSON 解析：提取指定字符串字段（如 engine），不存在返回 null */
    private static String parseString(String json, String key) {
        int k = json.indexOf("\"" + key + "\"");
        if (k < 0) {
            return null;
        }
        int colon = json.indexOf(':', k + key.length() + 2);
        if (colon < 0) {
            return null;
        }
        int i = colon + 1;
        while (i < json.length() && Character.isWhitespace(json.charAt(i))) {
            i++;
        }
        if (i >= json.length() || json.charAt(i) != '"') {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        i++;
        while (i < json.length()) {
            char c = json.charAt(i);
            if (c == '\\' && i + 1 < json.length()) {
                sb.append(json.charAt(i + 1));
                i += 2;
                continue;
            }
            if (c == '"') {
                break;
            }
            sb.append(c);
            i++;
        }
        return sb.toString();
    }

    /** 极简 JSON 解析：只提取 "ok" 与指定字符串数组（避免为了一个脚本额外引依赖） */
    private static List<String> parseArray(String json, String key) {
        if (!json.contains("\"ok\": true") && !json.contains("\"ok\":true")) {
            return null;
        }
        int arr = json.indexOf("\"" + key + "\"");
        if (arr < 0) {
            return List.of();
        }
        int start = json.indexOf('[', arr);
        // 找到与该 '[' 配对的 ']'（跳过字符串内部的括号），不能直接用 lastIndexOf
        int end = -1;
        boolean inStr = false;
        for (int i = start + 1; start >= 0 && i < json.length(); i++) {
            char ch = json.charAt(i);
            if (inStr) {
                if (ch == '\\') {
                    i++;
                } else if (ch == '"') {
                    inStr = false;
                }
            } else if (ch == '"') {
                inStr = true;
            } else if (ch == ']') {
                end = i;
                break;
            }
        }
        List<String> out = new ArrayList<>();
        if (start < 0 || end < start) {
            return out;
        }
        String body = json.substring(start + 1, end);
        StringBuilder cur = new StringBuilder();
        boolean in = false;
        for (int i = 0; i < body.length(); i++) {
            char c = body.charAt(i);
            if (in) {
                if (c == '\\' && i + 1 < body.length()) {
                    char n = body.charAt(++i);
                    switch (n) {
                        case 'n' -> cur.append('\n');
                        case 't' -> cur.append('\t');
                        case 'u' -> {
                            if (i + 4 < body.length()) {
                                try {
                                    cur.append((char) Integer.parseInt(body.substring(i + 1, i + 5), 16));
                                    i += 4;
                                } catch (Exception ignored) {
                                    // 非法转义直接忽略
                                }
                            }
                        }
                        default -> cur.append(n);
                    }
                } else if (c == '"') {
                    out.add(cur.toString());
                    cur.setLength(0);
                    in = false;
                } else {
                    cur.append(c);
                }
            } else if (c == '"') {
                in = true;
            }
        }
        return out;
    }

    private String resolvePython() {
        if (pythonCache != null) return pythonCache;
        List<String> cands = new ArrayList<>();
        addIfBlank(cands, pythonProp);
        addIfBlank(cands, System.getenv("OCR_PYTHON"));
        cands.add(DEFAULT_PYTHON);
        cands.add("python");
        cands.add("python3");
        for (String c : cands) {
            File f = new File(c);
            if (f.isAbsolute()) {
                if (f.isFile()) {
                    pythonCache = f.getAbsolutePath();
                    return pythonCache;
                }
            } else {
                pythonCache = c;
                return pythonCache;
            }
        }
        return null;
    }

    private String resolvePythonPath() {
        if (pythonPathCache != null) return pythonPathCache;
        List<String> cands = new ArrayList<>();
        addIfBlank(cands, pythonPathProp);
        addIfBlank(cands, System.getenv("OCR_PYTHONPATH"));
        cands.add(DEFAULT_PYTHONPATH);
        for (String c : cands) {
            if (Files.isDirectory(Paths.get(c))) {
                pythonPathCache = c;
                return pythonPathCache;
            }
        }
        return null;
    }

    private String resolveScript() {
        if (scriptCache != null) return scriptCache;
        List<Path> cands = new ArrayList<>();
        if (scriptProp != null && !scriptProp.isBlank()) {
            cands.add(Paths.get(scriptProp.trim()));
        }
        String env = System.getenv("OCR_SCRIPT");
        if (env != null && !env.isBlank()) {
            cands.add(Paths.get(env.trim()));
        }
        Path cwd = Paths.get(System.getProperty("user.dir"));
        cands.add(cwd.resolve("tools").resolve("ocr_card.py"));
        cands.add(cwd.resolve("backend").resolve("tools").resolve("ocr_card.py"));
        try {
            URL url = CardOcrClient.class.getProtectionDomain().getCodeSource().getLocation();
            Path jar = Paths.get(url.toURI());
            Path backendDir = jar.getParent() == null ? null : jar.getParent().getParent();
            if (backendDir != null) {
                cands.add(backendDir.resolve("tools").resolve("ocr_card.py"));
            }
        } catch (Exception ignored) {
            // jar 路径解析失败则跳过
        }
        for (Path p : cands) {
            if (Files.isRegularFile(p)) {
                scriptCache = p.toAbsolutePath().toString();
                return scriptCache;
            }
        }
        return null;
    }

    private static void addIfBlank(List<String> list, String v) {
        if (v != null && !v.isBlank()) {
            list.add(v.trim());
        }
    }

    private static String shorten(String s) {
        if (s == null) return "";
        return s.length() <= 200 ? s : s.substring(0, 200);
    }
}
