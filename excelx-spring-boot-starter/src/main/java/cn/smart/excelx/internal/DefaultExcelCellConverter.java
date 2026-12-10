package cn.smart.excelx.internal;

import cn.smart.excelx.api.ExcelCellConverter;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Date;
import java.util.UUID;

public class DefaultExcelCellConverter implements ExcelCellConverter {

    @Override
    public boolean supports(Class<?> targetType) {
        return targetType == String.class
                || targetType == Integer.class || targetType == Integer.TYPE
                || targetType == Long.class || targetType == Long.TYPE
                || targetType == Double.class || targetType == Double.TYPE
                || targetType == Float.class || targetType == Float.TYPE
                || targetType == Short.class || targetType == Short.TYPE
                || targetType == Byte.class || targetType == Byte.TYPE
                || targetType == BigDecimal.class || targetType == BigInteger.class
                || targetType == Boolean.class || targetType == Boolean.TYPE
                || targetType.isEnum()
                || targetType == Date.class
                || targetType == LocalDate.class
                || targetType == LocalDateTime.class
                || targetType == UUID.class;
    }

    @Override
    public Object read(String value, Class<?> targetType, String dateFormat) {
        if (targetType == String.class) {
            return value;
        }
        // 整数类型使用精确转换，遇到小数或超出范围时明确报错，不截断数据。
        if (targetType == Integer.class || targetType == Integer.TYPE) {
            return new BigDecimal(value).intValueExact();
        }
        if (targetType == Long.class || targetType == Long.TYPE) {
            return new BigDecimal(value).longValueExact();
        }
        if (targetType == Double.class || targetType == Double.TYPE) {
            double number = Double.parseDouble(value);
            if (!Double.isFinite(number)) {
                throw new IllegalArgumentException("数值超出范围");
            }
            return number;
        }
        if (targetType == Float.class || targetType == Float.TYPE) {
            float number = Float.parseFloat(value);
            if (!Float.isFinite(number)) {
                throw new IllegalArgumentException("数值超出范围");
            }
            return number;
        }
        if (targetType == Short.class || targetType == Short.TYPE) {
            return new BigDecimal(value).shortValueExact();
        }
        if (targetType == Byte.class || targetType == Byte.TYPE) {
            return new BigDecimal(value).byteValueExact();
        }
        if (targetType == BigDecimal.class) {
            return new BigDecimal(value);
        }
        if (targetType == BigInteger.class) {
            return new BigDecimal(value).toBigIntegerExact();
        }
        if (targetType == Boolean.class || targetType == Boolean.TYPE) {
            if ("true".equalsIgnoreCase(value) || "1".equals(value) || "是".equals(value)) {
                return Boolean.TRUE;
            }
            if ("false".equalsIgnoreCase(value) || "0".equals(value) || "否".equals(value)) {
                return Boolean.FALSE;
            }
            throw new IllegalArgumentException("布尔值应为 true/false、1/0 或 是/否");
        }
        if (targetType.isEnum()) {
            for (Object constant : targetType.getEnumConstants()) {
                if (((Enum<?>) constant).name().equals(value)) {
                    return constant;
                }
            }
            throw new IllegalArgumentException("枚举值不存在");
        }
        if (targetType == Date.class) {
            return parseDate(value, dateFormat);
        }
        if (targetType == LocalDate.class) {
            String pattern = isEmpty(dateFormat) ? "yyyy-MM-dd" : dateFormat;
            return LocalDate.parse(value, DateTimeFormatter.ofPattern(pattern));
        }
        if (targetType == LocalDateTime.class) {
            String pattern = isEmpty(dateFormat) ? "yyyy-MM-dd HH:mm:ss" : dateFormat;
            return LocalDateTime.parse(value, DateTimeFormatter.ofPattern(pattern));
        }
        if (targetType == UUID.class) {
            return UUID.fromString(value);
        }
        throw new IllegalArgumentException("不支持的 Excel 字段类型: " + targetType.getName());
    }

    @Override
    public String write(Object value, String dateFormat) {
        if (value == null) {
            return "";
        }
        if (value instanceof Date) {
            String pattern = isEmpty(dateFormat) ? "yyyy-MM-dd HH:mm:ss" : dateFormat;
            return new SimpleDateFormat(pattern).format((Date) value);
        }
        if (value instanceof LocalDate) {
            String pattern = isEmpty(dateFormat) ? "yyyy-MM-dd" : dateFormat;
            return ((LocalDate) value).format(DateTimeFormatter.ofPattern(pattern));
        }
        if (value instanceof LocalDateTime) {
            String pattern = isEmpty(dateFormat) ? "yyyy-MM-dd HH:mm:ss" : dateFormat;
            return ((LocalDateTime) value).format(DateTimeFormatter.ofPattern(pattern));
        }
        if (value instanceof Enum<?>) {
            return ((Enum<?>) value).name();
        }
        return String.valueOf(value);
    }

    private Date parseDate(String value, String dateFormat) {
        String pattern = isEmpty(dateFormat) ? "yyyy-MM-dd HH:mm:ss" : dateFormat;
        SimpleDateFormat formatter = new SimpleDateFormat(pattern);
        // 禁止宽松纠正日期，并要求整个单元格内容都符合指定格式。
        formatter.setLenient(false);
        ParsePosition position = new ParsePosition(0);
        Date date = formatter.parse(value, position);
        if (date == null || position.getIndex() != value.length()) {
            throw new IllegalArgumentException("日期格式不正确，应符合 " + pattern);
        }
        return date;
    }

    private boolean isEmpty(String value) {
        return value == null || value.trim().isEmpty();
    }
}
