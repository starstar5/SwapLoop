package com.swaploop.common;

public class Problem extends RuntimeException {
    final int status;
    final String code;

    public Problem(int status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public static void require(boolean valid) {
        if (!valid) throw new Problem(400, "INVALID_ARGUMENT", "请检查请求参数");
    }
}
