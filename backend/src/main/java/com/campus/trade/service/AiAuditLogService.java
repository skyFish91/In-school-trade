package com.campus.trade.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campus.trade.common.PageResult;
import com.campus.trade.entity.AiAudit;
import com.campus.trade.entity.User;
import com.campus.trade.mapper.AiAuditMapper;
import com.campus.trade.mapper.UserMapper;
import com.campus.trade.moderation.ModerationResult;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * AI 审核流水：写入使用独立事务（REQUIRES_NEW），即使业务侧因驳回回滚，审核记录仍保留可追溯。
 */
@Service
@RequiredArgsConstructor
public class AiAuditLogService {

    private final AiAuditMapper aiAuditMapper;
    private final UserMapper userMapper;
    private final ObjectMapper objectMapper;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void log(String bizType, Long bizId, Long targetUserId, ModerationResult r) {
        AiAudit a = new AiAudit();
        a.setBizType(bizType);
        a.setBizId(bizId);
        a.setTargetUserId(targetUserId);
        a.setResult(r.getResult());
        a.setRiskScore(r.getRiskScore());
        a.setRiskLevel(r.getRiskLevel());
        a.setEngine(r.getEngine());
        a.setSummary(r.getSummary());
        a.setSnapshot(r.getSnapshot());
        a.setCostMs((int) r.getCostMs());
        a.setCreatedAt(LocalDateTime.now());
        try {
            a.setHitRules(objectMapper.writeValueAsString(r.getHits()));
        } catch (Exception e) {
            a.setHitRules("[]");
        }
        aiAuditMapper.insert(a);
    }

    public PageResult<Map<String, Object>> page(String bizType, Integer result, long page, long size) {
        LambdaQueryWrapper<AiAudit> qw = Wrappers.<AiAudit>lambdaQuery()
                .eq(bizType != null && !bizType.isBlank(), AiAudit::getBizType, bizType)
                .eq(result != null, AiAudit::getResult, result)
                .orderByDesc(AiAudit::getAuditId);
        Page<AiAudit> p = aiAuditMapper.selectPage(new Page<>(page, size), qw);
        List<Map<String, Object>> list = new ArrayList<>();
        for (AiAudit a : p.getRecords()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("auditId", a.getAuditId());
            m.put("bizType", a.getBizType());
            m.put("bizId", a.getBizId());
            m.put("targetUserId", a.getTargetUserId());
            User u = a.getTargetUserId() == null ? null : userMapper.selectById(a.getTargetUserId());
            m.put("nickname", u == null ? "-" : u.getNickname());
            m.put("result", a.getResult());
            m.put("riskScore", a.getRiskScore());
            m.put("riskLevel", a.getRiskLevel());
            m.put("engine", a.getEngine());
            m.put("summary", a.getSummary());
            m.put("snapshot", a.getSnapshot());
            m.put("costMs", a.getCostMs());
            m.put("createdAt", a.getCreatedAt());
            try {
                m.put("hits", objectMapper.readValue(
                        a.getHitRules() == null ? "[]" : a.getHitRules(),
                        new TypeReference<List<Map<String, Object>>>() {}));
            } catch (Exception e) {
                m.put("hits", List.of());
            }
            list.add(m);
        }
        return new PageResult<>(list, p.getTotal(), page, size);
    }

    public Map<String, Object> stats() {
        long total = aiAuditMapper.selectCount(null);
        long itemTotal = aiAuditMapper.selectCount(Wrappers.<AiAudit>lambdaQuery().eq(AiAudit::getBizType, "ITEM"));
        long realnameTotal = aiAuditMapper.selectCount(Wrappers.<AiAudit>lambdaQuery().eq(AiAudit::getBizType, "REALNAME"));
        long passed = aiAuditMapper.selectCount(Wrappers.<AiAudit>lambdaQuery().eq(AiAudit::getResult, ModerationResult.PASS));
        long rejected = aiAuditMapper.selectCount(Wrappers.<AiAudit>lambdaQuery().eq(AiAudit::getResult, ModerationResult.REJECT));
        long review = aiAuditMapper.selectCount(Wrappers.<AiAudit>lambdaQuery().eq(AiAudit::getResult, ModerationResult.REVIEW));

        List<AiAudit> all = aiAuditMapper.selectList(Wrappers.<AiAudit>lambdaQuery()
                .select(AiAudit::getCostMs, AiAudit::getCreatedAt));
        double avgCost = all.stream().filter(x -> x.getCostMs() != null)
                .mapToInt(AiAudit::getCostMs).average().orElse(0);
        long today = all.stream().filter(x -> x.getCreatedAt() != null
                && x.getCreatedAt().toLocalDate().equals(java.time.LocalDate.now())).count();

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("total", total);
        m.put("itemTotal", itemTotal);
        m.put("realnameTotal", realnameTotal);
        m.put("passed", passed);
        m.put("rejected", rejected);
        m.put("review", review);
        m.put("today", today);
        m.put("avgCostMs", Math.round(avgCost * 10) / 10.0);
        m.put("autoPassRate", total == 0 ? 0 : Math.round(passed * 1000.0 / total) / 10.0);
        m.put("interceptRate", total == 0 ? 0 : Math.round(rejected * 1000.0 / total) / 10.0);
        return m;
    }
}
