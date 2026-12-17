package com.campus.trade.controller;

import com.campus.trade.common.Result;
import com.campus.trade.common.UserContext;
import com.campus.trade.dto.AuthDto;
import com.campus.trade.entity.User;
import com.campus.trade.service.AuthService;
import com.campus.trade.service.AiReviewService;
import com.campus.trade.vo.LoginVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/register")
    public Result<LoginVO> register(@Valid @RequestBody AuthDto.RegisterReq req) {
        return Result.ok(authService.register(req));
    }

    @PostMapping("/login")
    public Result<LoginVO> login(@Valid @RequestBody AuthDto.LoginReq req) {
        return Result.ok(authService.login(req));
    }

    @GetMapping("/me")
    public Result<User> me() {
        return Result.ok(authService.profile(UserContext.requireUid()));
    }

    @PutMapping("/profile")
    public Result<Void> updateProfile(@RequestBody AuthDto.ProfileReq req) {
        authService.updateProfile(UserContext.requireUid(), req.nickname(), req.avatarUrl());
        return Result.ok();
    }

    @PutMapping("/password")
    public Result<Void> changePassword(@Valid @RequestBody AuthDto.PasswordReq req) {
        authService.changePassword(UserContext.requireUid(), req);
        return Result.ok();
    }

    @PostMapping("/realname")
    public Result<java.util.Map<String, Object>> realname(@Valid @RequestBody AuthDto.RealnameReq req) {
        return Result.ok(AiReviewService.toVo(authService.applyRealname(UserContext.requireUid(), req)));
    }
}
