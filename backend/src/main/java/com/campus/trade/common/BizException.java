package com.campus.trade.common;

import lombok.Getter;

/**
 * 业务异常。错误码约定：
 * 40001 参数错误   40101 未登录/凭证失效   40301 无权限
 * 40401 资源不存在 30001~ 业务规则冲突
 */
@Getter
public class BizException extends RuntimeException {

    private final int code;

    public BizException(String message) {
        this(30001, message);
    }

    public BizException(int code, String message) {
        super(message);
        this.code = code;
    }

    // 常用快捷方法
    public static BizException param(String msg) {
        return new BizException(40001, msg);
    }

    public static BizException forbidden(String msg) {
        return new BizException(40301, msg);
    }

    public static BizException notFound(String msg) {
        return new BizException(40401, msg);
    }
}
