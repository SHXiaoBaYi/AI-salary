package com.base.admin.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 主播提成纯计算。阶梯按原表举例做累进：每一档只乘超出该档下限的部分。
 */
public final class AnchorCommissionCalculator {

    public static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    private static final BigDecimal THOUSAND = new BigDecimal("1000");
    private static final BigDecimal JIN = new BigDecimal("500");
    private static final Pattern WEIGHT = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(千克|公斤|kg|KG|Kg|克|g|G|斤)");
    private static final Pattern HALF_KG = Pattern.compile("半\\s*(千克|公斤|kg|KG|Kg)");
    private static final Pattern MEAT_MARK = Pattern.compile("肉\\s*(\\d+(?:\\.\\d+)?)\\s*(克|g|G)");
    private static final Pattern BOX_GRAMS = Pattern.compile("(\\d+)\\s*盒\\s*[（(]\\s*(\\d+(?:\\.\\d+)?)\\s*(g|克)");
    private static final Pattern CN_WEIGHT = Pattern.compile("([一二两三四五六七八九十])\\s*(千克|公斤|kg|KG|Kg|克|g|G|斤)");
    private static final Pattern MULT = Pattern.compile("[*xX×]\\s*(\\d+(?:\\.\\d+)?)");
    /** 分类词只在品名本身就是这个词时命中，避免「随机蔬菜」抢走肉蔬套餐。 */
    private static final Set<String> GENERIC = Set.of("蔬菜", "水果", "果蔬", "熟食", "组合");

    private AnchorCommissionCalculator() {
    }

    public record Tier(BigDecimal lowerExclusive, BigDecimal upperInclusive, BigDecimal rate) {
    }

    public record ProductRule(String keyword, String category, BigDecimal amount, String unit, boolean accrue,
                              BigDecimal gramWeight) {
        public ProductRule(String keyword, String category, BigDecimal amount, String unit, boolean accrue) {
            this(keyword, category, amount, unit, accrue, null);
        }
    }

    public record LineResult(
            String keyword,
            String category,
            String categoryLabel,
            String unit,
            String unitLabel,
            BigDecimal gramsPerUnit,
            BigDecimal totalGrams,
            BigDecimal productCommission,
            BigDecimal netGmv,
            boolean fullyRefunded,
            List<String> notes) {
    }

    /** 销售明细上的核算值。按件是件数，按重量是公斤。 */
    public record AccrueBasis(String unit, BigDecimal basis) {
    }

    public static BigDecimal marginal(BigDecimal amount, List<Tier> tiers) {
        if (amount == null || amount.signum() <= 0 || tiers == null || tiers.isEmpty()) {
            return ZERO;
        }
        BigDecimal result = BigDecimal.ZERO;
        for (Tier tier : tiers) {
            if (tier.lowerExclusive == null || tier.rate == null) {
                continue;
            }
            if (amount.compareTo(tier.lowerExclusive) <= 0) {
                continue;
            }
            BigDecimal top = tier.upperInclusive == null ? amount : amount.min(tier.upperInclusive);
            if (top.compareTo(tier.lowerExclusive) <= 0) {
                continue;
            }
            result = result.add(top.subtract(tier.lowerExclusive).multiply(tier.rate));
        }
        return result.setScale(2, RoundingMode.HALF_UP);
    }

    public static void validateTiers(List<Tier> tiers, String label, BigDecimal maxRate) {
        if (tiers == null || tiers.isEmpty()) {
            throw new IllegalArgumentException(label + "至少要有一档");
        }
        List<Tier> sorted = new ArrayList<>(tiers);
        sorted.sort(Comparator.comparing(Tier::lowerExclusive, Comparator.nullsLast(Comparator.naturalOrder())));
        boolean opened = false;
        BigDecimal previousUpper = null;
        for (Tier tier : sorted) {
            if (tier.lowerExclusive == null || tier.rate == null) {
                throw new IllegalArgumentException(label + "的下限和比例不能为空");
            }
            if (tier.lowerExclusive.signum() < 0 || tier.rate.signum() < 0 || tier.rate.compareTo(maxRate) > 0) {
                throw new IllegalArgumentException(label + "的下限或比例超出允许范围");
            }
            if (opened) {
                throw new IllegalArgumentException(label + "只有最后一档可以不填上限");
            }
            if (tier.upperInclusive == null) {
                opened = true;
            } else if (tier.upperInclusive.compareTo(tier.lowerExclusive) <= 0) {
                throw new IllegalArgumentException(label + "的上限必须大于下限");
            }
            if (previousUpper != null && tier.lowerExclusive.compareTo(previousUpper) < 0) {
                throw new IllegalArgumentException(label + "的档位不能重叠");
            }
            previousUpper = tier.upperInclusive;
        }
    }

