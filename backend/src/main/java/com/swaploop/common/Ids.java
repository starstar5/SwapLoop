package com.swaploop.common;

public final class Ids {
    private Ids() {}

    public static Long optional(String text) {
        return text == null ? null : parse(text);
    }

    public static long parse(String text) {
        Problem.require(text != null && text.matches("[1-9][0-9]{0,18}"));
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException e) {
            throw new Problem(400, "INVALID_ARGUMENT", "编号超出范围");
        }
    }
}
