package com.base.admin.service;

import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Assumptions;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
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
    void refundSheetKeepsTheDouyinColumns() throws Exception {
        byte[] template = AnchorImportSupport.template("refund");
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(template))) {
            Sheet sheet = wb.getSheetAt(0);
            Row row = sheet.createRow(1);
            put(sheet, row, "售后单号", "147763063269393987");
            put(sheet, row, "订单号", "6919812027434347903");
            put(sheet, row, "商品单号", "6919812027434413441");
            put(sheet, row, "商品名称", "小巴依新疆羊肉 半野生有机散养冰碴驹俐精选10斤 新疆羊肉礼盒");
            put(sheet, row, "商品ID", "3780854305603584262");
            put(sheet, row, "应付金额（元）", "1382.25");
            put(sheet, row, "商品运费（元）", "0");
            put(sheet, row, "商品发货状态", "1/1已发货");
            put(sheet, row, "售后类型", "已发货退款");
            put(sheet, row, "退商品金额（元）", "1382.25");
            put(sheet, row, "退运费金额（元）", "0");
            put(sheet, row, "售后状态", "售后关闭");
            put(sheet, row, "售后申请时间", "2026-11-21 21:19:59");
            put(sheet, row, "退款方式", "原路退款");
            put(sheet, row, "售后原因", "商品买贵了或降价");
            put(sheet, row, "售后完结时间", "2026-11-27 09:28:45");
            put(sheet, row, "商家编码", "6970071700205");
            put(sheet, row, "售后备注", "-");
            List<String> errors = new ArrayList<>();
            List<AnchorImportSupport.RefundRow> rows = AnchorImportSupport.readRefunds(wb, errors);
            assertTrue(errors.isEmpty(), errors.toString());
            AnchorImportSupport.RefundRow refund = rows.get(0);
            assertEquals("147763063269393987", refund.afterSaleNo());
            assertEquals("6919812027434347903", refund.orderNo());
            assertEquals("6919812027434413441", refund.subOrderNo());
            assertEquals("小巴依新疆羊肉 半野生有机散养冰碴驹俐精选10斤 新疆羊肉礼盒", refund.productName());
            assertEquals("售后关闭", refund.status());
            assertEquals(0, new BigDecimal("1382.25").compareTo(refund.amount()));
            assertEquals(LocalDateTime.of(2026, 11, 21, 21, 19, 59), refund.applyTime());
            assertNull(refund.arrivalTime());
            assertEquals(LocalDateTime.of(2026, 11, 27, 9, 28, 45), refund.finishTime());
            assertEquals("商品买贵了或降价", refund.reason());
            assertEquals("", refund.remark());
        }
    }

    @Test
    void realRefundExportMatchesTheStructuredRow() throws Exception {
        Path file = Path.of("..", "售后单-2026-12-02 12_47_58.xlsx");
        Assumptions.assumeTrue(Files.exists(file), "售后原表不在仓库根目录");
        try (Workbook wb = new XSSFWorkbook(Files.newInputStream(file))) {
            List<String> errors = new ArrayList<>();
            List<AnchorImportSupport.RefundRow> rows = AnchorImportSupport.readRefunds(wb, errors);
            assertTrue(errors.isEmpty(), errors.toString());
            assertEquals(2, rows.size());
            AnchorImportSupport.RefundRow closed = rows.get(0);
            assertEquals("147763063269393987", closed.afterSaleNo());
            assertEquals("6919812027434347903", closed.orderNo());
            assertEquals("6919812027434347903", closed.subOrderNo());
            assertEquals("售后关闭", closed.status());
            assertEquals("1/1已发货", closed.shipStatus());
            assertEquals("已发货退款", closed.afterSaleType());
            assertEquals(0, new BigDecimal("1382.25").compareTo(closed.amount()));
            assertNull(closed.arrivalTime());
            assertEquals(LocalDateTime.of(2026, 11, 27, 9, 28, 45), closed.closeTime());
            assertEquals(LocalDateTime.of(2026, 11, 27, 9, 28, 45), closed.finishTime());
            assertEquals("SF5168951211160", closed.shipLogisticsNo());
            assertEquals("买家已签收", closed.shipLogisticsStatus());
            assertEquals("否", closed.fastRefund());
            assertEquals("无异常", closed.returnException());
            assertTrue(closed.operatorName().startsWith("拒绝了退款申请"));
            assertTrue(closed.negotiateLog().contains("售后已关闭"));
            AnchorImportSupport.RefundRow agreed = rows.get(1);
            assertEquals("同意退款，退款成功", agreed.status());
            assertEquals("未发货退款", agreed.afterSaleType());
            assertEquals("未发货", agreed.shipStatus());
            assertEquals(0, new BigDecimal("138").compareTo(agreed.amount()));
            assertEquals(LocalDateTime.of(2026, 11, 23, 12, 25, 25), agreed.applyTime());
            assertEquals(LocalDateTime.of(2026, 11, 23, 12, 25, 32), agreed.arrivalTime());
            assertEquals(LocalDateTime.of(2026, 11, 23, 12, 25, 36), agreed.merchantRefundTime());
            assertEquals(LocalDateTime.of(2026, 11, 23, 12, 25, 25), agreed.finishTime());
            assertNull(agreed.closeTime());
            assertEquals("是", agreed.fastRefund());
            assertEquals("不想要了", agreed.reason());
        }
    }

    @Test
    void scheduleGridReadsTheOpsLayout() throws Exception {
        List<String> dates = List.of("11月21日", "11月22日", "11月23日", "11月24日", "11月25日", "11月26日", "11月27日");
        List<List<String>> body = List.of(
                List.of("10:30-12: 30", "旗舰店", "", "", "", "", "", "", ""),
                List.of("12:00-14:00", "旗舰店", "马雪琴", "马雪琴", "马雪琴", "马雪琴", "马雪琴", "马雪琴", "马雪琴"),
                List.of("16:00-18:00", "小时达", "刘婉婉", "刘婉婉", "刘婉婉", "马雪琴", "刘婉婉", "马雪琴", "马雪琴"),
                List.of("全天培训", "", "", "", "", "", "", "", ""),
                List.of("试播半小时", "", "", "", "", "", "", "", ""),
                List.of("试播两小时", "", "", "", "", "", "", "", ""));
        try (Workbook wb = AnchorImportSupport.scheduleGrid("主播排班表（2026.11.21-11.27）", dates, body)) {
            List<String> errors = new ArrayList<>();
            List<AnchorImportSupport.ScheduleRow> rows = AnchorImportSupport.readSchedules(wb, "", errors);
            assertTrue(errors.isEmpty(), errors.toString());
            assertEquals(14, rows.size());
            assertEquals(LocalDateTime.of(2026, 11, 21, 12, 0), rows.get(0).start());
            assertEquals(LocalDateTime.of(2026, 11, 21, 14, 0), rows.get(0).end());
            assertEquals("flagship", rows.get(0).channelCode());
            assertEquals("马雪琴", rows.get(0).anchorName());
            assertEquals("hour", rows.get(7).channelCode());
            assertEquals("刘婉婉", rows.get(7).anchorName());
            assertEquals(LocalDateTime.of(2026, 11, 21, 16, 0), rows.get(7).start());
            assertEquals("马雪琴", rows.get(10).anchorName());
            assertEquals(LocalDateTime.of(2026, 11, 24, 16, 0), rows.get(10).start());
        }
    }

    @Test
    void flagshipDouyinSheetIsTheSaleSource() throws Exception {
        Path file = Path.of("..", "1-抖音旗舰店主播提成2026.11.21-11.27.xlsx");
        Assumptions.assumeTrue(Files.exists(file), "旗舰店提成表不在仓库根目录");
        try (Workbook wb = new XSSFWorkbook(Files.newInputStream(file))) {
            List<String> errors = new ArrayList<>();
            List<AnchorImportSupport.SaleRow> rows = AnchorImportSupport.readSales(wb, "flagship", errors);
            assertTrue(errors.isEmpty(), errors.toString());
            assertTrue(rows.size() > 10);
            AnchorImportSupport.SaleRow first = rows.get(0);
            assertEquals("6931873293706034480", first.subOrderNo());
            assertTrue(first.productName().contains("乳羔羊全羊"));
            assertEquals(LocalDateTime.of(2026, 11, 27, 20, 56, 43), first.payTime());
            assertEquals(0, new BigDecimal("963.66").compareTo(first.payable()));
            assertEquals("flagship", first.channelCode());
            assertEquals("其他", first.trafficType());
        }
    }

    @Test
    void liveDetailSheetKeepsNewFans() throws Exception {
        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            Sheet sheet = wb.createSheet("粉丝数");
            Row head = sheet.createRow(0);
            String[] titles = {"主播昵称", "主播抖音号", "直播开始时间", "直播结束时间", "直播时长(分钟)", "新增粉丝数"};
            for (int i = 0; i < titles.length; i++) {
                head.createCell(i).setCellValue(titles[i]);
            }
            Row data = sheet.createRow(1);
            data.createCell(0).setCellValue("小巴依官方旗舰店");
            data.createCell(1).setCellValue("87664714651");
            data.createCell(2).setCellValue("2026/11/23 12:00:37");
            data.createCell(3).setCellValue("2026/11/23 14:02:31");
            data.createCell(4).setCellValue(121);
            data.createCell(5).setCellValue(5);
            List<String> errors = new ArrayList<>();
            List<AnchorImportSupport.LiveRow> rows = AnchorImportSupport.readLiveSessions(wb, errors);
            assertTrue(errors.isEmpty(), errors.toString());
            assertEquals(1, rows.size());
            assertEquals("小巴依官方旗舰店", rows.get(0).accountName());
            assertEquals(LocalDateTime.of(2026, 11, 23, 12, 0, 37), rows.get(0).start());
            assertEquals(5, rows.get(0).newFanCount());
            assertEquals("flagship", AnchorImportSupport.channelCode(rows.get(0).accountName()));
        }
    }

    @Test
    void realFanSheetIsPerLiveSession() throws Exception {
        Path file = Path.of("..", "1-抖音旗舰店主播提成2026.11.21-11.27.xlsx");
        Assumptions.assumeTrue(Files.exists(file), "旗舰店提成表不在仓库根目录");
        try (Workbook wb = new XSSFWorkbook(Files.newInputStream(file))) {
            List<String> errors = new ArrayList<>();
            List<AnchorImportSupport.LiveRow> rows = AnchorImportSupport.readLiveSessions(wb, errors);
            assertTrue(errors.isEmpty(), errors.toString());
            assertEquals(15, rows.size());
            AnchorImportSupport.LiveRow noon = rows.stream()
                    .filter(item -> LocalDateTime.of(2026, 11, 23, 12, 0, 37).equals(item.start()))
                    .findFirst()
                    .orElseThrow();
            assertEquals("小巴依官方旗舰店", noon.accountName());
            assertEquals("87664714651", noon.douyinNo());
            assertEquals(5, noon.newFanCount());
            assertEquals(480, noon.watchUsers());
        }
    }

    @Test
    void liveStartInsideSchedulePicksTheAnchor() {
        var noon = new AnchorWeekCalculator.Session(1, 9, "flagship",
                LocalDateTime.of(2026, 11, 23, 12, 0),
                LocalDateTime.of(2026, 11, 23, 14, 0), null, null);
        var hit = AnchorWeekCalculator.matchSession(LocalDateTime.of(2026, 11, 23, 12, 0, 37), "flagship", List.of(noon));
        assertEquals(9L, hit.anchorId());
        assertNull(AnchorWeekCalculator.matchSession(LocalDateTime.of(2026, 11, 23, 11, 27, 22), "", List.of(noon)));
    }

    @Test
    void merchantNoteDropsPhoneAndAddress() {
        String note = AnchorImportSupport.merchantNote(
                "|已登表|SF1 运营备注：一公斤北疆羊排|张雯，18413023681-7255，新疆维吾尔自治区 乌鲁木齐市");
        assertEquals("一公斤北疆羊排", note);
        assertTrue(!note.contains("18413023681"));
    }

    private static void put(Sheet sheet, Row row, String header, String value) {
        Row head = sheet.getRow(0);
        for (int c = 0; c < head.getLastCellNum(); c++) {
            if (header.equals(head.getCell(c).getStringCellValue())) {
                row.createCell(c).setCellValue(value);
                return;
            }
        }
        throw new IllegalArgumentException(header);
    }
}