    /**
     * 单品标准的品名写在选购商品或售后商品名称里即命中。去掉空白后按包含匹配，更长的品名优先。
     */
    public static ProductRule match(String productName, List<ProductRule> rules) {
        if (productName == null || productName.isBlank() || rules == null) {
            return null;
        }
        String name = normalizeName(productName);
        if (name.isEmpty()) {
            return null;
        }
        ProductRule best = null;
        int bestLength = -1;
        for (ProductRule rule : rules) {
            String keyword = normalizeName(rule.keyword());
            if (keyword.isEmpty() || keyword.length() <= bestLength) {
                continue;
            }
            boolean hit = GENERIC.contains(keyword) ? name.equals(keyword) : name.contains(keyword);
            if (!hit) {
                continue;
            }
            best = rule;
            bestLength = keyword.length();
        }
        return best;
    }

    /**
     * 按核算明细把一行销售归到单品标准。礼盒看标题里的品名；两个精品同时出现则按件相加；
     * 肉蔬套餐按组合公斤；同城现切、褐牛、北疆看规格和商家备注，归到冷鲜公斤；没有公斤数的火锅归熟食。
     */
    public static ProductRule classify(String productName, String spec, String remark, List<ProductRule> rules) {
        if (rules == null || rules.isEmpty()) {
            return null;
        }
        String title = normalizeName(productName);
        String specText = spec == null ? "" : spec;
        String note = remark == null ? "" : remark;
        String text = normalizeName(title + specText + note);
        if (text.contains("火锅") && sellingGrams(specText, note) == null) {
            ProductRule cooked = findRule(rules, "熟食");
            if (cooked != null) {
                return cooked;
            }
        }
        List<ProductRule> pieces = pieceHits(text, rules);
        if (pieces.size() >= 2) {
            BigDecimal sum = pieces.stream().map(rule -> rule.amount).reduce(BigDecimal.ZERO, BigDecimal::add);
            String joined = pieces.stream().map(ProductRule::keyword).reduce((left, right) -> left + "+" + right).orElse("组合");
            return new ProductRule(joined, "premium", sum, "piece", true);
        }
        if (title.contains("套餐") || title.contains("肉蔬")) {
            ProductRule cold = coldRule(rules);
            if (cold != null) {
                return new ProductRule("组合", "combo", cold.amount, "kg", true);
            }
        }
        ProductRule named = match(productName, rules);
        if (named != null) {
            return named;
        }
        if (freshCut(text) && sellingGrams(specText, note) != null) {
            return coldRule(rules);
        }
        return null;
    }

    /** 一行里出现的按件标准。两个及以上则金额相加，例如羊鲜鲜 + 胡杨鸽。 */
    public static ProductRule bundlePieces(String productName, String spec, String remark, List<ProductRule> rules) {
        if (rules == null || rules.isEmpty()) {
            return null;
        }
        String text = normalizeName((productName == null ? "" : productName)
                + (spec == null ? "" : spec) + (remark == null ? "" : remark));
        List<ProductRule> pieces = pieceHits(text, rules);
        if (pieces.size() >= 2) {
            BigDecimal sum = pieces.stream().map(rule -> rule.amount).reduce(BigDecimal.ZERO, BigDecimal::add);
            String joined = pieces.stream().map(ProductRule::keyword).reduce((left, right) -> left + "+" + right).orElse("组合");
            return new ProductRule(joined, "premium", sum, "piece", true);
        }
        if (pieces.size() == 1) {
            return pieces.get(0);
        }
        return null;
    }

    public static String normalizeName(String name) {
        if (name == null) {
            return "";
        }
        return name.replaceAll("[\\s\\u3000]+", "");
    }

    /**
     * 从商品规格解析单件克重。分号后面的销售重量优先，例如「500克左右/份;2kg」取 2000 克。
     * 「送」前面的是肉重，例如「1.5kg + 送 350g」取 1500 克。规格没有重量时再看商家备注里的公斤。
     */
    public static BigDecimal gramsPerUnit(String spec) {
        return sellingGrams(spec, null);
    }

