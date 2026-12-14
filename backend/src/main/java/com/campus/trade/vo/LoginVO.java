package com.campus.trade.vo;

import lombok.Data;

@Data
public class LoginVO {
    private String token;
    private Long userId;
    private String nickname;
    private String studentNo;
    private Integer role;
    private String avatarUrl;
    private Integer authStatus;
    private Integer creditScore;
}
