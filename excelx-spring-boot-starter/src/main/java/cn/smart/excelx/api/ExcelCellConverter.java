package cn.smart.excelx.api;

public interface ExcelCellConverter {

    boolean supports(Class<?> targetType);

    Object read(String value, Class<?> targetType, String dateFormat);

    String write(Object value, String dateFormat);
}
