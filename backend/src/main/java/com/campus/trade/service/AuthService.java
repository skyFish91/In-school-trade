package com.campus.trade.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.campus.trade.common.BizException;
import com.campus.trade.common.StudentLifecycle;
import com.campus.trade.dto.AuthDto;
import com.campus.trade.entity.RealnameAuth;
import com.campus.trade.entity.User;
import com.campus.trade.mapper.RealnameAuthMapper;
import com.campus.trade.mapper.UserMapper;
import com.campus.trade.moderation.ModerationResult;
import com.campus.trade.security.JwtUtil;
import com.campus.trade.vo.LoginVO;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserMapper userMapper;
    private final RealnameAuthMapper realnameAuthMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final AiReviewService aiReviewService;
    private final StudentLifecycle studentLifecycle;

    @Transactional
    public LoginVO register(AuthDto.RegisterReq req) {
        Long sameNo = userMapper.selectCount(
                Wrappers.<User>lambdaQuery().eq(User::getStudentNo, req.studentNo()));
        if (sameNo > 0) {
            throw new BizException("该学号已注册");
        }
        Long samePhone = userMapper.selectCount(
                Wrappers.<User>lambdaQuery().eq(User::getPhone, req.phone()));
        if (samePhone > 0) {
            throw new BizException("该手机号已注册");
        }

        boolean withRealname = req.realName() != null && !req.realName().isBlank();
        if (withRealname && (req.cardImageUrl() == null || req.cardImageUrl().isBlank())) {
            throw BizException.param("请上传证件照完成实名认证");
        }

        User u = new User();
        u.setStudentNo(req.studentNo());
        u.setNickname(req.nickname());
        u.setPhone(req.phone());
        u.setPasswordHash(passwordEncoder.encode(req.password()));
        // 平台不区分买卖身份：每个账号都可买可卖，管理员只能由后台开通
        u.setRole(1);
        u.setCreditScore(100);
        u.setCreditLevel(CreditService.levelOf(100));
        u.setAuthStatus(0);
        u.setStatus(0);
        userMapper.insert(u);

        if (withRealname) {
            // 注册即实名：写入认证申请 → AI 审核 → 通过直接实名 / 疑点转人工 / 驳回则整体回滚并拦截注册
            RealnameAuth a = new RealnameAuth();
            a.setUserId(u.getUserId());
            a.setStudentNo(req.studentNo());
            a.setRealName(req.realName().trim());
            a.setCardImageUrl(req.cardImageUrl());
            a.setStatus(0);
            realnameAuthMapper.insert(a);

            u.setAuthStatus(1);
            userMapper.updateById(u);
            ModerationResult r = aiReviewService.auditRealname(u, a, true);
            if (r.isReject()) {
                throw new BizException(42201, "实名认证未通过：" + AiReviewService.describe(r) + "。请核对信息后重新注册");
            }
        }

        return buildLogin(u);
    }

    public LoginVO login(AuthDto.LoginReq req) {
        // 管理员演示账号可用 "admin" 登录，实际存储学号为 10000000
        String account = "admin".equalsIgnoreCase(req.account().trim()) ? "10000000" : req.account().trim();
        User u = userMapper.selectOne(
                Wrappers.<User>lambdaQuery()
                        .eq(User::getStudentNo, account)
                        .or()
                        .eq(User::getPhone, account)
                        .last("limit 1"));
        if (u == null || !passwordEncoder.matches(req.password(), u.getPasswordHash())) {
            throw new BizException(40102, "账号或密码错误");
        }
        if (u.getStatus() != null && u.getStatus() == 1) {
            throw new BizException(40302, "账号已被封禁，请联系管理员");
        }
        if (u.getStatus() != null && u.getStatus() == 2) {
            throw new BizException(40303, "账号已注销");
        }
        return buildLogin(u);
    }

    private LoginVO buildLogin(User u) {
        LoginVO vo = new LoginVO();
        vo.setToken(jwtUtil.create(u.getUserId(), u.getRole()));
        vo.setUserId(u.getUserId());
        vo.setNickname(u.getNickname());
        vo.setStudentNo(u.getStudentNo());
        vo.setRole(u.getRole());
        vo.setAvatarUrl(u.getAvatarUrl());
        vo.setAuthStatus(u.getAuthStatus());
        vo.setCreditScore(u.getCreditScore());
        vo.setGraduated(studentLifecycle.isGraduated(u));
        return vo;
    }

    public User profile(Long userId) {
        User u = userMapper.selectById(userId);
        if (u == null) {
            throw BizException.notFound("用户不存在");
        }
        u.setPasswordHash(null);
        u.setGraduated(studentLifecycle.isGraduated(u));
        return u;
    }

    public void updateProfile(Long userId, String nickname, String avatarUrl) {
        User u = userMapper.selectById(userId);
        if (u == null) {
            throw BizException.notFound("用户不存在");
        }
        if (nickname != null && !nickname.isBlank()) {
            u.setNickname(nickname.trim());
        }
        if (avatarUrl != null) {
            u.setAvatarUrl(avatarUrl);
        }
        u.setUpdatedAt(LocalDateTime.now());
        userMapper.updateById(u);
    }

    @Transactional
    public void changePassword(Long userId, AuthDto.PasswordReq req) {
        User u = userMapper.selectById(userId);
        if (u == null) {
            throw BizException.notFound("用户不存在");
        }
        if (!passwordEncoder.matches(req.oldPassword(), u.getPasswordHash())) {
            throw new BizException("原密码不正确");
        }
        u.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        u.setUpdatedAt(LocalDateTime.now());
        userMapper.updateById(u);
    }

    @Transactional
    public ModerationResult applyRealname(Long userId, AuthDto.RealnameReq req) {
        User u = userMapper.selectById(userId);
        if (u == null) {
            throw BizException.notFound("用户不存在");
        }
        if (u.getAuthStatus() != null && u.getAuthStatus() == 2) {
            throw new BizException("已完成实名认证，无需重复提交");
        }
        if (u.getAuthStatus() != null && u.getAuthStatus() == 1) {
            throw new BizException("认证申请审核中，请耐心等待");
        }

        RealnameAuth other = realnameAuthMapper.selectOne(Wrappers.<RealnameAuth>lambdaQuery()
                .eq(RealnameAuth::getStudentNo, req.studentNo())
                .ne(RealnameAuth::getUserId, userId)
                .last("limit 1"));
        if (other != null) {
            throw new BizException("该学号已被其他账号实名认证");
        }

        RealnameAuth target;
        RealnameAuth exist = realnameAuthMapper.selectOne(
                Wrappers.<RealnameAuth>lambdaQuery().eq(RealnameAuth::getUserId, userId).last("limit 1"));
        if (exist != null) {
            exist.setStudentNo(req.studentNo());
            exist.setRealName(req.realName());
            exist.setCardImageUrl(req.cardImageUrl());
            exist.setStatus(0);
            exist.setRejectReason(null);
            realnameAuthMapper.updateById(exist);
            target = exist;
        } else {
            RealnameAuth a = new RealnameAuth();
            a.setUserId(userId);
            a.setStudentNo(req.studentNo());
            a.setRealName(req.realName());
            a.setCardImageUrl(req.cardImageUrl());
            a.setStatus(0);
            realnameAuthMapper.insert(a);
            target = a;
        }

        u.setAuthStatus(1);
        u.setUpdatedAt(LocalDateTime.now());
        userMapper.updateById(u);

        // 提交即走 AI 实名审核：通过当场生效，疑点转人工复核，明确驳回则标记未通过并给出原因
        return aiReviewService.auditRealname(u, target, false);
    }
}
