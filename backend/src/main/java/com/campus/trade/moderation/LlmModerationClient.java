package com.campus.trade.moderation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 可选的大模型增强审核（OpenAI 兼容 /chat/completions 接口）。
 * 默认关闭：campus.ai.llm.enabled=false 时全部走本地规则与图像特征引擎；
 * 配置 base-url / api-key / model 后开启，大模型结论只用于“加严”，不会放宽本地规则。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LlmModerationClient {

    private final ObjectMapper objectMapper;

    @Value("${campus.ai.llm.enabled:false}")
    private boolean enabled;

    @Value("${campus.ai.llm.base-url:https://api.deepseek.com/v1}")
    private String baseUrl;

    @Value("${campus.ai.llm.api-key:}")
    private String apiKey;

    @Value("${campus.ai.llm.model:deepseek-chat}")
    private String model;

    @Value("${campus.ai.llm.timeout-seconds:12}")
    private int timeoutSeconds;

    public boolean available() {
        return enabled && apiKey != null && !apiKey.isBlank();
    }

    public String modelName() {
        return model;
    }

    public record LlmVerdict(int result, int riskScore, String summary, List<ModerationResult.Hit> hits) {}

    public Optional<LlmVerdict> review(String bizType, String content) {
        if (!available()) {
            return Optional.empty();
        }
        try {
            String system = """
                    你是校园闲置交易平台的内容安全审核员。请审核用户提交的%s，判断是否存在违规风险。
                    审核维度：违禁品（管制刀具、武器弹药、毒品药品、烟酒、活体动物、色情赌博、窃听器材）、
                    学业作弊与假证、账号与个人信息买卖、金融违法与刷单、假冒侵权、站外引流、夸大宣传、虚假身份。
                    只输出 JSON，不要输出解释，格式：
                    {"result":"pass|review|reject","riskScore":0-100,"summary":"一句话结论",
                     "reasons":[{"code":"LLM01","name":"风险名称","level":"HIGH|MID|LOW","detail":"依据"}]}
                    """.formatted("ITEM".equals(bizType) ? "二手物品标题、描述与标签" : "实名认证信息（姓名、学号、昵称）");
            Map<String, Object> body = Map.of(
                    "model", model,
                    "temperature", 0,
                    "messages", List.of(
                            Map.of("role", "system", "content", system),
                            Map.of("role", "user", "content", content)
                    )
            );
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl.replaceAll("/+$", "") + "/chat/completions"))
                    .timeout(Duration.ofSeconds(timeoutSeconds))
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
                    .build();
            HttpResponse<String> resp = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(5))
                    .build()
                    .send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() / 100 != 2) {
                log.warn("[ai] LLM 审核返回 HTTP {}，回退本地引擎", resp.statusCode());
                return Optional.empty();
            }
            JsonNode root = objectMapper.readTree(resp.body());
            String text = root.path("choices").path(0).path("message").path("content").asText("");
            text = text.replaceAll("^```[a-zA-Z]*\\s*", "").replaceAll("```\\s*$", "").trim();
            int start = text.indexOf('{');
            int end = text.lastIndexOf('}');
            if (start < 0 || end <= start) {
                return Optional.empty();
            }
            JsonNode json = objectMapper.readTree(text.substring(start, end + 1));
            String r = json.path("result").asText("pass").toLowerCase();
            int result = switch (r) {
                case "reject" -> ModerationResult.REJECT;
                case "review" -> ModerationResult.REVIEW;
                default -> ModerationResult.PASS;
            };
            List<ModerationResult.Hit> hits = new ArrayList<>();
            for (JsonNode n : json.path("reasons")) {
                String level = n.path("level").asText("MID").toUpperCase();
                if (!List.of("HIGH", "MID", "LOW").contains(level)) {
                    level = "MID";
                }
                hits.add(new ModerationResult.Hit(
                        n.path("code").asText("LLM"),
                        n.path("name").asText("大模型风险提示"),
                        level,
                        n.path("detail").asText("")));
            }
            return Optional.of(new LlmVerdict(
                    result, Math.max(0, Math.min(100, json.path("riskScore").asInt(0))),
                    json.path("summary").asText(""), hits));
        } catch (Exception e) {
            log.warn("[ai] LLM 审核调用失败，回退本地引擎：{}", e.getMessage());
            return Optional.empty();
        }
    }
}