    public static BigDecimal sellingGrams(String spec, String remark) {
        String text = spec == null ? "" : spec;
        int gift = text.indexOf('送');
        if (gift > 0) {
            BigDecimal meat = firstWeight(text.substring(0, gift));
            if (meat != null) {
                return meat;
            }
        }
        int semi = text.lastIndexOf(';');
        if (semi >= 0) {
            BigDecimal tail = firstWeight(text.substring(semi + 1));
            if (tail != null) {
                return tail;
            }
            BigDecimal head = firstWeight(text.substring(0, semi));
            if (head != null) {
                return head;
            }
        }
        BigDecimal fromSpec = firstWeight(text);
        if (fromSpec != null) {
            return fromSpec;
        }
        return firstWeight(remark);
    }

    /**
     * 映射表用的肉重。配菜、随送蔬菜不计入；临时链接和小巴依小羊/牛肉把多处肉重相加；
     * 规格写默认时从品名取公斤；精品卷没有写克重时按 240 克，涮片按 200 克。
     */
    public static BigDecimal meatGrams(String product, String spec) {
        String title = product == null ? "" : product;
        String specText = spec == null ? "" : spec;
        String all = stripThousands(title + " " + specText);
        if (all.contains("配菜")) {
            Matcher marked = MEAT_MARK.matcher(all);
            if (marked.find()) {
                return new BigDecimal(marked.group(1));
            }
        }
        int gift = all.indexOf('送');
        if (gift > 0) {
            BigDecimal before = firstWeight(all.substring(0, gift));
            if (before != null) {
                return before;
            }
        }
        if (title.contains("小巴依小羊") || title.contains("临时链接")) {
            BigDecimal sum = sumMeatSegments(all);
            if (sum != null) {
                return sum;
            }
        }
        BigDecimal fromSpec = specSellingGrams(specText);
        if (fromSpec != null) {
            return fromSpec;
        }
        BigDecimal fromTitle = firstWeight(stripThousands(title));
        if (fromTitle != null) {
            return fromTitle;
        }
        if (all.contains("精品牛肉卷") || all.contains("精品羊肉卷") || all.contains("原切羊肉卷")) {
            return new BigDecimal("240");
        }
        if (all.contains("涮片")) {
            return new BigDecimal("200");
        }
        return null;
    }

    public static BigDecimal netGmv(BigDecimal payable, BigDecimal freight, BigDecimal refund) {
        BigDecimal net = nz(payable).subtract(nz(freight)).subtract(nz(refund));
        if (net.signum() < 0) {
            return ZERO;
        }
        return net.setScale(2, RoundingMode.HALF_UP);
    }

    public static LineResult calcLine(String productName, String spec, BigDecimal qty, BigDecimal payable,
                                       BigDecimal freight, BigDecimal refund, boolean refundAgreed,
                                       List<ProductRule> rules) {
        return calcLine(productName, spec, qty, payable, freight, refund, refundAgreed, "", rules);
    }

    public static LineResult calcLine(String productName, String spec, BigDecimal qty, BigDecimal payable,
                                       BigDecimal freight, BigDecimal refund, boolean refundAgreed, String remark,
                                       List<ProductRule> rules) {
        return calcLine(productName, spec, qty, payable, freight, refund, refundAgreed, remark, rules, List.of());
    }

    public static LineResult calcLine(String productName, String spec, BigDecimal qty, BigDecimal payable,
                                       BigDecimal freight, BigDecimal refund, boolean refundAgreed, String remark,
                                       List<ProductRule> rules, List<AnchorProductMaps.MapRule> maps) {
        return calcLine(productName, spec, qty, payable, freight, refund, refundAgreed, remark, rules, maps,
                false, "", "");
    }

    /**
     * maintained 为 true 时，标准品名和分类以销售明细上保存的值为准，不再按选购商品重跑映射。
     */
    public static LineResult calcLine(String productName, String spec, BigDecimal qty, BigDecimal payable,
                                       BigDecimal freight, BigDecimal refund, boolean refundAgreed, String remark,
                                       List<ProductRule> rules, List<AnchorProductMaps.MapRule> maps,
                                       boolean maintained, String standardName, String category) {
        return calcLine(productName, spec, qty, payable, freight, refund, refundAgreed, remark, rules, maps,
                maintained, standardName, category, "", null);
    }

