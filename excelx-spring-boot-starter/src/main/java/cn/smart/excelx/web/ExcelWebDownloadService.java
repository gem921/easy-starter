package cn.smart.excelx.web;

import cn.smart.excelx.api.ExcelXService;

import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URLEncoder;
import java.util.List;
import java.util.Locale;

public class ExcelWebDownloadService {

    private static final String XLSX_CONTENT_TYPE =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private final ExcelXService excelXService;

    public ExcelWebDownloadService(ExcelXService excelXService) {
        this.excelXService = excelXService;
    }

    public <T> void download(HttpServletResponse response, List<T> rows, Class<T> type,
                             String fileName, String sheetName) throws IOException {
        prepareDownload(response, fileName);
        excelXService.writeTo(rows, type, sheetName, response.getOutputStream());
    }

    public <T> void downloadTemplate(HttpServletResponse response, Class<T> type,
                                     String fileName, String sheetName) throws IOException {
        prepareDownload(response, fileName);
        excelXService.writeTemplateTo(type, sheetName, response.getOutputStream());
    }

    private void prepareDownload(HttpServletResponse response, String fileName) throws IOException {
        String safeFileName = fileName == null || fileName.trim().isEmpty()
                ? "export.xlsx"
                : fileName.trim();
        if (!safeFileName.toLowerCase(Locale.ROOT).endsWith(".xlsx")) {
            safeFileName += ".xlsx";
        }
        String encodedFileName = URLEncoder.encode(safeFileName, "UTF-8").replace("+", "%20")
                .replace("*", "%2A");
        response.setContentType(XLSX_CONTENT_TYPE);
        response.setCharacterEncoding("UTF-8");
        response.setHeader("Content-Disposition", "attachment; filename*=UTF-8''" + encodedFileName);
    }
}
