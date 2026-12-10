package cn.smart.excelx;

import cn.smart.excelx.annotation.ExcelColumn;
import cn.smart.excelx.api.ExcelImportReport;
import cn.smart.excelx.api.ExcelRowError;
import cn.smart.excelx.api.ExcelXService;
import cn.smart.excelx.web.ExcelWebDownloadService;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.mock.web.MockHttpServletResponse;

import javax.validation.constraints.Min;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ExcelXStarterTests {

    @Test
    void roundTripsExactNumbersAndDatesWithoutWeb() {
        new ApplicationContextRunner().withUserConfiguration(TestApplication.class).run(context -> {
            assertThat(context).hasSingleBean(ExcelXService.class).doesNotHaveBean(ExcelWebDownloadService.class);
            ExcelXService excel = context.getBean(ExcelXService.class);
            Product product = new Product();
            product.id = 912345678901234567L;
            product.quantity = 1000;
            product.price = new BigDecimal("125.0100");
            product.date = LocalDate.of(2026, 12, 10);
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            excel.writeTo(Collections.singletonList(product), Product.class, "数据", output);

            ExcelImportReport<Product> report = excel.read(input(output), Product.class, "数据");
            assertThat(report.getErrors()).isEmpty();
            assertThat(report.getRows()).hasSize(1);
            Product imported = report.getRows().get(0);
            assertThat(imported.id).isEqualTo(product.id);
            assertThat(imported.quantity).isEqualTo(product.quantity);
            assertThat(imported.price).isEqualTo(product.price);
            assertThat(imported.date).isEqualTo(product.date);
        });
    }

    @Test
    void matchesReorderedHeadersAndReportsBadRowsWhileDeliveringValidBatches() {
        new ApplicationContextRunner().withUserConfiguration(TestApplication.class).run(context -> {
            ExcelXService excel = context.getBean(ExcelXService.class);
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            try (XSSFWorkbook workbook = new XSSFWorkbook()) {
                Sheet sheet = workbook.createSheet();
                Row header = sheet.createRow(0);
                header.createCell(0).setCellValue("数量");
                header.createCell(1).setCellValue("编号");
                for (int i = 1; i <= 5; i++) {
                    Row row = sheet.createRow(i);
                    row.createCell(0).setCellValue(i == 3 ? 0 : i);
                    if (i != 2) {
                        row.createCell(1).setCellValue(41 + i);
                    }
                }
                workbook.write(output);
                header.getCell(1).setCellValue("错误表头");
                ByteArrayOutputStream invalid = new ByteArrayOutputStream();
                workbook.write(invalid);
                assertThatThrownBy(() -> excel.read(input(invalid), Product.class))
                        .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("编号");
            }
            List<List<Product>> batches = new ArrayList<>();
            List<ExcelRowError> errors = excel.readInBatches(input(output), Product.class, 2, batches::add);
            assertThat(errors).extracting(ExcelRowError::getRowNumber).containsExactly(3, 4);
            assertThat(batches).hasSize(2);
            assertThat(batches.get(0)).extracting(product -> product.id).containsExactly(42L, 45L);
            assertThat(batches.get(1)).extracting(product -> product.id).containsExactly(46L);
        });
    }

    @Test
    void downloadsReadableTemplateWithChineseFilename() {
        new WebApplicationContextRunner().withUserConfiguration(TestApplication.class).run(context -> {
            assertThat(context).hasSingleBean(ExcelWebDownloadService.class);
            MockHttpServletResponse response = new MockHttpServletResponse();
            context.getBean(ExcelWebDownloadService.class)
                    .downloadTemplate(response, Product.class, "商品模板", "数据");
            assertThat(response.getHeader("Content-Disposition")).contains("filename*=UTF-8''%E5%95%86")
                    .endsWith(".xlsx");
            ExcelImportReport<Product> report = context.getBean(ExcelXService.class).read(
                    new ByteArrayInputStream(response.getContentAsByteArray()), Product.class);
            assertThat(report.getRows()).isEmpty();
            assertThat(report.getErrors()).isEmpty();
        });
    }

    private ByteArrayInputStream input(ByteArrayOutputStream output) {
        return new ByteArrayInputStream(output.toByteArray());
    }

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    static class TestApplication {
    }

    static class Product {
        @ExcelColumn(name = "编号", required = true)
        private Long id;
        @Min(1)
        @ExcelColumn(name = "数量", index = 0)
        private Integer quantity;
        @ExcelColumn(name = "单价")
        private BigDecimal price;
        @ExcelColumn(name = "日期")
        private LocalDate date;
    }
}
