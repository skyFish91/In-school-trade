package com.campus.trade.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campus.trade.common.BizException;
import com.campus.trade.common.PageResult;
import com.campus.trade.entity.User;
import com.campus.trade.entity.WalletRecord;
import com.campus.trade.mapper.UserMapper;
import com.campus.trade.mapper.WalletRecordMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 钱包服务：用户余额、模拟在线充值、余额支付/退还/入账，每次变动都写流水。
 * 余额变动使用条件原子 SQL（UPDATE ... WHERE balance >= ?），避免并发超扣。
 */
@Service
@RequiredArgsConstructor
public class WalletService {

    private static final BigDecimal MAX_RECHARGE = new BigDecimal("50000");
    private static final BigDecimal MIN_RECHARGE = new BigDecimal("0.01");

    private final UserMapper userMapper;
    private final WalletRecordMapper walletRecordMapper;

    public BigDecimal balance(Long userId) {
        User u = userMapper.selectById(userId);
        if (u == null) {
            throw BizException.notFound("用户不存在");
        }
        return u.getBalance() == null ? BigDecimal.ZERO : u.getBalance();
    }

    /** 钱包概览：余额 + 累计充值/支出等简要信息 */
    public Map<String, Object> overview(Long userId) {
        BigDecimal bal = balance(userId);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("balance", bal);
        return m;
    }

    public PageResult<WalletRecord> records(Long userId, long page, long size) {
        page = Math.max(1, page);
        size = Math.min(Math.max(1, size), 100);
        Page<WalletRecord> p = walletRecordMapper.selectPage(new Page<>(page, size),
                Wrappers.<WalletRecord>lambdaQuery()
                        .eq(WalletRecord::getUserId, userId)
                        .orderByDesc(WalletRecord::getRecordId));
        return new PageResult<>(p.getRecords(), p.getTotal(), page, size);
    }

    /**
     * 在线充值（课程设计无真实第三方支付通道，模拟支付成功即时到账并记流水）。
     */
    @Transactional
    public Map<String, Object> recharge(Long userId, BigDecimal amount) {
        if (amount == null) {
            throw BizException.param("请输入充值金额");
        }
        amount = amount.setScale(2, RoundingMode.HALF_UP);
        if (amount.compareTo(MIN_RECHARGE) < 0) {
            throw BizException.param("单笔充值金额不能少于 0.01 元");
        }
        if (amount.compareTo(MAX_RECHARGE) > 0) {
            throw BizException.param("单笔充值金额不能超过 50000 元");
        }
        if (userMapper.credit(userId, amount) <= 0) {
            throw BizException.notFound("用户不存在");
        }
        BigDecimal after = balance(userId);
        writeRecord(userId, "RECHARGE", amount, after, null, "在线充值（模拟支付）");
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("balance", after);
        m.put("amount", amount);
        return m;
    }

    /**
     * 余额支付：原子扣减，余额不足抛业务异常（事务回滚）。
     */
    @Transactional
    public BigDecimal pay(Long userId, BigDecimal amount, Long bizId, String remark) {
        if (amount == null || amount.signum() <= 0) {
            return balance(userId);
        }
        amount = amount.setScale(2, RoundingMode.HALF_UP);
        int rows = userMapper.deduct(userId, amount);
        if (rows <= 0) {
            BigDecimal bal = balance(userId);
            throw new BizException("余额不足：本次需在线支付 ¥" + amount.toPlainString()
                    + "，当前余额 ¥" + bal.toPlainString() + "，请先到「我的钱包」充值");
        }
        BigDecimal after = balance(userId);
        writeRecord(userId, "RENT_PAY", amount.negate(), after, bizId, remark);
        return after;
    }

    /**
     * 余额入账（预付款退回 / 押金退回 / 租金收入 / 逾期费收入）。
     */
    @Transactional
    public void credit(Long userId, BigDecimal amount, String type, Long bizId, String remark) {
        if (amount == null || amount.signum() <= 0) {
            return;
        }
        amount = amount.setScale(2, RoundingMode.HALF_UP);
        userMapper.credit(userId, amount);
        BigDecimal after = balance(userId);
        writeRecord(userId, type, amount, after, bizId, remark);
    }

    private void writeRecord(Long userId, String type, BigDecimal amount, BigDecimal after,
                             Long bizId, String remark) {
        WalletRecord r = new WalletRecord();
        r.setUserId(userId);
        r.setType(type);
        r.setAmount(amount);
        r.setBalanceAfter(after);
        r.setBizId(bizId);
        r.setRemark(remark);
        r.setCreatedAt(LocalDateTime.now());
        walletRecordMapper.insert(r);
    }
}
