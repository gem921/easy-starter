package cn.smart.excelx.api;

import cn.smart.excelx.annotation.ExcelColumn;
import cn.smart.excelx.internal.DefaultExcelCellConverter;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFCell;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import javax.validation.ConstraintViolation;
import javax.validation.Validator;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

public class ExcelXService {

    private static final String DEFAULT_SHEET_NAME = "Sheet1";

    private final Validator validator;
    private final List<ExcelCellConverter> converters;
    private final ExcelCellConverter defaultConverter = new DefaultExcelCellConverter();

    public ExcelXService(Validator validator, List<ExcelCellConverter> converters) {
        this.validator = validator;
        this.converters = converters == null
                ? Collections.<ExcelCellConverter>emptyList()
                : new ArrayList<ExcelCellConverter>(converters);
    }

    public <T> ExcelImportReport<T> read(InputStream input, Class<T> type) throws IOException {
        return read(input, type, null);
    }

    public <T> ExcelImportReport<T> read(InputStream input, Class<T> type, String sheetName) throws IOException {
        final List<T> rows = new ArrayList<T>();
        final List<ExcelRowError> errors = new ArrayList<ExcelRowError>();
        parse(input, type, sheetName, new RowHandler<T>() {
            @Override
            public void accept(T row, List<ExcelRowError> rowErrors) {
                errors.addAll(rowErrors);
                if (rowErrors.isEmpty()) {
                    rows.add(row);
                }
            }
        });
        return new ExcelImportReport<>(rows, errors);
    }

    public <T> List<ExcelRowError> readInBatches(InputStream input, Class<T> type, int batchSize,
                                                  Consumer<List<T>> batchConsumer) throws IOException {
        return readInBatches(input, type, null, batchSize, batchConsumer);
    }

    public <T> List<ExcelRowError> readInBatches(InputStream input, Class<T> type, String sheetName,
                                                  int batchSize, Consumer<List<T>> batchConsumer) throws IOException {
        if (batchSize < 1) {
            throw new IllegalArgumentException("批次大小必须大于 0");
        }
        if (batchConsumer == null) {
            throw new IllegalArgumentException("批次处理器不能为空");
        }
        final List<T> batch = new ArrayList<>(Math.min(batchSize, 1024));
        final List<ExcelRowError> errors = new ArrayList<ExcelRowError>();
        parse(input, type, sheetName, new RowHandler<T>() {
            @Override
            public void accept(T row, List<ExcelRowError> rowErrors) {
                errors.addAll(rowErrors);
                // 错误继续汇总返回，只有当前行没有错误时才交给批次回调。
                if (rowErrors.isEmpty()) {
                    batch.add(row);
                    if (batch.size() == batchSize) {
                        flush(batch, batchConsumer);
                    }
                }
            }
        });
        if (!batch.isEmpty()) {
            flush(batch, batchConsumer);
        }
        return errors;
    }

