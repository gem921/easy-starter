package cn.smart.excelx.api;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class ExcelImportReport<T> {

    private final List<T> rows;
    private final List<ExcelRowError> errors;

    public ExcelImportReport(List<T> rows, List<ExcelRowError> errors) {
        this.rows = Collections.unmodifiableList(new ArrayList<T>(rows));
        this.errors = Collections.unmodifiableList(new ArrayList<ExcelRowError>(errors));
    }

    public List<T> getRows() {
        return rows;
    }

    public List<ExcelRowError> getErrors() {
        return errors;
    }

    public boolean hasErrors() {
        return !errors.isEmpty();
    }
}
