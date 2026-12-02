package com.base.admin.service;

import com.base.admin.service.AnchorCommissionCalculator.ProductRule;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 选购商品到单品标准的映射。规则来自 2026-12-02 人工梳理的 286 行，按顺序命中，可在库里改。
 */
public final class AnchorProductMaps {

    private AnchorProductMaps() {
    }

    public record MapRule(int sortNo, String kind, String keyword, String unlessKeyword, String standardName,
                          String category, String gramMode, String remark) {
    }

    public record Hit(ProductRule rule, BigDecimal grams) {
    }

    public static List<MapRule> defaults() {
        List<MapRule> rules = new ArrayList<>();
        rules.add(rule(10, "keyword", "运费", "", "", "other", "none", "运费不计提"));
        rules.add(rule(20, "keyword", "土鸡", "", "6月龄土鸡", "premium", "piece", "映射表里的品名。单价改单品标准"));
        rules.add(rule(30, "keyword", "毛肚", "", "", "other", "none", "内脏不计提"));
        for (String cooked : List.of("宽粉", "羊蝎骨", "牛排火锅", "羊蝎子火锅", "牛肉饼", "熏马", "卤牛", "卤肉",
                "包子", "牛肉肠", "羊小排", "腌制牛排", "牛肉制品")) {
            rules.add(rule(40, "keyword", cooked, "", "熟食", "cooked", "none", "熟食不计提"));
        }
        rules.add(rule(50, "keyword", "牛肉丸", "小巴依小羊", "熟食", "cooked", "none",
                "袋装牛肉丸是熟食。小巴依小羊/牛肉里的手工牛肉丸按冷鲜肉重"));
        rules.add(rule(60, "keyword", "南疆", "", "南疆羊肉", "cold", "meat", "南疆 2 元/公斤，单价在单品标准"));
        rules.add(rule(70, "piece", "", "", "", "premium", "piece", "选购商品里写了标准品名就命中，更长的优先。羊鲜鲜和胡杨鸽同时出现则相加"));
        rules.add(rule(80, "alias", "乳羔羊羊排", "", "乳羔羊精品羊排", "premium", "piece", "标题没写精品二字，标准仍是乳羔羊精品羊排"));
        rules.add(rule(90, "keyword", "快手菜", "", "北疆羊肉", "combo", "meat", "只算括号里的肉重，配菜不计入"));
        rules.add(rule(91, "keyword", "肉蔬套餐", "", "北疆羊肉", "combo", "meat", "只算送菜前面的肉重"));
        rules.add(rule(92, "keyword", "配菜", "", "北疆羊肉", "combo", "meat", "有配菜时按组合，克重取肉重"));
        rules.add(rule(100, "keyword", "蔬菜", "套餐", "果蔬", "produce", "none", "纯蔬菜不计提"));
        rules.add(rule(101, "keyword", "萝卜", "", "果蔬", "produce", "none", "纯蔬菜不计提"));
        rules.add(rule(102, "keyword", "洋葱", "", "果蔬", "produce", "none", "纯蔬菜不计提"));
        rules.add(rule(110, "meat", "", "", "北疆羊肉", "cold", "meat",
                "现切、涮片、卷、临时链接里的肉。精品卷没写克重按 240 克，涮片按 200 克。带娃娃菜时改为组合"));
        return List.copyOf(rules);
    }

    /**
     * 销售明细上已经记下的标准品名和分类。分类改成熟食、果蔬、其他时不再计提。
     */
    public static Hit fromMaintained(String standardName, String category, String product, String spec,
                                     List<ProductRule> standards) {
        String name = standardName == null ? "" : standardName.trim();
        String given = category == null ? "" : category.trim();
        if (name.isEmpty() && given.isEmpty()) {
            return new Hit(null, null);
        }
        if (name.contains("+")) {
            BigDecimal sum = BigDecimal.ZERO;
            boolean any = false;
            for (String part : name.split("\\+")) {
                ProductRule found = find(standards, part.trim());
                if (found != null) {
                    sum = sum.add(found.amount());
                    any = true;
                }
            }
            if (any) {
                String cat = given.isEmpty() ? "premium" : given;
                return new Hit(new ProductRule(name, cat, sum, "piece", !blocked(cat)), null);
            }
        }
        ProductRule standard = find(standards, name);
        String cat = given.isEmpty() ? (standard == null ? "" : standard.category()) : given;
        if (standard != null) {
            BigDecimal grams = "kg".equals(standard.unit())
                    ? AnchorCommissionCalculator.meatGrams(product, spec) : null;
            return new Hit(new ProductRule(standard.keyword(), cat, standard.amount(), standard.unit(),
                    standard.accrue() && !blocked(cat), standard.gramWeight()), grams);
        }
        if (blocked(cat) || !cat.isEmpty()) {
            String unit = "cold".equals(cat) || "combo".equals(cat) ? "kg" : "piece";
            BigDecimal grams = "kg".equals(unit) ? AnchorCommissionCalculator.meatGrams(product, spec) : null;
            return new Hit(new ProductRule(name, cat, BigDecimal.ZERO, unit, false), grams);
        }
        return new Hit(null, null);
    }