    /**
     * 销售明细已经绑定核算维度时，按件用绑定的件数，按重量用绑定的公斤，不再改用单品标准上的单位或规格克重。
     */
    public static LineResult calcLine(String productName, String spec, BigDecimal qty, BigDecimal payable,
                                       BigDecimal freight, BigDecimal refund, boolean refundAgreed, String remark,
                                       List<ProductRule> rules, List<AnchorProductMaps.MapRule> maps,
                                       boolean maintained, String standardName, String category,
                                       String boundUnit, BigDecimal boundBasis) {
        List<String> notes = new ArrayList<>();
        BigDecimal quantity = qty == null ? BigDecimal.ONE : qty;
        ProductRule rule;
        BigDecimal grams;
        if (maintained) {
            AnchorProductMaps.Hit hit = AnchorProductMaps.fromMaintained(standardName, category, productName, spec, rules);
            rule = hit.rule();
            grams = hit.grams();
        } else if (maps != null && !maps.isEmpty()) {
            AnchorProductMaps.Hit hit = AnchorProductMaps.resolve(productName, spec, remark, maps, rules);
            rule = hit.rule();
            grams = hit.grams();
        } else {
            rule = classify(productName, spec, remark, rules);
            grams = sellingGrams(spec, remark);
        }
        if (rule != null && rule.gramWeight() != null && rule.gramWeight().signum() > 0) {
            grams = rule.gramWeight();
        }
        boolean boundPiece = "piece".equals(boundUnit);
        boolean boundKg = "kg".equals(boundUnit);
        String unit = boundPiece || boundKg ? boundUnit : (rule == null ? "" : rule.unit);
        BigDecimal pieces = boundPiece && boundBasis != null ? boundBasis : quantity;
        boolean moneyGiven = payable != null || freight != null || refund != null;
        BigDecimal net = moneyGiven ? netGmv(payable, freight, refund) : null;
        boolean fullRefund = moneyGiven && refundAgreed && fullyRefunded(payable, freight, refund);
        BigDecimal product = ZERO;
        if (rule == null) {
            notes.add("选购商品未命中提成标准，单品提成记 0");
        } else if (!rule.accrue) {
            notes.add(categoryLabel(rule.category) + "不核算提成");
        } else if (fullRefund) {
            notes.add("售后已同意退款，且退商品金额覆盖应付金额减运费，该子订单单品提成记 0");
        } else if (boundKg && (boundBasis == null || boundBasis.signum() <= 0)) {
            notes.add("按重量核算，销售明细没有核算重量，单品提成记 0");
        } else if (!boundKg && pieces.signum() <= 0) {
            notes.add("商品数量小于等于 0，单品提成记 0");
        } else if ("piece".equals(unit)) {
            product = rule.amount.multiply(pieces).setScale(2, RoundingMode.HALF_UP);
            notes.add(boundPiece ? "按销售明细的核算件数：标准 × 核算值" : "按件：标准 × 数量。精品不再另计冷鲜提成");
        } else if ("kg".equals(unit)) {
            if (boundKg) {
                product = rule.amount.multiply(boundBasis).setScale(2, RoundingMode.HALF_UP);
                notes.add("按销售明细的核算重量：标准 × 公斤");
            } else if (grams == null) {
                notes.add("冷鲜或组合按公斤计提，规格中没有克重，单品提成记 0");
            } else {
                BigDecimal totalGrams = grams.multiply(quantity);
                product = rule.amount.multiply(totalGrams).divide(THOUSAND, 2, RoundingMode.HALF_UP);
                notes.add("按公斤：销售总克重 / 1000 × 标准");
            }
            if (rule.amount.signum() == 0) {
                notes.add("这一档标准是 0。组合系列原表没有单价，配上标准后才会出数");
            }
        } else {
            notes.add("未知计提单位，单品提成记 0");
        }
        if (moneyGiven && refundAgreed && !fullRefund && nz(refund).signum() > 0) {
            notes.add("部分退款不改按件或按公斤的单品提成，退款只从周净销售额里扣除");
        }
        BigDecimal shownGrams = grams;
        BigDecimal totalGrams = grams == null ? null : grams.multiply(quantity.signum() > 0 ? quantity : BigDecimal.ZERO);
        if (boundKg && boundBasis != null) {
            totalGrams = boundBasis.multiply(THOUSAND);
            shownGrams = quantity.signum() > 0
                    ? totalGrams.divide(quantity, 2, RoundingMode.HALF_UP)
                    : totalGrams;
        }
        return new LineResult(
                rule == null ? "" : rule.keyword,
                rule == null ? "" : rule.category,
                rule == null ? "" : categoryLabel(rule.category),
                unit == null ? "" : unit,
                unitLabel(unit),
                shownGrams,
                totalGrams,
                product,
                net,
                fullRefund,
                List.copyOf(notes));
    }

