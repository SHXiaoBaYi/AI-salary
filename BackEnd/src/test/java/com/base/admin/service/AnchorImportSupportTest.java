package com.base.admin.service;

import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AnchorImportSupportTest {

    @Test
    void douyinSaleHeaderSkipsTheTotalRow() throws Exception {
        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            Sheet sheet = wb.createSheet("抖店原始数据");
            sheet.createRow(0).createCell(8).setCellValue("SUBTOTAL(9,I3:I9)");
            Row head = sheet.createRow(1);
            String[] titles = {"主订单编号", "子订单编号", "选购商品", "商品规格", "商品数量", "商品ID", "商家编码",
                    "商品单价", "订单应付金额", "运费", "支付完成时间", "订单状态", "达人ID", "达人昵称", "售后状态", "流量体裁"};
            // 支付完成时间 is not at index 10 in the real file, but the reader finds columns by name.
            for (int i = 0; i < titles.length; i++) {
                head.createCell(i).setCellValue(titles[i]);
            }
            Row data = sheet.createRow(2);
            data.createCell(0).setCellValue("6931194474771020894");
            data.createCell(1).setCellValue("6931194474771020894");
            data.createCell(2).setCellValue("小巴依原切羊肉卷");
            data.createCell(3).setCellValue("精品羊肉卷");
            data.createCell(4).setCellValue(1);
            data.createCell(7).setCellValue(38.8);
            data.createCell(8).setCellValue(35.24);
            data.createCell(9).setCellValue(0);
            data.createCell(10).setCellValue("2026-11-06 17:44:33");
            data.createCell(11).setCellValue("已完成");
            data.createCell(12).setCellValue("2394088560663616");
            data.createCell(13).setCellValue("小巴依乌市小时达");
            data.createCell(14).setCellValue("-");
            data.createCell(15).setCellValue("直播");
            List<String> errors = new ArrayList<>();
            List<AnchorImportSupport.SaleRow> rows = AnchorImportSupport.readSales(wb, "hour", errors);
            assertTrue(errors.isEmpty());
            assertEquals(1, rows.size());
            assertEquals("小巴依原切羊肉卷", rows.get(0).productName());
            assertEquals("hour", rows.get(0).channelCode());
            assertEquals(LocalDateTime.of(2026, 11, 6, 17, 44, 33), rows.get(0).payTime());
            assertEquals(0, new BigDecimal("35.24").compareTo(rows.get(0).payable()));
        }
    }

    @Test
    void scheduleGridUsesShopAndDateColumns() throws Exception {
        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            Sheet sheet = wb.createSheet("主播排班表");
            Row head = sheet.createRow(0);
            head.createCell(0).setCellValue("时间");
            head.createCell(1).setCellValue("店铺");
            double serial = DateUtil.getExcelDate(LocalDateTime.of(2026, 10, 31, 0, 0));
            head.createCell(2).setCellValue(serial);
            Row body = sheet.createRow(1);
            body.createCell(0).setCellValue("16:00-18:00");
            body.createCell(1).setCellValue("小时达");
            body.createCell(2).setCellValue("刘婉婉");
            List<String> errors = new ArrayList<>();
            List<AnchorImportSupport.ScheduleRow> rows = AnchorImportSupport.readSchedules(wb, "", errors);
            assertTrue(errors.isEmpty(), errors.toString());
            assertEquals(1, rows.size());
            assertEquals("刘婉婉", rows.get(0).anchorName());
            assertEquals("hour", rows.get(0).channelCode());
            assertEquals(LocalDateTime.of(2026, 10, 31, 16, 0), rows.get(0).start());
            assertEquals(LocalDateTime.of(2026, 10, 31, 18, 0), rows.get(0).end());
        }
    }

    @Test
    void refundSheetKeepsProductNamesMissingFromSales() throws Exception {
        byte[] template = AnchorImportSupport.template("refund");
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(template))) {
            Sheet sheet = wb.getSheetAt(0);
            Row row = sheet.createRow(1);
            row.createCell(0).setCellValue("147739280108400907");
            row.createCell(2).setCellValue("6919236647386164456");
            row.createCell(3).setCellValue("小巴依羊蝎子火锅1.2公斤装");
            row.createCell(4).setCellValue(79);
            row.createCell(5).setCellValue("同意退款，退款成功");
            List<String> errors = new ArrayList<>();
            List<AnchorImportSupport.RefundRow> rows = AnchorImportSupport.readRefunds(wb, errors);
            assertTrue(errors.isEmpty(), errors.toString());
            assertEquals("小巴依羊蝎子火锅1.2公斤装", rows.get(0).productName());
            assertEquals(0, new BigDecimal("79").compareTo(rows.get(0).amount()));
        }
    }
}
