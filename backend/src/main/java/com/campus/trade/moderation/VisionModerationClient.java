package com.campus.trade.moderation;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.InputStream;
import java.nio.FloatBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 本地离线视觉审核客户端：在 JVM 内通过 ONNX Runtime 运行 YOLO 检测模型，
 * 识别物品图片中的刀具 / 枪械等违禁品，不依赖外部网络或 API Key。
 *
 * 模型默认打包在 classpath 的 models/weapon-yolo11n.onnx，
 * 也支持通过 campus.ai.vision.model 指定外部模型文件覆盖。
 */
@Slf4j
@Component
public class VisionModerationClient {

    /** 模型输入尺寸（YOLOv8/YOLO11 默认 640） */
    private static final int INPUT_SIZE = 640;
    private static final int PAD_COLOR = 114;
    private static final float NMS_IOU = 0.45f;
    /** 模型类别顺序与导出的权重一致：0=gun，1=knife */
    private static final String[] LABELS = {"gun", "knife"};

    private final boolean enabled;
    /** 外部模型路径，留空则加载 classpath 内置模型 */
    private final String modelPath;
    /** 低于该置信度不认为检测到目标；置信度区间 [confidence, reject-confidence) 转人工复核 */
    private final float confidence;
    /** 达到该置信度直接判为高风险并驳回 */
    private final float rejectConfidence;

    public VisionModerationClient(
            @Value("${campus.ai.vision.enabled:true}") boolean enabled,
            @Value("${campus.ai.vision.model:}") String modelPath,
            @Value("${campus.ai.vision.confidence:0.70}") float confidence,
            @Value("${campus.ai.vision.reject-confidence:0.85}") float rejectConfidence) {
        this.enabled = enabled;
        this.modelPath = modelPath;
        this.confidence = confidence;
        this.rejectConfidence = rejectConfidence;
    }

    private final Object initLock = new Object();
    private volatile OrtSession session;
    private volatile boolean initTried;

    public record Detection(String label, float confidence, float x, float y, float width, float height) {}

    public boolean enabled() {
        return enabled;
    }

    public float confidence() {
        return confidence;
    }

    public float rejectConfidence() {
        return rejectConfidence;
    }

    /**
     * 检测图片中的刀具 / 枪械；模型未就绪或图片无法读取时返回空列表，不影响原有审核流程。
     */
    public List<Detection> detect(File image) {
        if (!enabled || image == null || !image.isFile()) {
            return List.of();
        }
        OrtSession s = session();
        if (s == null) {
            return List.of();
        }
        BufferedImage img;
        try {
            img = ImageIO.read(image);
        } catch (Exception e) {
            return List.of();
        }
        if (img == null) {
            return List.of();
        }
        try {
            float[] input = preprocess(img);
            long[] shape = {1, 3, INPUT_SIZE, INPUT_SIZE};
            try (OnnxTensor tensor = OnnxTensor.createTensor(OrtEnvironment.getEnvironment(),
                    FloatBuffer.wrap(input), shape);
                 OrtSession.Result result = s.run(Map.of(s.getInputNames().iterator().next(), tensor))) {
                OnnxTensor out = (OnnxTensor) result.get(0);
                float[] data = readFloats(out);
                long[] outShape = out.getInfo().getShape();
                return parse(data, outShape);
            }
        } catch (Exception e) {
            log.warn("[vision] 图片检测失败，跳过视觉审核：{}", e.getMessage());
            return List.of();
        }
    }

