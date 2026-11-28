package com.petmate.common;

/**
 * 统一响应封装（9.1：REST + JSON，code/message/data/detail；
 * 第三方失败返回业务码 THIRD_PARTY_DEGRADED，客户端触发静态兜底）。
 */
public final class Api {

    private Api() {
    }

    public record Resp<T>(int code, String message, T data, String detail) {
        public static <T> Resp<T> ok(T data) {
            return new Resp<>(0, "ok", data, null);
        }

        public static <T> Resp<T> ok(T data, String detail) {
            return new Resp<>(0, "ok", data, detail);
        }

        public static <T> Resp<T> err(int code, String message) {
            return new Resp<>(code, message, null, null);
        }

        public static <T> Resp<T> degraded(String message) {
            return new Resp<>(5101, "THIRD_PARTY_DEGRADED", null, message);
        }
    }
}