    public static Hit resolve(String product, String spec, String remark, List<MapRule> maps, List<ProductRule> standards) {
        if (maps == null || maps.isEmpty()) {
            return new Hit(null, null);
        }
        String raw = (product == null ? "" : product) + (spec == null ? "" : spec) + (remark == null ? "" : remark);
        String text = AnchorCommissionCalculator.normalizeName(raw);
        List<MapRule> ordered = maps.stream()
                .sorted(java.util.Comparator.comparingInt(MapRule::sortNo))
                .toList();
        for (MapRule map : ordered) {
            if (!allows(text, map)) {
                continue;
            }
            Hit hit = apply(product, spec, text, map, standards);
            if (hit != null) {
                return hit;
            }
        }
        return new Hit(null, null);
    }

    private static boolean allows(String text, MapRule map) {
        if (map.unlessKeyword != null && !map.unlessKeyword.isBlank()
                && text.contains(AnchorCommissionCalculator.normalizeName(map.unlessKeyword))) {
            return false;
        }
        return switch (map.kind == null ? "" : map.kind) {
            case "piece", "meat" -> true;
            case "keyword", "alias" -> map.keyword != null && !map.keyword.isBlank()
                    && text.contains(AnchorCommissionCalculator.normalizeName(map.keyword));
            default -> false;
        };
    }

    private static Hit apply(String product, String spec, String text, MapRule map, List<ProductRule> standards) {
        String kind = map.kind == null ? "" : map.kind;
        if ("piece".equals(kind)) {
            ProductRule bundled = AnchorCommissionCalculator.bundlePieces(product, spec, "", standards);
            return bundled == null ? null : new Hit(bundled, null);
        }
        if ("meat".equals(kind) && !rawCut(text, spec)) {
            return null;
        }
        String category = map.category == null ? "" : map.category;
        if ("meat".equals(kind) && (text.contains("娃娃菜") || text.contains("蔬菜") || text.contains("配菜"))) {
            category = "combo";
        }
        String standardName = map.standardName == null ? "" : map.standardName;
        ProductRule standard = find(standards, standardName);
        BigDecimal grams = "meat".equals(map.gramMode) ? AnchorCommissionCalculator.meatGrams(product, spec) : null;
        if (standard != null) {
            ProductRule rule = new ProductRule(standard.keyword(), category.isBlank() ? standard.category() : category,
                    standard.amount(), standard.unit(), standard.accrue(), standard.gramWeight());
            return new Hit(rule, grams);
        }
        boolean accrue = !("cooked".equals(category) || "produce".equals(category) || "other".equals(category));
        String unit = "meat".equals(map.gramMode) ? "kg" : "piece";
        return new Hit(new ProductRule(standardName, category, BigDecimal.ZERO, unit, accrue), grams);
    }

    private static boolean rawCut(String text, String spec) {
        String specText = spec == null ? "" : spec;
        if (specText.contains("卷") || specText.contains("涮片") || specText.contains("公斤")) {
            return true;
        }
        return containsAny(text, "公斤", "kg", "克", "牛", "羊", "里脊", "肋排", "腩", "卷", "涮", "褐牛", "北疆", "冷鲜", "临时链接");
    }

    private static boolean containsAny(String text, String... keys) {
        for (String key : keys) {
            if (text.contains(key)) {
                return true;
            }
        }
        return false;
    }

    private static boolean blocked(String category) {
        return "cooked".equals(category) || "produce".equals(category) || "other".equals(category);
    }

    private static ProductRule find(List<ProductRule> standards, String name) {
        if (name == null || name.isBlank() || standards == null) {
            return null;
        }
        String wanted = AnchorCommissionCalculator.normalizeName(name);
        for (ProductRule rule : standards) {
            if (wanted.equals(AnchorCommissionCalculator.normalizeName(rule.keyword()))) {
                return rule;
            }
        }
        return null;
    }

    private static MapRule rule(int sortNo, String kind, String keyword, String unless, String standard, String category,
                                String gramMode, String remark) {
        return new MapRule(sortNo, kind, keyword, unless, standard, category, gramMode, remark);
    }
}