    /** 从命中的标准抽出核算维度。按件取件数，按重量把单件克重乘数量换成公斤。 */
    public static AccrueBasis accrueBasis(ProductRule rule, BigDecimal parsedGrams, BigDecimal qty) {
        if (rule == null || rule.unit == null) {
            return new AccrueBasis("", null);
        }
        BigDecimal grams = parsedGrams;
        if (rule.gramWeight() != null && rule.gramWeight().signum() > 0) {
            grams = rule.gramWeight();
        }
        BigDecimal quantity = qty == null ? BigDecimal.ONE : qty;
        if ("piece".equals(rule.unit)) {
            return new AccrueBasis("piece", quantity.setScale(2, RoundingMode.HALF_UP));
        }
        if ("kg".equals(rule.unit)) {
            if (grams == null || quantity.signum() <= 0) {
                return new AccrueBasis("kg", null);
            }
            return new AccrueBasis("kg", grams.multiply(quantity).divide(THOUSAND, 6, RoundingMode.HALF_UP));
        }
        return new AccrueBasis("", null);
    }

    public static boolean fullyRefunded(BigDecimal payable, BigDecimal freight, BigDecimal refund) {
        if (refund == null || refund.signum() <= 0) {
            return false;
        }
        BigDecimal goods = nz(payable).subtract(nz(freight));
        if (goods.signum() <= 0) {
            return true;
        }
        return refund.compareTo(goods) >= 0;
    }

    /** 周起始星期：1 周一 … 7 周日。返回该日期所在周的第一天。 */
    public static LocalDate periodStart(LocalDate date, int weekStart) {
        int start = Math.min(7, Math.max(1, weekStart));
        int delta = (date.getDayOfWeek().getValue() - start + 7) % 7;
        return date.minusDays(delta);
    }

    public static String categoryLabel(String category) {
        if (category == null) {
            return "";
        }
        return switch (category) {
            case "premium" -> "精品系列";
            case "cold" -> "冷鲜系列";
            case "combo" -> "组合系列";
            case "cooked" -> "熟食系列";
            case "produce" -> "果蔬系列";
            case "other" -> "其他";
            case "trial" -> "试播";
            default -> category;
        };
    }

    public static String unitLabel(String unit) {
        if ("kg".equals(unit)) {
            return "每公斤";
        }
        if ("piece".equals(unit)) {
            return "每件";
        }
        return unit == null ? "" : unit;
    }

    public static String accrueUnitLabel(String unit) {
        if ("kg".equals(unit)) {
            return "按重量";
        }
        if ("piece".equals(unit)) {
            return "按件";
        }
        return "";
    }

