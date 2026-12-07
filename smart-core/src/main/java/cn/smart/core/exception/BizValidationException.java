package cn.smart.core.exception;

/**
 * 表示由业务校验生成、可直接展示给调用方的提示。
 */
public class BizValidationException extends IllegalArgumentException {

    public BizValidationException(String message) {
        super(message);
    }

    public BizValidationException(String message, Throwable cause) {
        super(message, cause);
    }
}
