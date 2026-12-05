package org.myweb.flowmat.crm.global;

/** The envelope every answer comes in, the same as FlowMat's: {@code {success, data, message}}. */
public record ApiResponse<T>(boolean success, T data, String message) {

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(true, data, null);
    }

    public static <T> ApiResponse<T> error(String message) {
        return new ApiResponse<>(false, null, message);
    }
}
