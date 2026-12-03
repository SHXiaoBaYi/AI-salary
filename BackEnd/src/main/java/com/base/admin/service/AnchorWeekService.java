package com.base.admin.service;

import com.base.admin.common.PageResult;
import com.base.admin.domain.dto.AncWeekLineQueryDTO;
import com.base.admin.domain.dto.AncWeekQueryDTO;
import com.base.admin.domain.vo.AncChannelRuleVO;
import com.base.admin.domain.vo.AncWeekLineVO;
import com.base.admin.domain.vo.AncWeekResultVO;
import com.base.admin.domain.vo.AncWeekResultVO.AncWeekBillVO;
import com.base.admin.domain.vo.AncWeekResultVO.AncWeekChannelVO;
import com.base.admin.domain.vo.AncWeekResultVO.AncWeekUnmatchedVO;
import com.base.admin.exception.BusinessException;
import com.base.admin.service.AnchorCommissionCalculator.LineResult;
import com.base.admin.service.AnchorProductMaps.MapRule;
import com.base.admin.service.AnchorCommissionCalculator.ProductRule;
import com.base.admin.service.AnchorCommissionCalculator.Tier;
import com.base.admin.service.AnchorWeekCalculator.Attribution;
import com.base.admin.service.AnchorWeekCalculator.FanUse;
import com.base.admin.service.AnchorWeekCalculator.Session;
import com.base.admin.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class AnchorWeekService {

    private static final int UNMATCHED_LIMIT = 100;

    private final JdbcTemplate jdbc;
    private final AnchorCommissionService anchorCommissionService;
    private final AnchorPeriodLock periodLock;

    public AncWeekResultVO list(AncWeekQueryDTO query) {
        LocalDate day = query.getWeekDate() == null ? LocalDate.now() : query.getWeekDate();
        AncWeekResultVO result = new AncWeekResultVO();
        result.setWeekDate(day);
        List<AncWeekChannelVO> channels = new ArrayList<>();
        for (AncChannelRuleVO channel : selected(query.getChannelCode())) {
            LocalDate start = AnchorCommissionCalculator.periodStart(day, channel.getWeekStart());
            AncWeekChannelVO vo = shell(channel, start);
            vo.setBills(loadBills(start, channel.getChannelCode()));
            attachClose(vo, start, channel.getChannelCode());
            vo.setUnmatchedCount(0);
            vo.setUnmatched(List.of());
            channels.add(vo);
        }
        result.setUnmatchedCount(0);
        result.setUnmatched(List.of());
        result.setChannels(channels);
        return result;
    }

    @Transactional
    public AncWeekResultVO settle(AncWeekQueryDTO query) {
        LocalDate day = query.getWeekDate() == null ? LocalDate.now() : query.getWeekDate();
        List<AncChannelRuleVO> chosen = selected(query.getChannelCode());
        boolean named = StringUtils.hasText(query.getChannelCode());
        List<AncChannelRuleVO> open = new ArrayList<>();
        for (AncChannelRuleVO channel : chosen) {
            LocalDate start = AnchorCommissionCalculator.periodStart(day, channel.getWeekStart());
            if (periodLock.paid(start, channel.getChannelCode())) {
                if (named) {
                    throw new BusinessException(channel.getChannelName() + "这一周提成已发放，不能重新核算");
                }
                continue;
            }
            open.add(channel);
        }
        if (open.isEmpty()) {
            throw new BusinessException("这一周提成已发放，不能重新核算");
        }
        List<ProductRule> rules = loadRules();
        List<MapRule> maps = loadMaps();
        Map<Long, String> anchorNames = loadAnchorNames();
        AncWeekResultVO result = new AncWeekResultVO();
        result.setWeekDate(day);
        UnmatchedBag unmatched = new UnmatchedBag();
        List<AncWeekChannelVO> channels = new ArrayList<>();
        for (AncChannelRuleVO channel : open) {
            channels.add(settleChannel(channel, day, rules, maps, anchorNames, unmatched));
        }
        result.setUnmatchedCount(unmatched.count);
        result.setUnmatched(unmatched.rows);
        result.setChannels(channels);
        return result;
    }

    private AncWeekChannelVO settleChannel(AncChannelRuleVO channel, LocalDate day, List<ProductRule> rules,
                                            List<MapRule> maps,
                                            Map<Long, String> anchorNames, UnmatchedBag unmatchedBag) {
        LocalDate start = AnchorCommissionCalculator.periodStart(day, channel.getWeekStart());
        LocalDate end = start.plusDays(6);
        LocalDateTime from = start.atStartOfDay();
        LocalDateTime to = end.plusDays(1).atStartOfDay();
        List<SaleRow> sales = loadSales(from, to);
        Map<String, BigDecimal> refunds = agreedRefunds(sales.stream().map(SaleRow::subOrderNo).distinct().toList());
        List<Session> sessions = widenByLiveEnd(loadSessions(from, to), loadLiveEnds(from, to));
        Map<LocalDateTime, Integer> rawFans = loadRawFans(from, to);
        Map<Long, Integer> menuFans = loadMenuFans(from, to);
        Map<Long, Integer> liveFans = loadLiveFans(from, to);
        boolean tiersApply = tiersApply(channel, start, end);

        Map<Long, MutableBill> bills = new LinkedHashMap<>();
        List<LineSnap> snaps = new ArrayList<>();
        for (SaleRow sale : sales) {
            Attribution attribution = AnchorWeekCalculator.attribute(sale.payTime, sale.channelCode, sessions);
            if (attribution.anchorId() <= 0) {
                unmatchedBag.add(sale);
                continue;
            }
            if (!channel.getChannelCode().equals(attribution.channelCode())) {
                continue;
            }
            BigDecimal refund = refunds.get(sale.subOrderNo);
            boolean agreed;
            BigDecimal refundAmount;
            if (refund != null) {
                agreed = true;
                refundAmount = refund;
            } else if (AnchorWeekCalculator.saleRefunded(sale.afterSaleStatus)) {
                agreed = true;
                if (sale.refundAmount != null && sale.refundAmount.signum() > 0) {
                    refundAmount = sale.refundAmount;
                } else {
                    BigDecimal goods = (sale.payable == null ? BigDecimal.ZERO : sale.payable)
                            .subtract(sale.freight == null ? BigDecimal.ZERO : sale.freight);
                    refundAmount = goods.signum() > 0 ? goods : BigDecimal.ZERO;
                }
            } else {
                agreed = false;
                refundAmount = BigDecimal.ZERO;
            }
            boolean maintained = sale.mapLocked
                    || StringUtils.hasText(sale.standardName)
                    || StringUtils.hasText(sale.category);
            LineResult line = AnchorCommissionCalculator.calcLine(sale.productName, sale.spec, sale.qty,
                    sale.payable, sale.freight, refundAmount, agreed, sale.remark, rules, maps,
                    maintained, sale.standardName, sale.category, sale.accrueUnit, sale.accrueBasis);
            MutableBill bill = bills.computeIfAbsent(attribution.anchorId(), id -> new MutableBill());
            bill.orders++;
            bill.product = bill.product.add(line.productCommission());
            bill.net = bill.net.add(line.netGmv() == null ? BigDecimal.ZERO : line.netGmv());
            snaps.add(new LineSnap(sale.subOrderNo, sale.payTime, attribution.anchorId(), sale.productName, sale.spec,
                    line.keyword(), line.category(), sale.qty, sale.payable, sale.freight, refundAmount,
                    line.netGmv(), line.productCommission()));
        }

        List<Session> fanSessions = sessions.stream()
                .filter(item -> channel.getChannelCode().equals(item.channelCode()))
                .filter(item -> !item.start().isBefore(from) && item.start().isBefore(to))
                .toList();
        Map<Long, FanAcc> fans = new HashMap<>();
        for (Session session : fanSessions) {
            Integer menu = menuFans.get(session.id());
            Integer live = liveFans.get(session.id());
            int raw = menu != null ? menu : live != null ? live : rawFans.getOrDefault(session.start(), 0);
            FanUse use = AnchorWeekCalculator.fansForSession(raw, session.summaryFanCount(), session.confirmedFanCount());
            FanAcc acc = fans.computeIfAbsent(session.anchorId(), id -> new FanAcc());
            acc.raw += use.raw();
            acc.used += use.used();
            if (use.summary() != null) {
                acc.hasSummary = true;
                acc.summary += use.summary();
            }
            acc.mismatch = acc.mismatch || use.mismatch();
            acc.pending = acc.pending || use.pending();
            bills.computeIfAbsent(session.anchorId(), id -> new MutableBill());
        }

        List<AncWeekBillVO> saved = new ArrayList<>();
        Set<Long> kept = new HashSet<>();
        String user = currentUser();
        for (Map.Entry<Long, MutableBill> entry : bills.entrySet()) {
            Long anchorId = entry.getKey();
            MutableBill bill = entry.getValue();
            FanAcc fan = fans.getOrDefault(anchorId, new FanAcc());
            BigDecimal extra = tiersApply
                    ? AnchorCommissionCalculator.marginal(bill.net, toTiers(channel.getGmvTiers()))
                    : AnchorCommissionCalculator.ZERO;
            BigDecimal fanPay = tiersApply
                    ? AnchorCommissionCalculator.marginal(BigDecimal.valueOf(fan.used), toTiers(channel.getFanTiers()))
                    : AnchorCommissionCalculator.ZERO;
            BigDecimal total = bill.product.add(extra).add(fanPay).setScale(2, RoundingMode.HALF_UP);
            String remark = remark(fan, tiersApply);
            upsert(start, end, channel.getChannelCode(), anchorId, bill, fan, extra, fanPay, total, remark, user);
            kept.add(anchorId);
            saved.add(toVo(anchorId, anchorNames.getOrDefault(anchorId, ""), bill, fan, extra, fanPay, total, remark));
        }
        deactivateMissing(start, channel.getChannelCode(), kept, user);
        replaceLines(start, channel.getChannelCode(), snaps);
        markCalculated(start, end, channel.getChannelCode(), user);
        saved.sort(Comparator.comparing(AncWeekBillVO::getAnchorName, Comparator.nullsLast(String::compareTo)));
        AncWeekChannelVO vo = shell(channel, start);
        vo.setPayStatus(1);
        vo.setUnmatchedCount(0);
        vo.setUnmatched(List.of());
        vo.setBills(saved);
        return vo;
    }

    @Transactional
    public AncWeekResultVO pay(AncWeekQueryDTO query) {
        if (!StringUtils.hasText(query.getChannelCode())) {
            throw new BusinessException("请选择要发放的渠道");
        }
        LocalDate day = query.getWeekDate() == null ? LocalDate.now() : query.getWeekDate();
        AncChannelRuleVO channel = selected(query.getChannelCode()).get(0);
        LocalDate start = AnchorCommissionCalculator.periodStart(day, channel.getWeekStart());
        LocalDate end = start.plusDays(6);
        if (periodLock.paid(start, channel.getChannelCode())) {
            throw new BusinessException(channel.getChannelName() + "这一周提成已经发放");
        }
        Integer bills = jdbc.queryForObject("""
                SELECT COUNT(1) FROM anc_week_bill
                WHERE is_active = 1 AND week_start = ? AND channel_code = ?
                """, Integer.class, java.sql.Date.valueOf(start), channel.getChannelCode());
        if (bills == null || bills == 0) {
            throw new BusinessException("这一周还没有核算结果");
        }
        String user = currentUser();
        int updated = jdbc.update("""
                UPDATE anc_week_close
                SET pay_status = 1, paid_by = ?, paid_time = NOW(), week_end = ?, update_by = ?, is_active = 1
                WHERE week_start = ? AND channel_code = ? AND pay_status = 0
                """, user, java.sql.Date.valueOf(end), user, java.sql.Date.valueOf(start), channel.getChannelCode());
        if (updated == 0) {
            jdbc.update("""
                    INSERT INTO anc_week_close
                      (week_start, week_end, channel_code, pay_status, paid_by, paid_time, create_by, is_active)
                    VALUES (?, ?, ?, 1, ?, NOW(), ?, 1)
                    """, java.sql.Date.valueOf(start), java.sql.Date.valueOf(end), channel.getChannelCode(), user, user);
        }
        return list(query);
    }

    public PageResult<AncWeekLineVO> lines(AncWeekLineQueryDTO query) {
        int pageNum = query.getPageNum() == null || query.getPageNum() < 1 ? 1 : query.getPageNum();
        int pageSize = query.getPageSize() == null || query.getPageSize() < 1 ? 10 : Math.min(query.getPageSize(), 200);
        LocalDate day = query.getWeekDate() == null ? LocalDate.now() : query.getWeekDate();
        StringBuilder where = new StringBuilder(" WHERE (1 = 0");
        List<Object> args = new ArrayList<>();
        for (AncChannelRuleVO channel : selected(query.getChannelCode())) {
            LocalDate start = AnchorCommissionCalculator.periodStart(day, channel.getWeekStart());
            where.append(" OR (l.week_start = ? AND l.channel_code = ?)");
            args.add(java.sql.Date.valueOf(start));
            args.add(channel.getChannelCode());
        }
        where.append(")");
        if (query.getAnchorId() != null) {
            where.append(" AND l.anchor_id = ?");
            args.add(query.getAnchorId());
        }
        String from = """
                FROM anc_week_line l
                LEFT JOIN anc_anchor a ON a.id = l.anchor_id
                """;
        Long total = jdbc.queryForObject("SELECT COUNT(1) " + from + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((pageNum - 1L) * pageSize);
        List<AncWeekLineVO> rows = jdbc.query("""
                SELECT l.channel_code, l.anchor_id, a.anchor_name, l.sub_order_no, l.pay_time, l.product_name, l.spec,
                       l.standard_name, l.category, l.qty, l.net_amount, l.product_commission
                """ + from + where + " ORDER BY l.pay_time DESC, l.id DESC LIMIT ? OFFSET ?",
                (rs, row) -> {
                    AncWeekLineVO vo = new AncWeekLineVO();
                    vo.setChannelCode(rs.getString("channel_code"));
                    vo.setChannelLabel(channelLabel(vo.getChannelCode()));
                    vo.setAnchorId(rs.getLong("anchor_id"));
                    vo.setAnchorName(rs.getString("anchor_name"));
                    vo.setSubOrderNo(rs.getString("sub_order_no"));
                    Timestamp payTime = rs.getTimestamp("pay_time");
                    vo.setPayTime(payTime == null ? null : payTime.toLocalDateTime());
                    vo.setProductName(rs.getString("product_name"));
                    vo.setSpec(rs.getString("spec"));
                    vo.setStandardName(rs.getString("standard_name"));
                    vo.setCategoryLabel(AnchorCommissionCalculator.categoryLabel(rs.getString("category")));
                    vo.setQty(rs.getBigDecimal("qty"));
                    vo.setNetAmount(rs.getBigDecimal("net_amount"));
                    vo.setProductCommission(rs.getBigDecimal("product_commission"));
                    return vo;
                }, pageArgs.toArray());
        return new PageResult<>(total == null ? 0 : total, rows);
    }

    private void replaceLines(LocalDate start, String channel, List<LineSnap> snaps) {
        jdbc.update("DELETE FROM anc_week_line WHERE week_start = ? AND channel_code = ?",
                java.sql.Date.valueOf(start), channel);
        if (snaps.isEmpty()) {
            return;
        }
        jdbc.batchUpdate("""
                INSERT INTO anc_week_line
                  (week_start, channel_code, anchor_id, sub_order_no, pay_time, product_name, spec, standard_name,
                   category, qty, payable, freight, refund_amount, net_amount, product_commission)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, snaps, snaps.size(), (ps, snap) -> {
            ps.setDate(1, java.sql.Date.valueOf(start));
            ps.setString(2, channel);
            ps.setLong(3, snap.anchorId());
            ps.setString(4, snap.subOrderNo() == null ? "" : snap.subOrderNo());
            if (snap.payTime() == null) {
                ps.setTimestamp(5, null);
            } else {
                ps.setTimestamp(5, Timestamp.valueOf(snap.payTime()));
            }
            ps.setString(6, text(snap.productName(), 200));
            ps.setString(7, text(snap.spec(), 200));
            ps.setString(8, text(snap.standardName(), 200));
            ps.setString(9, text(snap.category(), 16));
            ps.setBigDecimal(10, snap.qty() == null ? BigDecimal.ZERO : snap.qty());
            ps.setBigDecimal(11, snap.payable() == null ? BigDecimal.ZERO : snap.payable());
            ps.setBigDecimal(12, snap.freight() == null ? BigDecimal.ZERO : snap.freight());
            ps.setBigDecimal(13, snap.refund() == null ? BigDecimal.ZERO : snap.refund());
            ps.setBigDecimal(14, snap.net() == null ? BigDecimal.ZERO : snap.net());
            ps.setBigDecimal(15, snap.commission() == null ? BigDecimal.ZERO : snap.commission());
        });
    }

    private void markCalculated(LocalDate start, LocalDate end, String channel, String user) {
        jdbc.update("""
                INSERT INTO anc_week_close
                  (week_start, week_end, channel_code, pay_status, paid_by, create_by, is_active)
                VALUES (?, ?, ?, 0, '', ?, 1)
                ON DUPLICATE KEY UPDATE week_end = VALUES(week_end), pay_status = 0, paid_by = '', paid_time = NULL,
                    update_by = VALUES(create_by), is_active = 1
                """, java.sql.Date.valueOf(start), java.sql.Date.valueOf(end), channel, user);
    }

    private void attachClose(AncWeekChannelVO vo, LocalDate start, String channel) {
        List<CloseRow> rows = jdbc.query("""
                SELECT pay_status, paid_by, paid_time FROM anc_week_close
                WHERE is_active = 1 AND week_start = ? AND channel_code = ?
                """, (rs, row) -> new CloseRow(rs.getInt("pay_status"), rs.getString("paid_by"),
                rs.getTimestamp("paid_time")), java.sql.Date.valueOf(start), channel);
        boolean hasBills = vo.getBills() != null && !vo.getBills().isEmpty();
        if (!rows.isEmpty() && rows.get(0).status() == 1) {
            vo.setPayStatus(2);
            vo.setPaidBy(rows.get(0).paidBy());
            Timestamp paidAt = rows.get(0).paidAt();
            vo.setPaidAt(paidAt == null ? null : paidAt.toLocalDateTime());
            return;
        }
        vo.setPayStatus(!rows.isEmpty() || hasBills ? 1 : 0);
    }

    private static String channelLabel(String code) {
        if ("hour".equals(code)) {
            return "抖音小时达";
        }
        if ("flagship".equals(code)) {
            return "抖音旗舰店";
        }
        return code == null ? "" : code;
    }

    private static String text(String value, int max) {
        String text = value == null ? "" : value.trim();
        return text.length() <= max ? text : text.substring(0, max);
    }

    private void upsert(LocalDate start, LocalDate end, String channel, Long anchorId, MutableBill bill, FanAcc fan,
                        BigDecimal extra, BigDecimal fanPay, BigDecimal total, String remark, String user) {
        Integer summary = fan.hasSummary ? fan.summary : null;
        List<Long> existing = jdbc.query("""
                SELECT id FROM anc_week_bill
                WHERE week_start = ? AND channel_code = ? AND anchor_id = ?
                """, (rs, row) -> rs.getLong("id"), java.sql.Date.valueOf(start), channel, anchorId);
        if (existing.isEmpty()) {
            jdbc.update("""
                    INSERT INTO anc_week_bill
                      (week_start, week_end, channel_code, anchor_id, order_count, product_commission, week_net_gmv,
                       extra_commission, fan_raw_count, fan_summary_count, fan_count, fan_mismatch, fan_commission,
                       total_amount, remark, create_by, is_active)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1)
                    """, java.sql.Date.valueOf(start), java.sql.Date.valueOf(end), channel, anchorId, bill.orders,
                    money(bill.product), money(bill.net), extra, fan.raw, summary, fan.used, fan.mismatch ? 1 : 0,
                    fanPay, total, remark, user);
            return;
        }
        jdbc.update("""
                UPDATE anc_week_bill
                SET week_end = ?, order_count = ?, product_commission = ?, week_net_gmv = ?, extra_commission = ?,
                    fan_raw_count = ?, fan_summary_count = ?, fan_count = ?, fan_mismatch = ?, fan_commission = ?,
                    total_amount = ?, remark = ?, update_by = ?, is_active = 1
                WHERE id = ?
                """, java.sql.Date.valueOf(end), bill.orders, money(bill.product), money(bill.net), extra,
                fan.raw, summary, fan.used, fan.mismatch ? 1 : 0, fanPay, total, remark, user, existing.get(0));
    }

    private void deactivateMissing(LocalDate start, String channel, Set<Long> kept, String user) {
        if (kept.isEmpty()) {
            jdbc.update("""
                    UPDATE anc_week_bill SET is_active = 0, update_by = ?
                    WHERE week_start = ? AND channel_code = ? AND is_active = 1
                    """, user, java.sql.Date.valueOf(start), channel);
            return;
        }
        String marks = String.join(",", kept.stream().map(id -> "?").toList());
        List<Object> args = new ArrayList<>();
        args.add(user);
        args.add(java.sql.Date.valueOf(start));
        args.add(channel);
        args.addAll(kept);
        jdbc.update("""
                UPDATE anc_week_bill SET is_active = 0, update_by = ?
                WHERE week_start = ? AND channel_code = ? AND is_active = 1 AND anchor_id NOT IN (""" + marks + ")",
                args.toArray());
    }

    private List<AncWeekBillVO> loadBills(LocalDate start, String channel) {
        return jdbc.query("""
                SELECT b.anchor_id, a.anchor_name, b.order_count, b.product_commission, b.week_net_gmv,
                       b.extra_commission, b.fan_raw_count, b.fan_summary_count, b.fan_count, b.fan_mismatch,
                       b.fan_commission, b.total_amount, b.remark, b.update_time, b.create_time
                FROM anc_week_bill b
                LEFT JOIN anc_anchor a ON a.id = b.anchor_id
                WHERE b.is_active = 1 AND b.week_start = ? AND b.channel_code = ?
                ORDER BY a.anchor_name, b.id
                """, (rs, row) -> {
            AncWeekBillVO vo = new AncWeekBillVO();
            vo.setAnchorId(rs.getLong("anchor_id"));
            vo.setAnchorName(rs.getString("anchor_name"));
            vo.setOrderCount(rs.getInt("order_count"));
            vo.setProductCommission(rs.getBigDecimal("product_commission"));
            vo.setWeekNetGmv(rs.getBigDecimal("week_net_gmv"));
            vo.setExtraCommission(rs.getBigDecimal("extra_commission"));
            vo.setFanRawCount(rs.getInt("fan_raw_count"));
            vo.setFanSummaryCount(number(rs.getObject("fan_summary_count")));
            vo.setFanCount(rs.getInt("fan_count"));
            vo.setFanMismatch(rs.getInt("fan_mismatch") == 1);
            vo.setFanCommission(rs.getBigDecimal("fan_commission"));
            vo.setTotalAmount(rs.getBigDecimal("total_amount"));
            vo.setRemark(rs.getString("remark"));
            Timestamp at = rs.getTimestamp("update_time");
            if (at == null) {
                at = rs.getTimestamp("create_time");
            }
            vo.setCalculatedAt(at == null ? null : at.toLocalDateTime());
            return vo;
        }, java.sql.Date.valueOf(start), channel);
    }

    private List<SaleRow> loadSales(LocalDateTime from, LocalDateTime to) {
        return jdbc.query("""
                SELECT sub_order_no, pay_time, product_name, spec, standard_name, category, map_locked,
                       accrue_unit, accrue_basis, qty, payable, freight, refund_amount, after_sale_status,
                       talent_id, channel_code, remark
                FROM anc_sale_line
                WHERE is_active = 1 AND traffic_type = ? AND pay_time >= ? AND pay_time < ?
                """, (rs, row) -> new SaleRow(
                rs.getString("sub_order_no"),
                rs.getTimestamp("pay_time").toLocalDateTime(),
                rs.getString("product_name"),
                rs.getString("spec"),
                rs.getString("standard_name"),
                rs.getString("category"),
                rs.getInt("map_locked") == 1,
                rs.getString("accrue_unit"),
                rs.getBigDecimal("accrue_basis"),
                rs.getBigDecimal("qty"),
                rs.getBigDecimal("payable"),
                rs.getBigDecimal("freight"),
                rs.getBigDecimal("refund_amount"),
                rs.getString("after_sale_status"),
                rs.getString("talent_id"),
                rs.getString("channel_code"),
                rs.getString("remark")),
                AnchorWeekCalculator.TRAFFIC_LIVE, Timestamp.valueOf(from), Timestamp.valueOf(to));
    }

    private Map<String, BigDecimal> agreedRefunds(List<String> subOrders) {
        Map<String, BigDecimal> map = new HashMap<>();
        for (int i = 0; i < subOrders.size(); i += 400) {
            List<String> part = subOrders.subList(i, Math.min(i + 400, subOrders.size()));
            String marks = String.join(",", part.stream().map(item -> "?").toList());
            List<Object> args = new ArrayList<>();
            args.add(AnchorWeekCalculator.REFUND_AGREED);
            args.addAll(part);
            jdbc.query("""
                    SELECT sub_order_no, SUM(refund_goods_amount) AS amt
                    FROM anc_refund
                    WHERE is_active = 1 AND after_sale_status = ? AND sub_order_no IN (""" + marks + """
                    )
                    GROUP BY sub_order_no
                    """, rs -> {
                BigDecimal amount = rs.getBigDecimal("amt");
                map.put(rs.getString("sub_order_no"), amount == null ? BigDecimal.ZERO : amount);
            }, args.toArray());
        }
        return map;
    }

    private List<Session> loadSessions(LocalDateTime from, LocalDateTime to) {
        return jdbc.query("""
                SELECT id, anchor_id, channel_code, live_start, live_end, summary_fan_count, confirmed_fan_count
                FROM anc_schedule
                WHERE is_active = 1 AND live_end >= ? AND live_start < ?
                """, (rs, row) -> new Session(
                rs.getLong("id"),
                rs.getLong("anchor_id"),
                rs.getString("channel_code"),
                rs.getTimestamp("live_start").toLocalDateTime(),
                rs.getTimestamp("live_end").toLocalDateTime(),
                number(rs.getObject("summary_fan_count")),
                number(rs.getObject("confirmed_fan_count"))),
                Timestamp.valueOf(from), Timestamp.valueOf(to));
    }

    /** 排班写到 14:00，实际直播到 14:23 时，超时支付的订单仍算这场。 */
    private Map<Long, LocalDateTime> loadLiveEnds(LocalDateTime from, LocalDateTime to) {
        Map<Long, LocalDateTime> ends = new HashMap<>();
        jdbc.query("""
                SELECT schedule_id, MAX(live_end) AS live_end
                FROM anc_live_session
                WHERE is_active = 1 AND schedule_id IS NOT NULL AND live_start >= ? AND live_start < ?
                GROUP BY schedule_id
                """, rs -> {
            Timestamp end = rs.getTimestamp("live_end");
            if (end != null) {
                ends.put(rs.getLong("schedule_id"), end.toLocalDateTime());
            }
        }, Timestamp.valueOf(from), Timestamp.valueOf(to));
        return ends;
    }

    private static List<Session> widenByLiveEnd(List<Session> sessions, Map<Long, LocalDateTime> liveEnds) {
        return sessions.stream().map(session -> {
            LocalDateTime liveEnd = liveEnds.get(session.id());
            if (liveEnd != null && liveEnd.isAfter(session.end())) {
                return new Session(session.id(), session.anchorId(), session.channelCode(), session.start(), liveEnd,
                        session.summaryFanCount(), session.confirmedFanCount());
            }
            return session;
        }).toList();
    }

    private Map<LocalDateTime, Integer> loadRawFans(LocalDateTime from, LocalDateTime to) {
        Map<LocalDateTime, Integer> raw = new HashMap<>();
        jdbc.query("""
                SELECT live_start, SUM(fan_count) AS cnt
                FROM anc_fan
                WHERE is_active = 1 AND live_session_id IS NULL AND douyin_no <> ?
                  AND live_start >= ? AND live_start < ?
                GROUP BY live_start
                """, rs -> {
            Timestamp start = rs.getTimestamp("live_start");
            if (start != null) {
                raw.put(start.toLocalDateTime(), rs.getInt("cnt"));
            }
        }, AnchorWeekCalculator.FAN_EXCLUDED_DOUYIN, Timestamp.valueOf(from), Timestamp.valueOf(to));
        return raw;
    }

    private Map<Long, Integer> loadMenuFans(LocalDateTime from, LocalDateTime to) {
        Map<Long, Integer> raw = new HashMap<>();
        jdbc.query("""
                SELECT s.schedule_id, SUM(f.fan_count) AS cnt
                FROM anc_fan f
                JOIN anc_live_session s ON s.id = f.live_session_id AND s.is_active = 1
                WHERE f.is_active = 1 AND s.schedule_id > 0 AND f.live_start >= ? AND f.live_start < ?
                GROUP BY s.schedule_id
                """, rs -> {
            raw.put(rs.getLong("schedule_id"), rs.getInt("cnt"));
        }, Timestamp.valueOf(from), Timestamp.valueOf(to));
        return raw;
    }

    private Map<Long, Integer> loadLiveFans(LocalDateTime from, LocalDateTime to) {
        Map<Long, Integer> raw = new HashMap<>();
        jdbc.query("""
                SELECT schedule_id, SUM(new_fan_count) AS cnt
                FROM anc_live_session
                WHERE is_active = 1 AND schedule_id > 0 AND live_start >= ? AND live_start < ?
                GROUP BY schedule_id
                """, rs -> {
            raw.put(rs.getLong("schedule_id"), rs.getInt("cnt"));
        }, Timestamp.valueOf(from), Timestamp.valueOf(to));
        return raw;
    }

    private List<ProductRule> loadRules() {
        return AnchorCatalog.rules(jdbc);
    }

    private List<MapRule> loadMaps() {
        return AnchorCatalog.maps(jdbc);
    }

    private Map<Long, String> loadAnchorNames() {
        Map<Long, String> map = new HashMap<>();
        jdbc.query("SELECT id, anchor_name FROM anc_anchor WHERE is_active = 1", rs -> {
            map.put(rs.getLong("id"), rs.getString("anchor_name"));
        });
        return map;
    }

    private List<AncChannelRuleVO> selected(String channelCode) {
        List<AncChannelRuleVO> all = anchorCommissionService.channels();
        if (!StringUtils.hasText(channelCode)) {
            return all;
        }
        String code = channelCode.trim();
        List<AncChannelRuleVO> found = all.stream().filter(item -> code.equals(item.getChannelCode())).toList();
        if (found.isEmpty()) {
            throw new BusinessException("渠道不存在");
        }
        return found;
    }

    private static boolean tiersApply(AncChannelRuleVO channel, LocalDate weekStart, LocalDate weekEnd) {
        if (channel.getStatus() != null && channel.getStatus() != 0) {
            return false;
        }
        if (channel.getEffectiveFrom() != null && weekEnd.isBefore(channel.getEffectiveFrom())) {
            return false;
        }
        return channel.getEffectiveTo() == null || !weekStart.isAfter(channel.getEffectiveTo());
    }

    private static List<Tier> toTiers(List<com.base.admin.domain.vo.AncTierVO> tiers) {
        if (tiers == null) {
            return List.of();
        }
        return tiers.stream()
                .map(item -> new Tier(item.getLowerExclusive(), item.getUpperInclusive(), item.getRate()))
                .toList();
    }

    private static AncWeekChannelVO shell(AncChannelRuleVO channel, LocalDate start) {
        AncWeekChannelVO vo = new AncWeekChannelVO();
        vo.setChannelCode(channel.getChannelCode());
        vo.setChannelName(channel.getChannelName());
        vo.setWeekStart(start);
        vo.setWeekEnd(start.plusDays(6));
        vo.setWeekLabel(AnchorCommissionCalculator.weekLabel(channel.getWeekStart()));
        return vo;
    }

    private static AncWeekUnmatchedVO unmatched(SaleRow sale) {
        AncWeekUnmatchedVO vo = new AncWeekUnmatchedVO();
        vo.setSubOrderNo(sale.subOrderNo);
        vo.setPayTime(sale.payTime);
        vo.setProductName(sale.productName);
        vo.setPayable(sale.payable);
        vo.setTalentId(sale.talentId == null ? "" : sale.talentId.trim());
        vo.setReason("支付时间对不上该渠道的直播排班");
        return vo;
    }

    private static AncWeekBillVO toVo(Long anchorId, String name, MutableBill bill, FanAcc fan, BigDecimal extra,
                                       BigDecimal fanPay, BigDecimal total, String remark) {
        AncWeekBillVO vo = new AncWeekBillVO();
        vo.setAnchorId(anchorId);
        vo.setAnchorName(name);
        vo.setOrderCount(bill.orders);
        vo.setProductCommission(money(bill.product));
        vo.setWeekNetGmv(money(bill.net));
        vo.setExtraCommission(extra);
        vo.setFanRawCount(fan.raw);
        vo.setFanSummaryCount(fan.hasSummary ? fan.summary : null);
        vo.setFanCount(fan.used);
        vo.setFanMismatch(fan.mismatch);
        vo.setFanCommission(fanPay);
        vo.setTotalAmount(total);
        vo.setRemark(remark);
        vo.setCalculatedAt(LocalDateTime.now());
        return vo;
    }

    private static String remark(FanAcc fan, boolean tiersApply) {
        List<String> notes = new ArrayList<>();
        if (!tiersApply) {
            notes.add("渠道未生效或已停用，额外提成和粉丝提成记 0");
        }
        if (fan.pending) {
            notes.add("粉丝汇总和明细不一致，还没填核对人数，粉丝提成记 0");
        } else if (fan.mismatch) {
            notes.add("粉丝汇总和明细不一致，已按核对人数计提");
        }
        return String.join("；", notes);
    }

    private static BigDecimal money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
    }

    private static Integer number(Object value) {
        return value == null ? null : ((Number) value).intValue();
    }

    private static String currentUser() {
        String name = SecurityUtils.getCurrentUsername();
        return StringUtils.hasText(name) ? name : "";
    }

    private record LineSnap(String subOrderNo, LocalDateTime payTime, Long anchorId, String productName, String spec,
                            String standardName, String category, BigDecimal qty, BigDecimal payable, BigDecimal freight,
                            BigDecimal refund, BigDecimal net, BigDecimal commission) {
    }

    private record CloseRow(int status, String paidBy, Timestamp paidAt) {
    }

    private record SaleRow(String subOrderNo, LocalDateTime payTime, String productName, String spec,
                           String standardName, String category, boolean mapLocked, String accrueUnit,
                           BigDecimal accrueBasis, BigDecimal qty, BigDecimal payable, BigDecimal freight,
                           BigDecimal refundAmount, String afterSaleStatus, String talentId, String channelCode,
                           String remark) {
    }

    private static final class MutableBill {
        private int orders;
        private BigDecimal product = BigDecimal.ZERO;
        private BigDecimal net = BigDecimal.ZERO;
    }

    private static final class UnmatchedBag {
        private int count;
        private final List<AncWeekUnmatchedVO> rows = new ArrayList<>();
        private final Set<String> seen = new HashSet<>();

        private void add(SaleRow sale) {
            String key = sale.subOrderNo + "|" + sale.payTime;
            if (!seen.add(key)) {
                return;
            }
            count++;
            if (rows.size() < UNMATCHED_LIMIT) {
                rows.add(unmatched(sale));
            }
        }
    }

    private static final class FanAcc {
        private int raw;
        private int summary;
        private int used;
        private boolean hasSummary;
        private boolean mismatch;
        private boolean pending;
    }
}
