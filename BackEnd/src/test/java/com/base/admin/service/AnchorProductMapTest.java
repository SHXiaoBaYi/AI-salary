package com.base.admin.service;

import com.base.admin.service.AnchorCommissionCalculator.ProductRule;
import com.base.admin.service.AnchorProductMaps.Hit;
import com.base.admin.service.AnchorProductMaps.MapRule;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class AnchorProductMapTest {

    private static final List<ProductRule> STANDARDS = List.of(
            rule("北疆羊肉", "cold", "0.3", "kg", true),
            rule("南疆羊肉", "cold", "2", "kg", true),
            rule("冷鲜羊肉", "cold", "0.3", "kg", true),
            rule("熟食", "cooked", "0", "piece", false),
            rule("果蔬", "produce", "0", "piece", false),
            rule("6月龄土鸡", "premium", "0", "piece", false),
            rule("乳羔羊精品羊排", "premium", "2", "piece", true),
            rule("冰碴驹俐全羊", "premium", "15", "piece", true),
            rule("冰碴驹俐精选", "premium", "10", "piece", true),
            rule("冰碴驹俐精品", "premium", "2", "piece", true),
            rule("羊鲜鲜", "premium", "0.5", "piece", true),
            rule("胡杨鸽", "premium", "1", "piece", true));

    private static final List<MapRule> MAPS = AnchorProductMaps.defaults();

    @Test
    void curatedWorkbookFollowsTheRules() throws Exception {
        Path file = Path.of("..", "主播提成数据20261202.xlsx");
        Assumptions.assumeTrue(Files.exists(file), "映射表不在仓库根目录");
        DataFormatter fmt = new DataFormatter();
        int rows = 0;
        try (InputStream in = Files.newInputStream(file); Workbook wb = new XSSFWorkbook(in)) {
            var sheet = wb.getSheetAt(0);
            for (int r = 2; r <= sheet.getLastRowNum(); r++) {
                Row row = sheet.getRow(r);
                if (row == null) {
                    continue;
                }
                String product = text(row, 9, fmt);
                if (product.isBlank()) {
                    continue;
                }
                rows++;
                String lineCat = text(row, 1, fmt);
                String name = text(row, 2, fmt);
                String grams = text(row, 4, fmt);
                String rate = text(row, 6, fmt);
                String unit = text(row, 7, fmt);
                String spec = text(row, 10, fmt);
                Hit hit = AnchorProductMaps.resolve(product, spec, "", MAPS, STANDARDS);
                assertNotNull(hit.rule(), product);
                assertEquals(expectCategory(lineCat), hit.rule().category(), product);
                assertEquals(expectName(name, lineCat), hit.rule().keyword(), product);
                if (!refunded(grams, rate, unit) && "kg".equals(hit.rule().unit())) {
                    assertEquals(0, number(grams).compareTo(hit.grams()), product + " / " + spec);
                }
            }
        }
        assertEquals(286, rows);
    }

    @Test
    void quickDishUsesMeatWeightAndBundleAddsPieceRates() {
        var dish = AnchorCommissionCalculator.calcLine(
                "【新品尝鲜直播专属福利】红烧牛腩快手菜【肉500克，配菜260克】",
                "默认", BigDecimal.ONE, null, null, null, false, "", STANDARDS, MAPS);
        assertEquals("北疆羊肉", dish.keyword());
        assertEquals("combo", dish.category());
        assertEquals(0, new BigDecimal("500").compareTo(dish.gramsPerUnit()));
        assertEquals(new BigDecimal("0.15"), dish.productCommission());

        var rolls = AnchorCommissionCalculator.calcLine(
                "【直播间福利满109元减10元】专属火锅组一次涮够",
                "精品牛肉卷", BigDecimal.ONE, null, null, null, false, "", STANDARDS, MAPS);
        assertEquals("cold", rolls.category());
        assertEquals(0, new BigDecimal("240").compareTo(rolls.gramsPerUnit()));
        assertEquals(new BigDecimal("0.07"), rolls.productCommission());

        var bundle = AnchorCommissionCalculator.calcLine(
                "小巴依【组合特惠】羊鲜鲜礼盒+胡杨鸽礼盒",
                "2200g;羊鲜鲜+胡杨鸽(共两箱)", BigDecimal.ONE, null, null, null, false, "", STANDARDS, MAPS);
        assertEquals("piece", bundle.unit());
        assertEquals(new BigDecimal("1.50"), bundle.productCommission());
    }

    @Test
    void maintainedNameAndCategoryWinOverTheTitle() {
        var kept = AnchorCommissionCalculator.calcLine(
                "【新品尝鲜直播专属福利】红烧牛腩快手菜【肉500克，配菜260克】",
                "默认", BigDecimal.ONE, null, null, null, false, "", STANDARDS, MAPS,
                true, "南疆羊肉", "cold");
        assertEquals("南疆羊肉", kept.keyword());
        assertEquals("cold", kept.category());
        assertEquals(new BigDecimal("1.00"), kept.productCommission());

        var cooked = AnchorCommissionCalculator.calcLine(
                "【新品尝鲜直播专属福利】红烧牛腩快手菜【肉500克，配菜260克】",
                "默认", BigDecimal.ONE, null, null, null, false, "", STANDARDS, MAPS,
                true, "北疆羊肉", "cooked");
        assertEquals("cooked", cooked.category());
        assertEquals(new BigDecimal("0.00"), cooked.productCommission());

        var named = AnchorCommissionCalculator.calcLine(
                "随便写的标题", "", BigDecimal.ONE, null, null, null, false, "", STANDARDS, MAPS,
                true, "羊鲜鲜+胡杨鸽", "");
        assertEquals(new BigDecimal("1.50"), named.productCommission());
    }

    private static String expectCategory(String lineCat) {
        return switch (lineCat) {
            case "组合系列" -> "combo";
            case "冷鲜系列", "冷鲜系列-南疆" -> "cold";
            case "熟食系列" -> "cooked";
            case "果蔬系列" -> "produce";
            case "精品系列", "鸡肉系列" -> "premium";
            case "内脏系列", "运费" -> "other";
            default -> lineCat;
        };
    }

    private static String expectName(String name, String lineCat) {
        if (!name.isBlank()) {
            return name;
        }
        return switch (lineCat) {
            case "熟食系列" -> "熟食";
            case "果蔬系列" -> "果蔬";
            default -> "";
        };
    }

    private static boolean refunded(String grams, String rate, String unit) {
        return "/".equals(grams) || rate.contains("退") || unit.contains("退");
    }

    private static BigDecimal number(String raw) {
        return new BigDecimal(raw.replace(",", ""));
    }

    private static String text(Row row, int col, DataFormatter fmt) {
        if (row.getCell(col) == null) {
            return "";
        }
        return fmt.formatCellValue(row.getCell(col)).replace('\n', ' ').trim();
    }

    private static ProductRule rule(String name, String category, String amount, String unit, boolean accrue) {
        return new ProductRule(name, category, new BigDecimal(amount), unit, accrue);
    }
}