    private OrtSession session() {
        OrtSession s = session;
        if (s != null) {
            return s;
        }
        synchronized (initLock) {
            if (initTried) {
                return session;
            }
            initTried = true;
            try {
                OrtEnvironment env = OrtEnvironment.getEnvironment();
                OrtSession.SessionOptions opts = new OrtSession.SessionOptions();
                opts.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT);
                opts.setIntraOpNumThreads(Math.min(4, Math.max(1, Runtime.getRuntime().availableProcessors())));
                opts.setInterOpNumThreads(1);
                byte[] bytes = loadModelBytes();
                if (bytes == null) {
                    log.warn("[vision] 未找到视觉审核模型，跳过图片违禁品检测");
                    return null;
                }
                session = env.createSession(bytes, opts);
                log.info("[vision] 本地视觉模型加载成功：{}（{} KB），类别 {}",
                        modelPath == null || modelPath.isBlank() ? "classpath:models/weapon-yolo11n.onnx" : modelPath,
                        bytes.length / 1024, String.join("/", LABELS));
            } catch (Exception e) {
                log.warn("[vision] 本地视觉模型加载失败，跳过图片违禁品检测：{}", e.getMessage());
            }
            return session;
        }
    }

    private byte[] loadModelBytes() throws Exception {
        if (modelPath != null && !modelPath.isBlank()) {
            String p = modelPath.trim();
            if (p.startsWith("classpath:")) {
                p = p.substring("classpath:".length());
                if (!p.startsWith("/")) {
                    p = "/" + p;
                }
                try (InputStream in = VisionModerationClient.class.getResourceAsStream(p)) {
                    return in == null ? null : in.readAllBytes();
                }
            }
            List<Path> candidates = new ArrayList<>();
            Path path = Paths.get(p);
            candidates.add(path);
            if (!path.isAbsolute()) {
                Path cwd = Paths.get(System.getProperty("user.dir"));
                candidates.add(cwd.resolve(p));
                candidates.add(cwd.resolve("backend").resolve(p));
            }
            for (Path c : candidates) {
                if (Files.isRegularFile(c)) {
                    return Files.readAllBytes(c);
                }
            }
            log.warn("[vision] 配置的外部模型不存在：{}，回退使用内置模型", p);
        }
        try (InputStream in = VisionModerationClient.class.getResourceAsStream("/models/weapon-yolo11n.onnx")) {
            return in == null ? null : in.readAllBytes();
        }
    }

    private static float[] preprocess(BufferedImage src) {
        int w = src.getWidth();
        int h = src.getHeight();
        double scale = Math.min(INPUT_SIZE * 1.0 / w, INPUT_SIZE * 1.0 / h);
        int nw = Math.max(1, (int) Math.round(w * scale));
        int nh = Math.max(1, (int) Math.round(h * scale));
        int padX = (INPUT_SIZE - nw) / 2;
        int padY = (INPUT_SIZE - nh) / 2;

        BufferedImage canvas = new BufferedImage(INPUT_SIZE, INPUT_SIZE, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = canvas.createGraphics();
        try {
            g.setColor(new Color(PAD_COLOR, PAD_COLOR, PAD_COLOR));
            g.fillRect(0, 0, INPUT_SIZE, INPUT_SIZE);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(src, padX, padY, nw, nh, null);
        } finally {
            g.dispose();
        }

        int plane = INPUT_SIZE * INPUT_SIZE;
        float[] data = new float[3 * plane];
        int[] rgb = canvas.getRGB(0, 0, INPUT_SIZE, INPUT_SIZE, null, 0, INPUT_SIZE);
        for (int i = 0; i < plane; i++) {
            int pixel = rgb[i];
            data[i] = ((pixel >> 16) & 0xFF) / 255.0f;
            data[plane + i] = ((pixel >> 8) & 0xFF) / 255.0f;
            data[2 * plane + i] = (pixel & 0xFF) / 255.0f;
        }
        return data;
    }

    private static float[] readFloats(OnnxTensor out) {
        FloatBuffer fb = out.getFloatBuffer();
        float[] data = new float[fb.remaining()];
        fb.get(data);
        return data;
    }

    /**
     * 解析 YOLO 输出：[1, 4+类别数, N]（也可能为 [1, N, 4+类别数]），
     * 前 4 个通道为 cx,cy,w,h（模型输入像素坐标），后续通道为各类别置信度。
     */
    private List<Detection> parse(float[] data, long[] shape) {
        if (shape == null || shape.length < 3 || shape[1] <= 0 || shape[2] <= 0) {
            return List.of();
        }
        int d1 = (int) shape[1];
        int d2 = (int) shape[2];
        boolean channelFirst = d1 <= d2; // [1, C, N]
        int channels = channelFirst ? d1 : d2;
        int anchors = channelFirst ? d2 : d1;
        int classCount = Math.min(LABELS.length, channels - 4);
        if (classCount <= 0) {
            return List.of();
        }

        Map<Integer, List<Detection>> byClass = new LinkedHashMap<>();
        for (int i = 0; i < anchors; i++) {
            for (int c = 0; c < classCount; c++) {
                float score = channelFirst
                        ? data[(4 + c) * anchors + i]
                        : data[i * channels + 4 + c];
                if (score < confidence) {
                    continue;
                }
                float cx = channelFirst ? data[i] : data[i * channels];
                float cy = channelFirst ? data[anchors + i] : data[i * channels + 1];
                float bw = channelFirst ? data[2 * anchors + i] : data[i * channels + 2];
                float bh = channelFirst ? data[3 * anchors + i] : data[i * channels + 3];
                if (bw <= 0 || bh <= 0) {
                    continue;
                }
                byClass.computeIfAbsent(c, k -> new ArrayList<>())
                        .add(new Detection(LABELS[c], score, cx, cy, bw, bh));
            }
        }

        List<Detection> kept = new ArrayList<>();
        for (List<Detection> list : byClass.values()) {
            list.sort(Comparator.comparing(Detection::confidence).reversed());
            List<Detection> selected = new ArrayList<>();
            for (Detection d : list) {
                boolean overlap = false;
                for (Detection k : selected) {
                    if (iou(d, k) > NMS_IOU) {
                        overlap = true;
                        break;
                    }
                }
                if (!overlap) {
                    selected.add(d);
                }
                if (selected.size() >= 3) {
                    break;
                }
            }
            kept.addAll(selected);
        }
        kept.sort(Comparator.comparing(Detection::confidence).reversed());
        return kept.size() > 5 ? kept.subList(0, 5) : kept;
    }

    private static float iou(Detection a, Detection b) {
        float ax1 = a.x() - a.width() / 2, ay1 = a.y() - a.height() / 2;
        float ax2 = a.x() + a.width() / 2, ay2 = a.y() + a.height() / 2;
        float bx1 = b.x() - b.width() / 2, by1 = b.y() - b.height() / 2;
        float bx2 = b.x() + b.width() / 2, by2 = b.y() + b.height() / 2;
        float ix1 = Math.max(ax1, bx1), iy1 = Math.max(ay1, by1);
        float ix2 = Math.min(ax2, bx2), iy2 = Math.min(ay2, by2);
        float iw = Math.max(0, ix2 - ix1), ih = Math.max(0, iy2 - iy1);
        float inter = iw * ih;
        float union = a.width() * a.height() + b.width() * b.height() - inter;
        return union <= 0 ? 0 : inter / union;
    }
}