    public static String weekLabel(int weekStart) {
        String[] names = {"", "周一", "周二", "周三", "周四", "周五", "周六", "周日"};
        int start = Math.min(7, Math.max(1, weekStart));
        int end = start == 1 ? 7 : start - 1;
        return names[start] + "至" + names[end];
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private static List<ProductRule> pieceHits(String text, List<ProductRule> rules) {
        List<ProductRule> hits = new ArrayList<>();
        for (ProductRule rule : rules) {
            if (!"piece".equals(rule.unit) || !rule.accrue) {
                continue;
            }
            String keyword = normalizeName(rule.keyword());
            if (keyword.length() < 2 || GENERIC.contains(keyword) || !text.contains(keyword)) {
                continue;
            }
            hits.add(rule);
        }
        hits.sort(Comparator.comparingInt((ProductRule rule) -> normalizeName(rule.keyword()).length()).reversed());
        List<ProductRule> kept = new ArrayList<>();
        for (ProductRule rule : hits) {
            String keyword = normalizeName(rule.keyword());
            boolean covered = kept.stream().anyMatch(item -> normalizeName(item.keyword()).contains(keyword));
            if (!covered) {
                kept.add(rule);
            }
        }
        kept.sort(Comparator.comparing(ProductRule::keyword));
        return kept;
    }

    private static ProductRule findRule(List<ProductRule> rules, String keyword) {
        String wanted = normalizeName(keyword);
        for (ProductRule rule : rules) {
            if (wanted.equals(normalizeName(rule.keyword()))) {
                return rule;
            }
        }
        return null;
    }

    private static ProductRule coldRule(List<ProductRule> rules) {
        ProductRule cold = findRule(rules, "冷鲜羊肉");
        return cold != null ? cold : findRule(rules, "北疆羊肉");
    }

    private static boolean freshCut(String text) {
        return text.contains("乌市同城") || text.contains("同城") || text.contains("褐牛") || text.contains("北疆")
                || text.contains("牛肋排") || text.contains("牛腩") || text.contains("牛里脊") || text.contains("牛后腿")
                || text.contains("羊排") || text.contains("羊蝎子") || text.contains("里脊");
    }

    private static BigDecimal specSellingGrams(String spec) {
        if (spec == null || spec.isBlank() || "默认".equals(spec)) {
            return null;
        }
        int semi = spec.lastIndexOf(';');
        if (semi >= 0) {
            BigDecimal tail = firstWeight(spec.substring(semi + 1));
            if (tail != null) {
                return tail;
            }
            BigDecimal head = firstWeight(spec.substring(0, semi));
            if (head != null) {
                return head;
            }
        }
        if (spec.contains("打理方式")) {
            return null;
        }
        return firstWeight(spec);
    }

    private static BigDecimal sumMeatSegments(String text) {
        BigDecimal sum = BigDecimal.ZERO;
        int hits = 0;
        for (String part : text.split("[；;，,]")) {
            if (part.contains("菜") && !part.contains("肉") && !part.contains("牛") && !part.contains("羊")) {
                continue;
            }
            BigDecimal box = boxGrams(part);
            BigDecimal weight = box != null ? box : allWeights(part);
            if (weight != null) {
                sum = sum.add(weight);
                hits++;
            }
        }
        return hits == 0 ? null : sum;
    }

    private static BigDecimal boxGrams(String text) {
        Matcher box = BOX_GRAMS.matcher(text);
        if (!box.find()) {
            return null;
        }
        return new BigDecimal(box.group(2)).multiply(new BigDecimal(box.group(1)));
    }

    private static BigDecimal allWeights(String text) {
        BigDecimal sum = BigDecimal.ZERO;
        int hits = 0;
        Matcher half = HALF_KG.matcher(text);
        while (half.find()) {
            sum = sum.add(new BigDecimal("500"));
            hits++;
        }
        Matcher digit = WEIGHT.matcher(text);
        while (digit.find()) {
            sum = sum.add(weightToGrams(new BigDecimal(digit.group(1)), digit.group(2)));
            hits++;
        }
        return hits == 0 ? null : sum;
    }

    private static BigDecimal weightToGrams(BigDecimal value, String unit) {
        return switch (unit) {
            case "千克", "公斤", "kg", "KG", "Kg" -> value.multiply(THOUSAND);
            case "斤" -> value.multiply(JIN);
            default -> value;
        };
    }

    private static String stripThousands(String text) {
        return text == null ? "" : text.replaceAll("(?<=\\d),(?=\\d)", "");
    }

    private static BigDecimal firstWeight(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        Matcher digit = WEIGHT.matcher(text);
        Matcher chinese = CN_WEIGHT.matcher(text);
        boolean hasDigit = digit.find();
        boolean hasChinese = chinese.find();
        if (!hasDigit && !hasChinese) {
            return null;
        }
        boolean useChinese = hasChinese && (!hasDigit || chinese.start() < digit.start());
        BigDecimal value;
        String unit;
        int end;
        if (useChinese) {
            value = BigDecimal.valueOf(cnValue(chinese.group(1)));
            unit = chinese.group(2);
            end = chinese.end();
        } else {
            value = new BigDecimal(digit.group(1));
            unit = digit.group(2);
            end = digit.end();
        }
        BigDecimal grams = switch (unit) {
            case "千克", "公斤", "kg", "KG", "Kg" -> value.multiply(THOUSAND);
            case "斤" -> value.multiply(JIN);
            default -> value;
        };
        String rest = text.substring(end);
        Matcher mult = MULT.matcher(rest);
        if (mult.find()) {
            String between = rest.substring(0, mult.start());
            if (!WEIGHT.matcher(between).find() && !CN_WEIGHT.matcher(between).find()
                    && between.replaceAll("[\\s*xX×]", "").isEmpty()) {
                grams = grams.multiply(new BigDecimal(mult.group(1)));
            }
        }
        return grams;
    }

    private static int cnValue(String token) {
        if ("十".equals(token)) {
            return 10;
        }
        int index = "一二两三四五六七八九".indexOf(token);
        if (index < 0) {
            return 0;
        }
        return new int[]{1, 2, 2, 3, 4, 5, 6, 7, 8, 9}[index];
    }
}
