package com.campus.trade.common;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;

/**
 * 宽松的 LocalDateTime 反序列化器。
 *
 * 背景：前端 el-date-picker 的 value-format 产出 "yyyy-MM-dd HH:mm:ss"（空格），
 * 但后端 VO 序列化 LocalDateTime 时 Jackson 默认输出 ISO "yyyy-MM-ddTHH:mm:ss"（带 T），
 * 该值回填到表单后若用户不改动就提交，会导致 @JsonFormat(pattern="yyyy-MM-dd HH:mm:ss")
 * 在 T 处解析失败（HTTP 400 / 前端"系统繁忙"）。此反序列化器同时兼容两类格式，
 * 从根上避免同一字段在不同环节格式不一致的问题。
 */
public class FlexibleLocalDateTimeDeserializer extends JsonDeserializer<LocalDateTime> {

    private static final List<DateTimeFormatter> FORMATTERS = List.of(
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"),
            DateTimeFormatter.ISO_LOCAL_DATE_TIME
    );

    @Override
    public LocalDateTime deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
        String raw = p.getValueAsString();
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String text = raw.trim();
        for (DateTimeFormatter f : FORMATTERS) {
            try {
                return LocalDateTime.parse(text, f);
            } catch (DateTimeParseException ignored) {
                // 尝试下一种格式
            }
        }
        // 兼容 "2026-12-17 13:00:00.000" 这类带毫秒的空格格式
        try {
            return LocalDateTime.parse(text.replace(' ', 'T'), DateTimeFormatter.ISO_LOCAL_DATE_TIME);
        } catch (DateTimeParseException ignored) {
            // 继续兜底
        }
        throw new IOException("无法解析日期时间: " + raw);
    }
}
