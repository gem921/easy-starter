package cn.smart.excelx.api;

public class ExcelRowError {

    private final int rowNumber;
    private final String columnName;
    private final String message;
    private final String value;

    public ExcelRowError(int rowNumber, String columnName, String message, String value) {
        this.rowNumber = rowNumber;
        this.columnName = columnName;
        this.message = message;
        this.value = value;
    }

    public int getRowNumber() {
        return rowNumber;
    }

    public String getColumnName() {
        return columnName;
    }

    public String getMessage() {
        return message;
    }

    public String getValue() {
        return value;
    }
}
