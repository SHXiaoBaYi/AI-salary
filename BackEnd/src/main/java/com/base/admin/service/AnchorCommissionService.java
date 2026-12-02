package com.base.admin.service;

import com.base.admin.common.PageResult;
import com.base.admin.domain.dto.AncChannelSaveDTO;
import com.base.admin.domain.dto.AncPreviewDTO;
import com.base.admin.domain.dto.AncProductMapDTO;
import com.base.admin.domain.dto.AncProductMapQueryDTO;
import com.base.admin.domain.dto.AncProductRateDTO;
import com.base.admin.domain.dto.AncProductRateQueryDTO;
import com.base.admin.domain.dto.AncTierDTO;
import com.base.admin.domain.vo.AncChannelRuleVO;
import com.base.admin.domain.vo.AncPolicyVO;
import com.base.admin.domain.vo.AncPreviewVO;
import com.base.admin.domain.vo.AncProductMapVO;
import com.base.admin.domain.vo.AncProductRateVO;
import com.base.admin.domain.vo.AncTierVO;
import com.base.admin.exception.BusinessException;
import com.base.admin.service.AnchorCommissionCalculator.LineResult;
import com.base.admin.service.AnchorProductMaps.MapRule;
import com.base.admin.service.AnchorCommissionCalculator.ProductRule;
import com.base.admin.service.AnchorCommissionCalculator.Tier;
import com.base.admin.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.math.RoundingMode;
import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class AnchorCommissionService {

    private static final Set<String> CATEGORIES = Set.of("premium", "cold", "combo", "cooked", "produce", "other", "trial");
    private static final Set<String> MAP_KINDS = Set.of("keyword", "alias", "piece", "meat");
    private static final Set<String> GRAM_MODES = Set.of("meat", "piece", "none");
    private static final Set<String> UNITS = Set.of("piece", "kg");
    private static final BigDecimal MAX_GMV_RATE = BigDecimal.ONE;
    private static final BigDecimal MAX_FAN_RATE = new BigDecimal("1000");

    private final JdbcTemplate jdbc;

    public AncPolicyVO policy() {
        return AnchorCommissionPolicy.document();
    }

    public PageResult<AncProductRateVO> pageProducts(AncProductRateQueryDTO query) {
        int pageNum = query.getPageNum() == null || query.getPageNum() < 1 ? 1 : query.getPageNum();
        int pageSize = query.getPageSize() == null || query.getPageSize() < 1 ? 10 : Math.min(query.getPageSize(), 200);
        StringBuilder where = new StringBuilder(" WHERE is_active = 1");
        List<Object> args = new ArrayList<>();
        if (StringUtils.hasText(query.getProductName())) {
            where.append(" AND product_name LIKE ?");
            args.add("%" + query.getProductName().trim() + "%");
        }
        if (StringUtils.hasText(query.getCategory())) {
            where.append(" AND category = ?");
            args.add(query.getCategory().trim());
        }
        if (query.getStatus() != null) {
            where.append(" AND status = ?");
            args.add(query.getStatus());
        }
        Long total = jdbc.queryForObject("SELECT COUNT(1) FROM anc_product_rate" + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((pageNum - 1) * pageSize);
        List<AncProductRateVO> rows = jdbc.query("""
                SELECT id, sort_no, product_name, category, amount, unit, accrue, status, remark, gram_weight
                FROM anc_product_rate
                """ + where + " ORDER BY sort_no, id LIMIT ? OFFSET ?",
                (rs, row) -> mapProduct(rs.getLong("id"), rs.getInt("sort_no"), rs.getString("product_name"),
                        rs.getString("category"), rs.getBigDecimal("amount"), rs.getString("unit"),
                        rs.getInt("accrue"), rs.getInt("status"), rs.getString("remark"), rs.getBigDecimal("gram_weight")),
                pageArgs.toArray());
        return new PageResult<>(total == null ? 0 : total, rows);
    }

    @Transactional
    public void saveProduct(AncProductRateDTO dto) {
        String name = dto.getProductName().trim();
        String category = dto.getCategory().trim();
        String unit = dto.getUnit().trim();
        if (!CATEGORIES.contains(category)) {
            throw new BusinessException("商品分类不正确");
        }
        if (!UNITS.contains(unit)) {
            throw new BusinessException("计提单位只能是每件或每公斤");
        }
        int accrue = dto.getAccrue() == null
                ? ("cooked".equals(category) || "produce".equals(category) || "other".equals(category) || "trial".equals(category) ? 0 : 1)
                : dto.getAccrue();
        if (accrue != 0 && accrue != 1) {
            throw new BusinessException("是否计提只能是 0 或 1");
        }
        int status = dto.getStatus() == null ? 0 : dto.getStatus();
        if (status != 0 && status != 1) {
            throw new BusinessException("状态不正确");
        }
        int sortNo = dto.getSortNo() == null ? 0 : dto.getSortNo();
        BigDecimal amount = dto.getAmount().setScale(4, RoundingMode.HALF_UP);
        BigDecimal grams = dto.getGramWeight() == null ? null : dto.getGramWeight().setScale(2, RoundingMode.HALF_UP);
        if (grams != null && grams.signum() < 0) {
            throw new BusinessException("单件克重不能为负");
        }
        String remark = dto.getRemark() == null ? "" : dto.getRemark().trim();
        String user = currentUser();
        if (dto.getId() == null) {
            Integer exists = jdbc.queryForObject("""
                    SELECT COUNT(1) FROM anc_product_rate WHERE is_active = 1 AND product_name = ?
                    """, Integer.class, name);
            if (exists != null && exists > 0) {
                throw new BusinessException("品名已存在");
            }
            jdbc.update("""
                    INSERT INTO anc_product_rate
                      (sort_no, product_name, category, amount, unit, gram_weight, accrue, status, remark, create_by, is_active)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1)
                    """, sortNo, name, category, amount, unit, grams, accrue, status, remark, user);
            return;
        }
        Integer dup = jdbc.queryForObject("""
                SELECT COUNT(1) FROM anc_product_rate
                WHERE is_active = 1 AND product_name = ? AND id <> ?
                """, Integer.class, name, dto.getId());
        if (dup != null && dup > 0) {
            throw new BusinessException("品名已存在");
        }
        int rows = jdbc.update("""
                UPDATE anc_product_rate
                SET sort_no = ?, product_name = ?, category = ?, amount = ?, unit = ?, gram_weight = ?, accrue = ?,
                    status = ?, remark = ?, update_by = ?
                WHERE id = ? AND is_active = 1
                """, sortNo, name, category, amount, unit, grams, accrue, status, remark, user, dto.getId());
        if (rows == 0) {
            throw new BusinessException("提成标准不存在");
        }
    }

    @Transactional
    public void deleteProduct(Long id) {
        int rows = jdbc.update("""
                UPDATE anc_product_rate SET is_active = 0, update_by = ? WHERE id = ? AND is_active = 1
                """, currentUser(), id);
        if (rows == 0) {
            throw new BusinessException("提成标准不存在");
        }
    }

    public PageResult<AncProductMapVO> pageMaps(AncProductMapQueryDTO query) {
        int pageNum = query.getPageNum() == null || query.getPageNum() < 1 ? 1 : query.getPageNum();
        int pageSize = query.getPageSize() == null || query.getPageSize() < 1 ? 10 : Math.min(query.getPageSize(), 200);
        StringBuilder where = new StringBuilder(" WHERE is_active = 1");
        List<Object> args = new ArrayList<>();
        if (StringUtils.hasText(query.getKeyword())) {
            where.append(" AND (keyword LIKE ? OR standard_name LIKE ? OR remark LIKE ?)");
            String like = "%" + query.getKeyword().trim() + "%";
            args.add(like);
            args.add(like);
            args.add(like);
        }
        if (StringUtils.hasText(query.getCategory())) {
            where.append(" AND category = ?");
            args.add(query.getCategory().trim());
        }
        if (query.getStatus() != null) {
            where.append(" AND status = ?");
            args.add(query.getStatus());
        }
        Long total = jdbc.queryForObject("SELECT COUNT(1) FROM anc_product_map" + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((pageNum - 1) * pageSize);
        List<AncProductMapVO> rows = jdbc.query("""
                SELECT id, sort_no, rule_kind, keyword, unless_keyword, standard_name, category, gram_mode, status, remark
                FROM anc_product_map
                """ + where + " ORDER BY sort_no, id LIMIT ? OFFSET ?",
                (rs, row) -> mapRuleVo(rs), pageArgs.toArray());
        return new PageResult<>(total == null ? 0 : total, rows);
    }

    public List<MapRule> activeMaps() {
        return jdbc.query("""
                SELECT sort_no, rule_kind, keyword, unless_keyword, standard_name, category, gram_mode, remark
                FROM anc_product_map
                WHERE is_active = 1 AND status = 0
                ORDER BY sort_no, id
                """, (rs, row) -> new MapRule(rs.getInt("sort_no"), rs.getString("rule_kind"), rs.getString("keyword"),
                rs.getString("unless_keyword"), rs.getString("standard_name"), rs.getString("category"),
                rs.getString("gram_mode"), rs.getString("remark")));
    }

    @Transactional
    public void saveMap(AncProductMapDTO dto) {
        String kind = dto.getRuleKind() == null ? "" : dto.getRuleKind().trim();
        if (!MAP_KINDS.contains(kind)) {
            throw new BusinessException("规则类型不正确");
        }
        String gramMode = dto.getGramMode() == null ? "" : dto.getGramMode().trim();
        if (!GRAM_MODES.contains(gramMode)) {
            throw new BusinessException("克重算法不正确");
        }
        String category = dto.getCategory() == null ? "" : dto.getCategory().trim();
        if (!category.isEmpty() && !CATEGORIES.contains(category)) {
            throw new BusinessException("分类不正确");
        }
        String keyword = dto.getKeyword() == null ? "" : dto.getKeyword().trim();
        if (("keyword".equals(kind) || "alias".equals(kind)) && keyword.isEmpty()) {
            throw new BusinessException("请填写关键字");
        }
        int status = dto.getStatus() == null ? 0 : dto.getStatus();
        if (status != 0 && status != 1) {
            throw new BusinessException("状态不正确");
        }
        int sortNo = dto.getSortNo() == null ? 0 : dto.getSortNo();
        String unless = dto.getUnlessKeyword() == null ? "" : dto.getUnlessKeyword().trim();
        String standard = dto.getStandardName() == null ? "" : dto.getStandardName().trim();
        String remark = dto.getRemark() == null ? "" : dto.getRemark().trim();
        String user = currentUser();
        if (dto.getId() == null) {
            jdbc.update("""
                    INSERT INTO anc_product_map
                      (sort_no, rule_kind, keyword, unless_keyword, standard_name, category, gram_mode, status, remark, create_by, is_active)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1)
                    """, sortNo, kind, keyword, unless, standard, category, gramMode, status, remark, user);
            return;
        }
        int rows = jdbc.update("""
                UPDATE anc_product_map
                SET sort_no = ?, rule_kind = ?, keyword = ?, unless_keyword = ?, standard_name = ?, category = ?,
                    gram_mode = ?, status = ?, remark = ?, update_by = ?
                WHERE id = ? AND is_active = 1
                """, sortNo, kind, keyword, unless, standard, category, gramMode, status, remark, user, dto.getId());
        if (rows == 0) {
            throw new BusinessException("映射规则不存在");
        }
    }

    @Transactional
    public void deleteMap(Long id) {
        int rows = jdbc.update("""
                UPDATE anc_product_map SET is_active = 0, update_by = ? WHERE id = ? AND is_active = 1
                """, currentUser(), id);
        if (rows == 0) {
            throw new BusinessException("映射规则不存在");
        }
    }

    public List<AncChannelRuleVO> channels() {
        List<AncChannelRuleVO> channels = jdbc.query("""
                SELECT id, channel_code, channel_name, week_start, effective_from, effective_to, remark, status, sort_order
                FROM anc_channel_rule
                WHERE is_active = 1
                ORDER BY sort_order, id
                """, (rs, row) -> {
            AncChannelRuleVO vo = new AncChannelRuleVO();
            vo.setId(rs.getLong("id"));
            vo.setChannelCode(rs.getString("channel_code"));
            vo.setChannelName(rs.getString("channel_name"));
            vo.setWeekStart(rs.getInt("week_start"));
            vo.setWeekLabel(AnchorCommissionCalculator.weekLabel(vo.getWeekStart()));
            Date from = rs.getDate("effective_from");
            Date to = rs.getDate("effective_to");
            vo.setEffectiveFrom(from == null ? null : from.toLocalDate());
            vo.setEffectiveTo(to == null ? null : to.toLocalDate());
            vo.setRemark(rs.getString("remark"));
            vo.setStatus(rs.getInt("status"));
            vo.setSortOrder(rs.getInt("sort_order"));
            vo.setGmvTiers(List.of());
            vo.setFanTiers(List.of());
            return vo;
        });
        for (AncChannelRuleVO channel : channels) {
            List<AncTierVO> tiers = loadTiers(channel.getId());
            channel.setGmvTiers(tiers.stream().filter(item -> "gmv".equals(item.getTierType())).toList());
            channel.setFanTiers(tiers.stream().filter(item -> "fan".equals(item.getTierType())).toList());
        }
        return channels;
    }

    @Transactional
    public void saveChannel(AncChannelSaveDTO dto) {
        if (dto.getEffectiveFrom() != null && dto.getEffectiveTo() != null
                && dto.getEffectiveTo().isBefore(dto.getEffectiveFrom())) {
            throw new BusinessException("生效截止不能早于生效开始");
        }
        int status = dto.getStatus() == null ? 0 : dto.getStatus();
        if (status != 0 && status != 1) {
            throw new BusinessException("状态不正确");
        }
        List<Tier> gmv = toTiers(dto.getGmvTiers());
        List<Tier> fan = toTiers(dto.getFanTiers());
        try {
            AnchorCommissionCalculator.validateTiers(gmv, "业绩阶梯", MAX_GMV_RATE);
            AnchorCommissionCalculator.validateTiers(fan, "粉丝阶梯", MAX_FAN_RATE);
        } catch (IllegalArgumentException ex) {
            throw new BusinessException(ex.getMessage());
        }
        String user = currentUser();
        int rows = jdbc.update("""
                UPDATE anc_channel_rule
                SET channel_name = ?, week_start = ?, effective_from = ?, effective_to = ?, remark = ?, status = ?, update_by = ?
                WHERE id = ? AND is_active = 1
                """, dto.getChannelName().trim(), dto.getWeekStart(), toDate(dto.getEffectiveFrom()),
                toDate(dto.getEffectiveTo()), dto.getRemark() == null ? "" : dto.getRemark().trim(),
                status, user, dto.getId());
        if (rows == 0) {
            throw new BusinessException("渠道规则不存在");
        }
        jdbc.update("DELETE FROM anc_tier WHERE channel_id = ?", dto.getId());
        insertTiers(dto.getId(), "gmv", dto.getGmvTiers());
        insertTiers(dto.getId(), "fan", dto.getFanTiers());
    }

    public AncPreviewVO preview(AncPreviewDTO dto) {
        List<ProductRule> rules = jdbc.query("""
                SELECT product_name, category, amount, unit, accrue, gram_weight
                FROM anc_product_rate
                WHERE is_active = 1 AND status = 0
                """, (rs, row) -> new ProductRule(rs.getString("product_name"), rs.getString("category"),
                rs.getBigDecimal("amount"), rs.getString("unit"), rs.getInt("accrue") == 1,
                rs.getBigDecimal("gram_weight")));
        LineResult line = AnchorCommissionCalculator.calcLine(dto.getProductName(), dto.getSpec(), dto.getQty(),
                dto.getPayable(), dto.getFreight(), dto.getRefundAmount(), Boolean.TRUE.equals(dto.getRefundAgreed()),
                "", rules, activeMaps());
        List<String> notes = new ArrayList<>(line.notes());
        BigDecimal extra = AnchorCommissionCalculator.ZERO;
        BigDecimal fanPay = AnchorCommissionCalculator.ZERO;
        BigDecimal weekNet = dto.getWeekNetGmv();
        if (weekNet == null && line.netGmv() != null) {
            weekNet = line.netGmv();
            notes.add("未单独填写周净销售额，额外提成暂按本行净额试算");
        }
        if (StringUtils.hasText(dto.getChannelCode()) && (weekNet != null || dto.getFanCount() != null)) {
            AncChannelRuleVO channel = channels().stream()
                    .filter(item -> dto.getChannelCode().trim().equals(item.getChannelCode()))
                    .findFirst()
                    .orElseThrow(() -> new BusinessException("渠道不存在"));
            if (channel.getStatus() != null && channel.getStatus() != 0) {
                notes.add("该渠道已停用，额外提成和粉丝提成记 0");
            } else {
                if (weekNet != null) {
                    extra = AnchorCommissionCalculator.marginal(weekNet, toCalcTiers(channel.getGmvTiers()));
                }
                if (dto.getFanCount() != null) {
                    fanPay = AnchorCommissionCalculator.marginal(dto.getFanCount(), toCalcTiers(channel.getFanTiers()));
                }
            }
        } else if (!StringUtils.hasText(dto.getChannelCode()) && (weekNet != null || dto.getFanCount() != null)) {
            notes.add("未选渠道，只计算单品提成");
        }
        if (dto.getFanCount() == null) {
            notes.add("未填写新增粉丝，粉丝提成记 0");
        }
        if (weekNet == null) {
            notes.add("未填写销售额，额外提成记 0");
        }
        AncPreviewVO vo = new AncPreviewVO();
        vo.setMatchedProduct(line.keyword());
        vo.setCategoryLabel(line.categoryLabel());
        vo.setUnitLabel(line.unitLabel());
        vo.setGramsPerUnit(line.gramsPerUnit());
        vo.setTotalGrams(line.totalGrams());
        vo.setProductCommission(line.productCommission());
        vo.setLineNetGmv(line.netGmv());
        vo.setWeekNetGmv(weekNet);
        vo.setExtraCommission(extra);
        vo.setFanCommission(fanPay);
        vo.setTotal(line.productCommission().add(extra).add(fanPay).setScale(2, RoundingMode.HALF_UP));
        vo.setNotes(notes);
        return vo;
    }

    private List<AncTierVO> loadTiers(Long channelId) {
        return jdbc.query("""
                SELECT id, tier_type, lower_exclusive, upper_inclusive, rate, sort_no
                FROM anc_tier
                WHERE channel_id = ? AND is_active = 1
                ORDER BY tier_type, sort_no, lower_exclusive, id
                """, (rs, row) -> {
            AncTierVO vo = new AncTierVO();
            vo.setId(rs.getLong("id"));
            vo.setTierType(rs.getString("tier_type"));
            vo.setLowerExclusive(rs.getBigDecimal("lower_exclusive"));
            vo.setUpperInclusive(rs.getBigDecimal("upper_inclusive"));
            vo.setRate(rs.getBigDecimal("rate"));
            vo.setSortNo(rs.getInt("sort_no"));
            return vo;
        }, channelId);
    }

    private void insertTiers(Long channelId, String type, List<AncTierDTO> tiers) {
        int seq = 1;
        for (AncTierDTO tier : tiers) {
            jdbc.update("""
                    INSERT INTO anc_tier
                      (channel_id, tier_type, lower_exclusive, upper_inclusive, rate, sort_no, is_active)
                    VALUES (?, ?, ?, ?, ?, ?, 1)
                    """, channelId, type, tier.getLowerExclusive(), tier.getUpperInclusive(), tier.getRate(), seq++);
        }
    }

    private static List<Tier> toTiers(List<AncTierDTO> tiers) {
        List<Tier> rows = new ArrayList<>();
        for (AncTierDTO tier : tiers) {
            rows.add(new Tier(tier.getLowerExclusive(), tier.getUpperInclusive(), tier.getRate()));
        }
        return rows;
    }

    private static List<Tier> toCalcTiers(List<AncTierVO> tiers) {
        List<Tier> rows = new ArrayList<>();
        for (AncTierVO tier : tiers) {
            rows.add(new Tier(tier.getLowerExclusive(), tier.getUpperInclusive(), tier.getRate()));
        }
        return rows;
    }

    @Transactional
    public int ensureProductNames(java.util.Collection<String> names) {
        if (names == null || names.isEmpty()) {
            return 0;
        }
        Map<String, Long> existing = new HashMap<>();
        jdbc.query("SELECT id, product_name FROM anc_product_rate WHERE is_active = 1", rs -> {
            existing.putIfAbsent(AnchorCommissionCalculator.normalizeName(rs.getString("product_name")), rs.getLong("id"));
        });
        String user = currentUser();
        int inserted = 0;
        for (String raw : names) {
            if (!StringUtils.hasText(raw)) {
                continue;
            }
            String name = raw.trim();
            if (name.length() > 200) {
                name = name.substring(0, 200);
            }
            String key = AnchorCommissionCalculator.normalizeName(name);
            if (key.isEmpty() || existing.containsKey(key)) {
                continue;
            }
            jdbc.update("""
                    INSERT INTO anc_product_rate
                      (sort_no, product_name, category, amount, unit, gram_weight, accrue, status, remark, create_by, is_active)
                    VALUES (0, ?, 'other', 0, 'piece', NULL, 0, 0, '从销售明细或售后退款同步，待补提成标准和克重', ?, 1)
                    """, name, user);
            existing.put(key, 0L);
            inserted++;
        }
        return inserted;
    }

    public int syncProductNamesFromOrders() {
        List<String> names = new ArrayList<>();
        jdbc.query("""
                SELECT DISTINCT product_name FROM anc_sale_line WHERE is_active = 1 AND product_name <> ''
                UNION
                SELECT DISTINCT product_name FROM anc_refund WHERE is_active = 1 AND product_name <> ''
                """, rs -> {
            names.add(rs.getString("product_name"));
        });
        return ensureProductNames(names);
    }

    private static AncProductRateVO mapProduct(long id, int sortNo, String name, String category, BigDecimal amount,
                                                String unit, int accrue, int status, String remark, BigDecimal gramWeight) {
        AncProductRateVO vo = new AncProductRateVO();
        vo.setId(id);
        vo.setSortNo(sortNo);
        vo.setProductName(name);
        vo.setCategory(category);
        vo.setCategoryLabel(AnchorCommissionCalculator.categoryLabel(category));
        vo.setAmount(amount);
        vo.setUnit(unit);
        vo.setUnitLabel(AnchorCommissionCalculator.unitLabel(unit));
        vo.setAccrue(accrue);
        vo.setStatus(status);
        vo.setRemark(remark);
        vo.setGramWeight(gramWeight);
        return vo;
    }

    private static AncProductMapVO mapRuleVo(ResultSet rs) throws SQLException {
        AncProductMapVO vo = new AncProductMapVO();
        vo.setId(rs.getLong("id"));
        vo.setSortNo(rs.getInt("sort_no"));
        vo.setRuleKind(rs.getString("rule_kind"));
        vo.setRuleKindLabel(switch (vo.getRuleKind()) {
            case "keyword" -> "关键字";
            case "alias" -> "别名";
            case "piece" -> "标准品名";
            case "meat" -> "现切";
            default -> vo.getRuleKind();
        });
        vo.setKeyword(rs.getString("keyword"));
        vo.setUnlessKeyword(rs.getString("unless_keyword"));
        vo.setStandardName(rs.getString("standard_name"));
        vo.setCategory(rs.getString("category"));
        vo.setCategoryLabel(AnchorCommissionCalculator.categoryLabel(vo.getCategory()));
        vo.setGramMode(rs.getString("gram_mode"));
        vo.setGramModeLabel(switch (vo.getGramMode()) {
            case "meat" -> "肉重";
            case "piece" -> "按件";
            case "none" -> "不取克重";
            default -> vo.getGramMode();
        });
        vo.setStatus(rs.getInt("status"));
        vo.setRemark(rs.getString("remark"));
        return vo;
    }

    private static Date toDate(LocalDate date) {
        return date == null ? null : Date.valueOf(date);
    }

    private static String currentUser() {
        String name = SecurityUtils.getCurrentUsername();
        return StringUtils.hasText(name) ? name : "";
    }
}
