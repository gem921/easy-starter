package cn.smart.core.exception;

public class BizException extends RuntimeException{
    public int getCode() {
        return code;
    }

    public void setCode(int code) {
        this.code = code;
    }

    private int code;
    public BizException(int code,String message){
        super(message);
        this.code = code;
    }
    public static void throwBizException(int code,String message){
        throw new BizException(code,message);
    }

}
