package com.campus.trade.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public class AuthDto {

    public record RegisterReq(
            @NotBlank(message = "学号不能为空")
            @Pattern(regexp = "\\d{8,12}", message = "学号须为 8-12 位数字")
            String studentNo,

            @NotBlank(message = "昵称不能为空")
            @Size(max = 32, message = "昵称最长 32 字")
            String nickname,

            @NotBlank(message = "手机号不能为空")
            @Pattern(regexp = "1\\d{10}", message = "手机号格式不正确")
            String phone,

            @NotBlank(message = "密码不能为空")
            @Size(min = 6, max = 32, message = "密码长度 6-32 位")
            String password,

            /** 1 买家 2 卖家，不传默认买家 */
            Integer role
    ) {}

    public record LoginReq(
            @NotBlank(message = "账号不能为空") String account,
            @NotBlank(message = "密码不能为空") String password
    ) {}

    public record RealnameReq(
            @NotBlank(message = "真实姓名不能为空") String realName,
            @NotBlank(message = "学号不能为空") String studentNo,
            @NotBlank(message = "证件照不能为空") String cardImageUrl
    ) {}

    public record PasswordReq(
            @NotBlank(message = "原密码不能为空") String oldPassword,
            @NotBlank(message = "新密码不能为空")
            @Size(min = 6, max = 32, message = "密码长度 6-32 位") String newPassword
    ) {}

    public record ProfileReq(String nickname, String avatarUrl) {}
}