    public <T> void writeTo(List<T> rows, Class<T> type, String sheetName, OutputStream output)
            throws IOException {
        List<ColumnMapping> columns = getColumns(type);
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet(normalizeSheetName(sheetName));
            Map<String, CellStyle> dateStyles = new HashMap<>();
            writeHeader(workbook, sheet, columns);
            int rowIndex = 1;
            for (T value : rows) {
                Objects.requireNonNull(value, "Excel 导出数据行不能为空");
                Row row = sheet.createRow(rowIndex++);
                for (ColumnMapping column : columns) {
                    Cell cell = row.createCell(column.index);
                    try {
                        Object fieldValue = column.field.get(value);
                        writeCell(cell, fieldValue, column, dateStyles);
                    } catch (IllegalAccessException ex) {
                        throw new IllegalStateException("无法读取 Excel 字段: " + column.field.getName(), ex);
                    }
                }
            }
            workbook.write(output);
        }
    }

    public <T> void writeTemplateTo(Class<T> type, String sheetName, OutputStream output)
            throws IOException {
        writeTo(Collections.emptyList(), type, sheetName, output);
    }

    private <T> void parse(InputStream input, Class<T> type, String sheetName, RowHandler<T> handler)
            throws IOException {
        List<ColumnMapping> columns = getColumns(type);
        try (Workbook workbook = openWorkbook(input)) {
            if (!(workbook instanceof XSSFWorkbook) || ((XSSFWorkbook) workbook).isMacroEnabled()) {
                throw new IOException("仅支持 .xlsx 文件");
            }
            if (workbook.getNumberOfSheets() == 0) {
                throw new IOException("Excel 中没有工作表");
            }
            Sheet sheet = sheetName == null || sheetName.trim().isEmpty()
                    ? workbook.getSheetAt(0)
                    : workbook.getSheet(sheetName);
            if (sheet == null) {
                throw new IllegalArgumentException("Excel 中不存在工作表: " + sheetName);
            }
            Row header = sheet.getRow(0);
            if (header == null) {
                throw new IllegalArgumentException("Excel 第一行必须是标题行");
            }
            DataFormatter formatter = new DataFormatter(Locale.ROOT);
            formatter.setUseCachedValuesForFormulaCells(true);
            // 根据标题文本定位列，允许 Excel 列顺序与 Java 字段顺序不同。
            Map<String, Integer> headerIndexes = readHeaderIndexes(header, formatter, columns);
            Constructor<T> constructor = getConstructor(type);
            for (int rowIndex = 1; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
                Row row = sheet.getRow(rowIndex);
                if (isEmptyRow(row, headerIndexes, formatter)) {
                    continue;
                }
                T value = newInstance(constructor);
                List<ExcelRowError> rowErrors = new ArrayList<ExcelRowError>();
                Map<String, String> fieldValues = new HashMap<String, String>();
                // 单元格错误逐项收集，继续处理本行其余列，便于一次返回完整错误信息。
                for (ColumnMapping column : columns) {
                    Integer columnIndex = headerIndexes.get(normalizeHeader(column.name));
                    if (columnIndex == null) {
                        continue;
                    }
                    Cell cell = row.getCell(columnIndex, Row.MissingCellPolicy.RETURN_BLANK_AS_NULL);
                    String cellValue = formatter.formatCellValue(cell).trim();
                    fieldValues.put(column.field.getName(), cellValue);
                    if (cell != null && effectiveType(cell) == CellType.ERROR) {
                        rowErrors.add(new ExcelRowError(rowIndex + 1, column.name, "单元格包含错误值", cellValue));
                        continue;
                    }
                    if (cellValue.trim().isEmpty()) {
                        if (column.required) {
                            rowErrors.add(new ExcelRowError(rowIndex + 1, column.name,
                                    "必填项不能为空", cellValue));
                        }
                        continue;
                    }
                    try {
                        Object converted = convertReadValue(cell, cellValue, column);
                        column.field.set(value, converted);
                    } catch (IllegalAccessException ex) {
                        throw new IllegalStateException("无法写入 Excel 字段: " + column.field.getName(), ex);
                    } catch (RuntimeException ex) {
                        rowErrors.add(new ExcelRowError(rowIndex + 1, column.name,
                                safeMessage(ex), cellValue));
                    }
                }
                if (validator != null) {
                    for (ConstraintViolation<T> violation : validator.validate(value)) {
                        String property = violation.getPropertyPath().toString();
                        String columnName = findColumnName(columns, property);
                        boolean alreadyReported = false;
                        for (ExcelRowError rowError : rowErrors) {
                            if (columnName.equals(rowError.getColumnName())) {
                                alreadyReported = true;
                                break;
                            }
                        }
                        if (!alreadyReported) {
                            // 同一列已有转换错误时，不重复追加 Bean Validation 错误。
                            rowErrors.add(new ExcelRowError(rowIndex + 1, columnName,
                                    violation.getMessage(), fieldValues.get(property)));
                        }
                    }
                }
                handler.accept(value, rowErrors);
            }
        }
    }

    private Workbook openWorkbook(InputStream input) throws IOException {
        Objects.requireNonNull(input, "Excel 输入流不能为空");
        try {
            return WorkbookFactory.create(input);
        } catch (RuntimeException ex) {
            throw new IOException("无法打开 Excel 文件", ex);
        }
    }

    private Map<String, Integer> readHeaderIndexes(Row header, DataFormatter formatter,
                                                    List<ColumnMapping> columns) {
        Map<String, ColumnMapping> expectedColumns = new HashMap<>();
        for (ColumnMapping column : columns) {
            expectedColumns.put(normalizeHeader(column.name), column);
        }
        Map<String, Integer> result = new HashMap<>();
        for (Cell cell : header) {
            String name = normalizeHeader(formatter.formatCellValue(cell));
            if (expectedColumns.containsKey(name) && result.putIfAbsent(name, cell.getColumnIndex()) != null) {
                throw new IllegalArgumentException("Excel 表头重复: " + expectedColumns.get(name).name);
            }
        }
        for (ColumnMapping column : columns) {
            if (column.required && !result.containsKey(normalizeHeader(column.name))) {
                throw new IllegalArgumentException("Excel 缺少必填列: " + column.name);
            }
        }
        if (result.isEmpty()) {
            throw new IllegalArgumentException("Excel 没有与导入类型匹配的表头");
        }
        return result;
    }

    private Object convertReadValue(Cell cell, String value, ColumnMapping column) {
        Class<?> type = column.field.getType();
        ExcelCellConverter converter = findConverter(type);
        if (converter == defaultConverter && cell != null && effectiveType(cell) == CellType.NUMERIC) {
            if (isDateType(type) && DateUtil.isCellDateFormatted(cell)) {
                if (type == Date.class) {
                    return cell.getDateCellValue();
                }
                LocalDateTime dateTime = cell.getLocalDateTimeCellValue();
                return type == LocalDate.class ? dateTime.toLocalDate() : dateTime;
            }
            if (isNumericType(type)) {
                // 读取原始数值文本，避免先转成 double 后丢失大整数精度。
                value = ((XSSFCell) cell).getRawValue();
            }
        }
        return converter.read(value, type, column.dateFormat);
    }

    private void writeCell(Cell cell, Object value, ColumnMapping column, Map<String, CellStyle> dateStyles) {
        if (value == null) {
            return;
        }
        ExcelCellConverter converter = findConverter(column.field.getType());
        if (converter != defaultConverter) {
            cell.setCellValue(converter.write(value, column.dateFormat));
            return;
        }
        if (value instanceof Date) {
            cell.setCellValue((Date) value);
            setDateStyle(cell, column.dateFormat, dateStyles);
            return;
        }
        if (value instanceof LocalDate) {
            cell.setCellValue((LocalDate) value);
            setDateStyle(cell, column.dateFormat.isEmpty() ? "yyyy-MM-dd" : column.dateFormat, dateStyles);
            return;
        }
        if (value instanceof LocalDateTime) {
            cell.setCellValue((LocalDateTime) value);
            setDateStyle(cell, column.dateFormat, dateStyles);
            return;
        }
        if (value instanceof Number) {
            if (value instanceof BigDecimal || value instanceof BigInteger
                    || value instanceof Long && value.toString().replace("-", "").length() > 15) {
                // 保留超出 Excel 数字精度的值以及小数的原始位数。
                cell.setCellValue(value.toString());
            } else {
                double numericValue = ((Number) value).doubleValue();
                if (!Double.isFinite(numericValue)) {
                    throw new IllegalArgumentException("Excel 数值必须是有限数字: " + column.name);
                }
                cell.setCellValue(numericValue);
            }
            return;
        }
        if (value instanceof Boolean) {
            cell.setCellValue((Boolean) value);
            return;
        }
        cell.setCellValue(converter.write(value, column.dateFormat));
    }

    private void setDateStyle(Cell cell, String dateFormat, Map<String, CellStyle> dateStyles) {
        Workbook workbook = cell.getSheet().getWorkbook();
        String pattern = dateFormat == null || dateFormat.trim().isEmpty()
                ? "yyyy-MM-dd HH:mm:ss"
                : dateFormat;
        CellStyle style = dateStyles.get(pattern);
        if (style == null) {
            style = workbook.createCellStyle();
            style.setDataFormat(workbook.createDataFormat().getFormat(pattern));
            dateStyles.put(pattern, style);
        }
        cell.setCellStyle(style);
    }

    private void writeHeader(Workbook workbook, Sheet sheet, List<ColumnMapping> columns) {
        Row header = sheet.createRow(0);
        CellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(true);
        style.setFont(font);
        for (ColumnMapping column : columns) {
            Cell cell = header.createCell(column.index);
            cell.setCellValue(column.name);
            cell.setCellStyle(style);
            sheet.setColumnWidth(column.index, Math.min(Math.max(column.name.length() * 512, 3072), 12000));
        }
        sheet.createFreezePane(0, 1);
    }

    private List<ColumnMapping> getColumns(Class<?> type) {
        List<Field> fields = new ArrayList<Field>();
        List<Class<?>> hierarchy = new ArrayList<Class<?>>();
        for (Class<?> current = type; current != null && current != Object.class; current = current.getSuperclass()) {
            hierarchy.add(0, current);
        }
        for (Class<?> current : hierarchy) {
            for (Field field : current.getDeclaredFields()) {
                if (field.isAnnotationPresent(ExcelColumn.class)) {
                    int modifiers = field.getModifiers();
                    if (Modifier.isStatic(modifiers) || Modifier.isTransient(modifiers)
                            || Modifier.isFinal(modifiers)) {
                        throw new IllegalArgumentException("Excel 字段须为可写实例字段: " + field.getName());
                    }
                    fields.add(field);
                }
            }
        }
        if (fields.isEmpty()) {
            throw new IllegalArgumentException("类型没有声明 @ExcelColumn 字段: " + type.getName());
        }
        List<ColumnMapping> columns = new ArrayList<ColumnMapping>();
        Set<Integer> usedIndexes = new HashSet<Integer>();
        Set<String> usedNames = new HashSet<>();
        for (Field field : fields) {
            int index = field.getAnnotation(ExcelColumn.class).index();
            if (index < -1 || index > 16383) {
                throw new IllegalArgumentException("Excel 列序号超出范围: " + index);
            }
            if (index >= 0 && !usedIndexes.add(index)) {
                throw new IllegalArgumentException("Excel 列序号重复: " + index);
            }
        }
        int nextIndex = 0;
        for (Field field : fields) {
            ExcelColumn annotation = field.getAnnotation(ExcelColumn.class);
            String name = annotation.name().trim();
            if (name.isEmpty()) {
                throw new IllegalArgumentException("@ExcelColumn 的 name 不能为空: " + field.getName());
            }
            if (!usedNames.add(normalizeHeader(name))) {
                throw new IllegalArgumentException("Excel 列名重复: " + name);
            }
            if (!defaultConverter.supports(field.getType()) && findConverter(field.getType()) == defaultConverter) {
                throw new IllegalArgumentException("缺少 Excel 转换器: " + field.getType().getName());
            }
            int index = annotation.index();
            if (index < 0) {
                while (usedIndexes.contains(nextIndex)) {
                    nextIndex++;
                }
                index = nextIndex++;
                if (index > 16383) {
                    throw new IllegalArgumentException("Excel 列数超出范围");
                }
                usedIndexes.add(index);
            }
            field.setAccessible(true);
            columns.add(new ColumnMapping(field, name, index, annotation.required(), annotation.dateFormat()));
        }
        Collections.sort(columns, new Comparator<ColumnMapping>() {
            @Override
            public int compare(ColumnMapping left, ColumnMapping right) {
                return Integer.compare(left.index, right.index);
            }
        });
        return columns;
    }

    private <T> Constructor<T> getConstructor(Class<T> type) {
        try {
            Constructor<T> constructor = type.getDeclaredConstructor();
            constructor.setAccessible(true);
            return constructor;
        } catch (NoSuchMethodException ex) {
            throw new IllegalArgumentException("导入类型必须有无参构造方法: " + type.getName(), ex);
        }
    }

    private <T> T newInstance(Constructor<T> constructor) {
        try {
            return constructor.newInstance();
        } catch (Exception ex) {
            throw new IllegalStateException("无法创建 Excel 导入对象", ex);
        }
    }

    private boolean isEmptyRow(Row row, Map<String, Integer> headerIndexes, DataFormatter formatter) {
        if (row == null) {
            return true;
        }
        for (Integer index : headerIndexes.values()) {
            Cell cell = row.getCell(index);
            if (cell != null && !formatter.formatCellValue(cell).trim().isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private CellType effectiveType(Cell cell) {
        return cell.getCellType() == CellType.FORMULA ? cell.getCachedFormulaResultType() : cell.getCellType();
    }

    private ExcelCellConverter findConverter(Class<?> type) {
        for (ExcelCellConverter converter : converters) {
            if (converter.supports(type)) {
                return converter;
            }
        }
        return defaultConverter;
    }

    private String findColumnName(List<ColumnMapping> columns, String property) {
        if (property != null && property.indexOf('.') >= 0) {
            property = property.substring(0, property.indexOf('.'));
        }
        for (ColumnMapping column : columns) {
            if (column.field.getName().equals(property)) {
                return column.name;
            }
        }
        return property;
    }

    private String normalizeHeader(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private String normalizeSheetName(String value) {
        return value == null || value.trim().isEmpty() ? DEFAULT_SHEET_NAME : value.trim();
    }

    private String safeMessage(Exception exception) {
        String message = exception.getMessage();
        return message == null || message.trim().isEmpty() ? "数据格式不正确" : message;
    }

    private boolean isDateType(Class<?> type) {
        return type == Date.class || type == LocalDate.class || type == LocalDateTime.class;
    }

    private boolean isNumericType(Class<?> type) {
        return Number.class.isAssignableFrom(type)
                || type == byte.class || type == short.class || type == int.class
                || type == long.class || type == float.class || type == double.class;
    }

    private <T> void flush(List<T> batch, Consumer<List<T>> consumer) {
        // 回调接收独立的只读副本，内部批次清空后不会影响已交付的数据。
        consumer.accept(Collections.unmodifiableList(new ArrayList<T>(batch)));
        batch.clear();
    }

    private interface RowHandler<T> {
        void accept(T row, List<ExcelRowError> rowErrors);
    }

    private static class ColumnMapping {
        private final Field field;
        private final String name;
        private final int index;
        private final boolean required;
        private final String dateFormat;

        private ColumnMapping(Field field, String name, int index, boolean required, String dateFormat) {
            this.field = field;
            this.name = name;
            this.index = index;
            this.required = required;
            this.dateFormat = dateFormat == null ? "" : dateFormat.trim();
        }
    }
}
