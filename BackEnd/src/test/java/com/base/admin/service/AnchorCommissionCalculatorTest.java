package com.base.admin.service;

import com.base.admin.service.AnchorCommissionCalculator.ProductRule;
import com.base.admin.service.AnchorCommissionCalculator.Tier;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AnchorCommissionCalculatorTest {

    private static final List<Tier> HOUR_GMV = List.of(
            tier("0", "6000", "0"),
            tier("6000", "15000", "0.02"),
            tier("15000", null, "0.03"));
    private static final List<Tier> HOUR_FAN = List.of(
            tier("0", "40", "0.5"),
            tier("40", null, "1"));
    private static final List<Tier> FLAGSHIP_GMV = List.of(
            tier("0", "4000", "0"),
            tier("4000", "8000", "0.02"),
            tier("8000", "15000", "0.025"),
            tier("15000", null, "0.03"));
    private static final List<Tier> FLAGSHIP_FAN = List.of(tier("0", null, "1"));

    private static final List<ProductRule> RULES = List.of(
            rule("金羯羊全羊", "premium", "80", "piece", true),
            rule("乳羔羊全羊", "premium", "5", "piece", true),
            rule("南疆-乳羔羊全羊", "premium", "20", "piece", true),
            rule("冷鲜羊肉", "cold", "0.3", "kg", true),
            rule("南疆牧场冷鲜羊肉", "cold", "2", "kg", true),
            rule("草膘牛精品", "premium", "2", "piece", true),
            rule("草膘牛精品牛腿肉", "premium", "1", "piece", true),
            rule("熟食", "cooked", "0", "piece", false),
            rule("组合", "combo", "0", "kg", true));

    @Test
    void hourExtraMatchesSheetExamples() {
        assertEquals(new BigDecimal("0.00"), AnchorCommissionCalculator.marginal(new BigDecimal("5000"), HOUR_GMV));
        assertEquals(new BigDecimal("0.00"), AnchorCommissionCalculator.marginal(new BigDecimal("6000"), HOUR_GMV));
        assertEquals(new BigDecimal("40.00"), AnchorCommissionCalculator.marginal(new BigDecimal("8000"), HOUR_GMV));
        assertEquals(new BigDecimal("180.00"), AnchorCommissionCalculator.marginal(new BigDecimal("15000"), HOUR_GMV));
        assertEquals(new BigDecimal("630.00"), AnchorCommissionCalculator.marginal(new BigDecimal("30000"), HOUR_GMV));
    }

    @Test
    void flagshipExtraMatchesSheetExamples() {
        assertEquals(new BigDecimal("0.00"), AnchorCommissionCalculator.marginal(new BigDecimal("2800"), FLAGSHIP_GMV));
        assertEquals(new BigDecimal("20.00"), AnchorCommissionCalculator.marginal(new BigDecimal("5000"), FLAGSHIP_GMV));
        assertEquals(new BigDecimal("80.00"), AnchorCommissionCalculator.marginal(new BigDecimal("8000"), FLAGSHIP_GMV));
        assertEquals(new BigDecimal("105.00"), AnchorCommissionCalculator.marginal(new BigDecimal("9000"), FLAGSHIP_GMV));
        assertEquals(new BigDecimal("405.00"), AnchorCommissionCalculator.marginal(new BigDecimal("20000"), FLAGSHIP_GMV));
    }

    @Test
    void fanTiersAreProgressive() {
        assertEquals(new BigDecimal("0.00"), AnchorCommissionCalculator.marginal(BigDecimal.ZERO, HOUR_FAN));
        assertEquals(new BigDecimal("20.00"), AnchorCommissionCalculator.marginal(new BigDecimal("40"), HOUR_FAN));
        assertEquals(new BigDecimal("21.00"), AnchorCommissionCalculator.marginal(new BigDecimal("41"), HOUR_FAN));
        assertEquals(new BigDecimal("7.00"), AnchorCommissionCalculator.marginal(new BigDecimal("7"), FLAGSHIP_FAN));
    }

    @Test
    void longerProductNameWins() {
        assertEquals("南疆牧场冷鲜羊肉", AnchorCommissionCalculator.match("南疆牧场冷鲜羊肉", RULES).keyword());
        assertEquals("南疆牧场冷鲜羊肉", AnchorCommissionCalculator.match("南疆牧场 冷鲜羊肉", RULES).keyword());
        assertEquals("冷鲜羊肉", AnchorCommissionCalculator.match("北疆冷鲜羊肉", RULES).keyword());
        assertEquals("南疆-乳羔羊全羊", AnchorCommissionCalculator.match("南疆-乳羔羊全羊礼盒", RULES).keyword());
        assertEquals("冰碴驹俐精选",
                AnchorCommissionCalculator.match("小巴依新疆羊肉 半野生有机散养冰碴驹俐精选10斤", List.of(
                        rule("冰碴驹俐精品", "premium", "2", "piece", true),
                        rule("冰碴驹俐精选", "premium", "10", "piece", true))).keyword());
    }

    @Test
    void productCommissionFormulas() {
        var premium = AnchorCommissionCalculator.calcLine("金羯羊全羊", "", new BigDecimal("2"),
                null, null, null, false, RULES);
        assertEquals(new BigDecimal("160.00"), premium.productCommission());

        var cold = AnchorCommissionCalculator.calcLine("冷鲜羊肉", "500g", new BigDecimal("4"),
                null, null, null, false, RULES);
        assertEquals(0, new BigDecimal("500").compareTo(cold.gramsPerUnit()));
        assertEquals(new BigDecimal("0.60"), cold.productCommission());

        var weighed = AnchorCommissionCalculator.calcLine("小巴依原切羊肉卷", "精品羊肉卷", BigDecimal.ONE,
                null, null, null, false,
                List.of(new ProductRule("小巴依原切羊肉卷", "cold", new BigDecimal("0.30"), "kg", true, new BigDecimal("240"))));
        assertEquals(0, new BigDecimal("240").compareTo(weighed.gramsPerUnit()));
        assertEquals(new BigDecimal("0.07"), weighed.productCommission());

        var cooked = AnchorCommissionCalculator.calcLine("熟食", "", BigDecimal.ONE,
                null, null, null, false, RULES);
        assertEquals(new BigDecimal("0.00"), cooked.productCommission());
        assertEquals("熟食系列", cooked.categoryLabel());

        var unknown = AnchorCommissionCalculator.calcLine("不存在的商品", "", BigDecimal.ONE,
                null, null, null, false, RULES);
        assertEquals(new BigDecimal("0.00"), unknown.productCommission());
        assertTrue(unknown.keyword().isEmpty());
    }

    @Test
    void fullRefundClearsPieceCommissionButPartialDoesNot() {
        var full = AnchorCommissionCalculator.calcLine("金羯羊全羊", "", BigDecimal.ONE,
                new BigDecimal("200"), new BigDecimal("10"), new BigDecimal("190"), true, RULES);
        assertEquals(new BigDecimal("0.00"), full.productCommission());
        assertTrue(full.fullyRefunded());

        var partial = AnchorCommissionCalculator.calcLine("金羯羊全羊", "", BigDecimal.ONE,
                new BigDecimal("200"), new BigDecimal("10"), new BigDecimal("20"), true, RULES);
        assertEquals(new BigDecimal("80.00"), partial.productCommission());
        assertEquals(new BigDecimal("170.00"), partial.netGmv());
    }

    @Test
    void specMultiplierAndJin() {
        assertEquals(0, new BigDecimal("1000").compareTo(AnchorCommissionCalculator.gramsPerUnit("500g*2")));
        assertEquals(0, new BigDecimal("1000").compareTo(AnchorCommissionCalculator.gramsPerUnit("2斤")));
        assertNull(AnchorCommissionCalculator.gramsPerUnit("全羊"));
    }

    @Test
    void opsSheetUsesSellingWeightAndCategory() {
        List<ProductRule> rules = List.of(
                rule("冷鲜羊肉", "cold", "0.3", "kg", true),
                rule("熟食", "cooked", "0", "piece", false),
                rule("羊鲜鲜", "premium", "0.5", "piece", true),
                rule("胡杨鸽", "premium", "1", "piece", true),
                rule("蔬菜", "produce", "0", "kg", false),
                rule("乳羔羊全羊", "premium", "5", "piece", true));
        String brown = "【乌市同城】小巴依新疆褐牛新鲜原切里脊牛腿肉牛肋排牛上脑牛腩";

        var shank = AnchorCommissionCalculator.calcLine(brown,
                "褐牛-牛后腿（打理方式：500克左右/份大块装）;2kg",
                BigDecimal.ONE, null, null, null, false, rules);
        assertEquals("冷鲜羊肉", shank.keyword());
        assertEquals("cold", shank.category());
        assertEquals(0, new BigDecimal("2000").compareTo(shank.gramsPerUnit()));
        assertEquals(new BigDecimal("0.60"), shank.productCommission());

        var brisket = AnchorCommissionCalculator.calcLine(brown,
                "褐牛-牛腩块（打理方式：切红烧块）;3kg",
                BigDecimal.ONE, null, null, null, false, rules);
        assertEquals(0, new BigDecimal("3000").compareTo(brisket.gramsPerUnit()));
        assertEquals(new BigDecimal("0.90"), brisket.productCommission());

        var box = AnchorCommissionCalculator.calcLine(
                "小巴依新疆羊肉乳羔羊全羊新鲜10斤整羊切块羊肉礼盒",
                "5000g;一箱", BigDecimal.ONE, null, null, null, false, rules);
        assertEquals("乳羔羊全羊", box.keyword());
        assertEquals(0, new BigDecimal("5000").compareTo(box.gramsPerUnit()));
        assertEquals(new BigDecimal("5.00"), box.productCommission());

        var bundle = AnchorCommissionCalculator.calcLine(
                "小巴依【组合特惠】新疆羊肉有机羔羊肉3.2斤羊鲜鲜礼盒+胡杨鸽礼盒",
                "2200g;羊鲜鲜+胡杨鸽(共两箱)", BigDecimal.ONE, null, null, null, false, rules);
        assertEquals("piece", bundle.unit());
        assertEquals("premium", bundle.category());
        assertEquals(new BigDecimal("1.50"), bundle.productCommission());

        var meal = AnchorCommissionCalculator.calcLine(
                "直播专属【乌市同城】肉蔬套餐 纯肉1500g 加送 350g随机蔬菜",
                "羊蝎子里脊 1.5kg + 送 350g 随机蔬菜;1850g",
                BigDecimal.ONE, null, null, null, false, rules);
        assertEquals("组合", meal.keyword());
        assertEquals("combo", meal.category());
        assertEquals(0, new BigDecimal("1500").compareTo(meal.gramsPerUnit()));
        assertEquals(new BigDecimal("0.45"), meal.productCommission());

        var chop = AnchorCommissionCalculator.calcLine("小巴依小羊/牛肉", "北疆", BigDecimal.ONE,
                null, null, null, false, "一公斤北疆羊排", rules);
        assertEquals("冷鲜羊肉", chop.keyword());
        assertEquals(0, new BigDecimal("1000").compareTo(chop.gramsPerUnit()));
        assertEquals(new BigDecimal("0.30"), chop.productCommission());

        var hotpot = AnchorCommissionCalculator.calcLine("小巴依小羊/牛肉", "北疆", BigDecimal.ONE,
                null, null, null, false, "79一份的羊蝎子火锅 3份", rules);
        assertEquals("熟食", hotpot.keyword());
        assertEquals(new BigDecimal("0.00"), hotpot.productCommission());

        var loin = AnchorCommissionCalculator.calcLine("小巴依小羊/牛肉", "北疆", BigDecimal.ONE,
                null, null, null, false, "牛里脊2公斤  1公斤切成火锅涮片  1公斤做牛排", rules);
        assertEquals("冷鲜羊肉", loin.keyword());
        assertEquals(0, new BigDecimal("2000").compareTo(loin.gramsPerUnit()));
        assertEquals(new BigDecimal("0.60"), loin.productCommission());

        assertNull(AnchorCommissionCalculator.match("直播专属肉蔬套餐随机蔬菜", rules));
    }

    @Test
    void boundSaleBasisOverridesRateUnit() {
        var rule = new ProductRule("冷鲜羊肉", "cold", new BigDecimal("0.30"), "kg", true, new BigDecimal("500"));
        var pieces = AnchorCommissionCalculator.calcLine("冷鲜羊肉", "500g", new BigDecimal("4"),
                null, null, null, false, "", List.of(rule), List.of(),
                true, "冷鲜羊肉", "cold", "piece", new BigDecimal("2"));
        assertEquals(new BigDecimal("0.60"), pieces.productCommission());
        assertEquals("piece", pieces.unit());

        var weight = AnchorCommissionCalculator.calcLine("冷鲜羊肉", "500g", new BigDecimal("4"),
                null, null, null, false, "", List.of(rule), List.of(),
                true, "冷鲜羊肉", "cold", "kg", new BigDecimal("1.5"));
        assertEquals(new BigDecimal("0.45"), weight.productCommission());
        assertEquals("kg", weight.unit());

        var derived = AnchorCommissionCalculator.accrueBasis(rule, new BigDecimal("500"), new BigDecimal("4"));
        assertEquals("kg", derived.unit());
        assertEquals(0, new BigDecimal("2.000000").compareTo(derived.basis()));
    }

    @Test
    void weekRunsSaturdayToFriday() {
        assertEquals(LocalDate.of(2026, 10, 31),
                AnchorCommissionCalculator.periodStart(LocalDate.of(2026, 10, 31), 6));
        assertEquals(LocalDate.of(2026, 10, 31),
                AnchorCommissionCalculator.periodStart(LocalDate.of(2026, 11, 6), 6));
        assertEquals(LocalDate.of(2026, 11, 7),
                AnchorCommissionCalculator.periodStart(LocalDate.of(2026, 11, 7), 6));
        assertEquals("周六至周五", AnchorCommissionCalculator.weekLabel(6));
    }

    private static Tier tier(String lower, String upper, String rate) {
        return new Tier(new BigDecimal(lower), upper == null ? null : new BigDecimal(upper), new BigDecimal(rate));
    }

    private static ProductRule rule(String name, String category, String amount, String unit, boolean accrue) {
        return new ProductRule(name, category, new BigDecimal(amount), unit, accrue);
    }
}
