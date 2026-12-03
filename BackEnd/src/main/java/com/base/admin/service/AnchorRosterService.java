package com.base.admin.service;

import com.base.admin.common.PageResult;
import com.base.admin.domain.dto.AncAnchorDTO;
import com.base.admin.domain.dto.AncAnchorQueryDTO;
import com.base.admin.domain.dto.AncSaleLineDTO;
import com.base.admin.domain.dto.AncSaleLineQueryDTO;
import com.base.admin.domain.vo.AncAnchorVO;
import com.base.admin.domain.vo.AncSaleLineVO;
import com.base.admin.exception.BusinessException;
import com.base.admin.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class AnchorRosterService {

    private static final Set<String> CHANNELS = Set.of("hour", "flagship");
    private static final Set<String> CATEGORIES = Set.of(
            "premium", "cold", "combo", "cooked", "produce", "other", "trial");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String SALE_FROM = """
            FROM anc_sale_line s
            LEFT JOIN anc_anchor a ON a.id = s.anchor_id AND a.is_active = 1
            """;
    private static final String SALE_SELECT = """
            SELECT s.id, s.parent_order_no, s.sub_order_no, s.pay_time, s.product_name, s.spec,
                   s.standard_name, s.category, s.accrue_unit, s.accrue_basis, s.qty, s.unit_price, s.payable,
                   s.freight, s.refund_amount, s.net_amount, s.order_status, s.talent_id, s.talent_name,
                   s.after_sale_status, s.traffic_type, s.anchor_id, a.anchor_name, s.channel_code, s.shop_name, s.remark
            """;

    private final JdbcTemplate jdbc;
    private final AnchorPeriodLock periodLock;

    public PageResult<AncAnchorVO> pageAnchors(AncAnchorQueryDTO query) {
        int pageNum = pageNum(query.getPageNum());
        int pageSize = pageSize(query.getPageSize());
        StringBuilder where = new StringBuilder(" WHERE is_active = 1");
        List<Object> args = new ArrayList<>();
        if (StringUtils.hasText(query.getAnchorName())) {
            where.append(" AND anchor_name LIKE ?");
            args.add("%" + query.getAnchorName().trim() + "%");
        }
        if (StringUtils.hasText(query.getDouyinId())) {
            where.append(" AND douyin_id LIKE ?");
            args.add("%" + query.getDouyinId().trim() + "%");
        }
        if (StringUtils.hasText(query.getChannelCode())) {
            where.append(" AND channel_code = ?");
            args.add(query.getChannelCode().trim());
        }
        if (query.getStatus() != null) {
            where.append(" AND status = ?");
            args.add(query.getStatus());
        }
        Long total = jdbc.queryForObject("SELECT COUNT(1) FROM anc_anchor" + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((pageNum - 1L) * pageSize);
        List<AncAnchorVO> rows = jdbc.query("""
                SELECT id, anchor_name, douyin_id, douyin_nickname, channel_code, shop_name, phone, status, remark
                FROM anc_anchor
                """ + where + " ORDER BY id DESC LIMIT ? OFFSET ?",
                (rs, row) -> mapAnchor(rs.getLong("id"), rs.getString("anchor_name"), rs.getString("douyin_id"),
                        rs.getString("douyin_nickname"), rs.getString("channel_code"), rs.getString("shop_name"),
                        rs.getString("phone"), rs.getInt("status"), rs.getString("remark")),
                pageArgs.toArray());
        return new PageResult<>(total == null ? 0 : total, rows);
    }

    public List<AncAnchorVO> anchorOptions() {
        return jdbc.query("""
                SELECT id, anchor_name, douyin_id, douyin_nickname, channel_code, shop_name, phone, status, remark
                FROM anc_anchor
                WHERE is_active = 1 AND status = 0
                ORDER BY anchor_name, id
                """, (rs, row) -> mapAnchor(rs.getLong("id"), rs.getString("anchor_name"), rs.getString("douyin_id"),
                rs.getString("douyin_nickname"), rs.getString("channel_code"), rs.getString("shop_name"),
                rs.getString("phone"), rs.getInt("status"), rs.getString("remark")));
    }

    @Transactional
    public void saveAnchor(AncAnchorDTO dto) {
        String name = dto.getAnchorName().trim();
        String douyinId = text(dto.getDouyinId());
        String channel = "";
        int status = dto.getStatus() == null ? 0 : dto.getStatus();
        if (status != 0 && status != 1) {
            throw new BusinessException("状态不正确");
        }
        String nickname = text(dto.getDouyinNickname());
        String shop = text(dto.getShopName());
        String phone = text(dto.getPhone());
        String remark = text(dto.getRemark());
        String user = currentUser();
        if (dto.getId() == null) {
            if (StringUtils.hasText(douyinId)) {
                assertDouyinFree(douyinId, null);
            }
            jdbc.update("""
                    INSERT INTO anc_anchor
                      (anchor_name, douyin_id, douyin_nickname, channel_code, shop_name, phone, status, remark, create_by, is_active)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 1)
                    """, name, douyinId, nickname, channel, shop, phone, status, remark, user);
            return;
        }
        if (StringUtils.hasText(douyinId)) {
            assertDouyinFree(douyinId, dto.getId());
        }
        int rows = jdbc.update("""
                UPDATE anc_anchor
                SET anchor_name = ?, douyin_id = ?, douyin_nickname = ?, channel_code = ?, shop_name = ?,
                    phone = ?, status = ?, remark = ?, update_by = ?
                WHERE id = ? AND is_active = 1
                """, name, douyinId, nickname, channel, shop, phone, status, remark, user, dto.getId());
        if (rows == 0) {
            throw new BusinessException("主播不存在");
        }
    }

    @Transactional
    public void deleteAnchor(Long id) {
        int rows = jdbc.update("""
                UPDATE anc_anchor SET is_active = 0, update_by = ? WHERE id = ? AND is_active = 1
                """, currentUser(), id);
        if (rows == 0) {
            throw new BusinessException("主播不存在");
        }
    }

    public PageResult<AncSaleLineVO> pageSales(AncSaleLineQueryDTO query) {
        int pageNum = pageNum(query.getPageNum());
        int pageSize = pageSize(query.getPageSize());
        SaleFilter filter = saleFilter(query);
        Long total = jdbc.queryForObject("SELECT COUNT(1) " + SALE_FROM + filter.where, Long.class, filter.args.toArray());
        List<Object> pageArgs = new ArrayList<>(filter.args);
        pageArgs.add(pageSize);
        pageArgs.add((pageNum - 1L) * pageSize);
        List<AncSaleLineVO> rows = jdbc.query(SALE_SELECT + SALE_FROM + filter.where
                        + " ORDER BY s.pay_time DESC, s.id DESC LIMIT ? OFFSET ?",
                (rs, row) -> mapSale(rs), pageArgs.toArray());
        periodLock.markSales(rows);
        return new PageResult<>(total == null ? 0 : total, rows);
    }

    public byte[] exportSales(AncSaleLineQueryDTO query) {
        SaleFilter filter = saleFilter(query);
        List<AncSaleLineVO> rows = jdbc.query(SALE_SELECT + SALE_FROM + filter.where
                        + " ORDER BY s.pay_time DESC, s.id DESC",
                (rs, row) -> mapSale(rs), filter.args.toArray());
        String[] headers = {
                "子订单编号", "主订单编号", "支付时间", "选购商品", "标准品名", "商品分类", "规格",
                "数量", "核算维度", "核算值", "应付", "运费", "退款", "净销售额", "达人ID", "达人昵称", "归属主播",
                "流量体裁", "售后状态", "订单状态", "渠道", "店铺"
        };
        try (SXSSFWorkbook wb = new SXSSFWorkbook(200); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            wb.setCompressTempFiles(true);
            Sheet sheet = wb.createSheet("销售明细");
            Row head = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                head.createCell(i).setCellValue(headers[i]);
            }
            int index = 1;
            for (AncSaleLineVO row : rows) {
                Row line = sheet.createRow(index++);
                int col = 0;
                line.createCell(col++).setCellValue(text(row.getSubOrderNo()));
                line.createCell(col++).setCellValue(text(row.getParentOrderNo()));
                line.createCell(col++).setCellValue(row.getPayTime() == null ? "" : TIME.format(row.getPayTime()));
                line.createCell(col++).setCellValue(text(row.getProductName()));
                line.createCell(col++).setCellValue(text(row.getStandardName()));
                line.createCell(col++).setCellValue(text(row.getCategoryLabel()));
                line.createCell(col++).setCellValue(text(row.getSpec()));
                moneyCell(line, col++, row.getQty());
                line.createCell(col++).setCellValue(text(row.getAccrueUnitLabel()));
                moneyCell(line, col++, row.getAccrueBasis());
                moneyCell(line, col++, row.getPayable());
                moneyCell(line, col++, row.getFreight());
                moneyCell(line, col++, row.getRefundAmount());
                moneyCell(line, col++, row.getNetAmount());
                line.createCell(col++).setCellValue(text(row.getTalentId()));
                line.createCell(col++).setCellValue(text(row.getTalentName()));
                line.createCell(col++).setCellValue(StringUtils.hasText(row.getAnchorName()) ? row.getAnchorName() : "未归属");
                line.createCell(col++).setCellValue(text(row.getTrafficType()));
                line.createCell(col++).setCellValue(text(row.getAfterSaleStatus()));
                line.createCell(col++).setCellValue(text(row.getOrderStatus()));
                line.createCell(col++).setCellValue(text(row.getChannelLabel()));
                line.createCell(col).setCellValue(text(row.getShopName()));
            }
            wb.write(out);
            wb.dispose();
            return out.toByteArray();
        } catch (IOException ex) {
            throw new BusinessException("导出销售明细失败");
        }
    }

    private SaleFilter saleFilter(AncSaleLineQueryDTO query) {
        StringBuilder where = new StringBuilder(" WHERE s.is_active = 1");
        List<Object> args = new ArrayList<>();
        if (query == null) {
            return new SaleFilter(where.toString(), args);
        }
        if (StringUtils.hasText(query.getSubOrderNo())) {
            where.append(" AND s.sub_order_no LIKE ?");
            args.add("%" + query.getSubOrderNo().trim() + "%");
        }
        if (StringUtils.hasText(query.getProductName())) {
            where.append(" AND s.product_name LIKE ?");
            args.add("%" + query.getProductName().trim() + "%");
        }
        if (StringUtils.hasText(query.getStandardName())) {
            where.append(" AND s.standard_name LIKE ?");
            args.add("%" + query.getStandardName().trim() + "%");
        }
        if (StringUtils.hasText(query.getCategory())) {
            where.append(" AND s.category = ?");
            args.add(query.getCategory().trim());
        }
        if (StringUtils.hasText(query.getTalentId())) {
            where.append(" AND s.talent_id LIKE ?");
            args.add("%" + query.getTalentId().trim() + "%");
        }
        if (query.getAnchorId() != null) {
            where.append(" AND s.anchor_id = ?");
            args.add(query.getAnchorId());
        }
        if (StringUtils.hasText(query.getTrafficType())) {
            where.append(" AND s.traffic_type = ?");
            args.add(query.getTrafficType().trim());
        }
        LocalDateTime start = parseTime(query.getPayTimeStart(), false);
        LocalDateTime end = parseTime(query.getPayTimeEnd(), true);
        if (start != null) {
            where.append(" AND s.pay_time >= ?");
            args.add(Timestamp.valueOf(start));
        }
        if (end != null) {
            where.append(" AND s.pay_time <= ?");
            args.add(Timestamp.valueOf(end));
        }
        return new SaleFilter(where.toString(), args);
    }

    private AncSaleLineVO mapSale(ResultSet rs) throws SQLException {
        AncSaleLineVO vo = new AncSaleLineVO();
        vo.setId(rs.getLong("id"));
        vo.setParentOrderNo(rs.getString("parent_order_no"));
        vo.setSubOrderNo(rs.getString("sub_order_no"));
        Timestamp payTime = rs.getTimestamp("pay_time");
        vo.setPayTime(payTime == null ? null : payTime.toLocalDateTime());
        vo.setProductName(rs.getString("product_name"));
        vo.setSpec(rs.getString("spec"));
        vo.setStandardName(rs.getString("standard_name"));
        vo.setCategory(rs.getString("category"));
        vo.setCategoryLabel(AnchorCommissionCalculator.categoryLabel(vo.getCategory()));
        vo.setAccrueUnit(rs.getString("accrue_unit"));
        vo.setAccrueUnitLabel(AnchorCommissionCalculator.accrueUnitLabel(vo.getAccrueUnit()));
        vo.setAccrueBasis(rs.getBigDecimal("accrue_basis"));
        vo.setQty(rs.getBigDecimal("qty"));
        vo.setUnitPrice(rs.getBigDecimal("unit_price"));
        vo.setPayable(rs.getBigDecimal("payable"));
        vo.setFreight(rs.getBigDecimal("freight"));
        vo.setRefundAmount(rs.getBigDecimal("refund_amount"));
        vo.setNetAmount(rs.getBigDecimal("net_amount"));
        vo.setOrderStatus(rs.getString("order_status"));
        vo.setTalentId(rs.getString("talent_id"));
        vo.setTalentName(rs.getString("talent_name"));
        vo.setAfterSaleStatus(rs.getString("after_sale_status"));
        vo.setTrafficType(rs.getString("traffic_type"));
        vo.setAnchorId(rs.getLong("anchor_id"));
        vo.setAnchorName(rs.getString("anchor_name"));
        vo.setChannelCode(rs.getString("channel_code"));
        vo.setChannelLabel(channelLabel(vo.getChannelCode()));
        vo.setShopName(rs.getString("shop_name"));
        vo.setRemark(rs.getString("remark"));
        return vo;
    }

    private static void moneyCell(Row line, int col, BigDecimal value) {
        if (value == null) {
            line.createCell(col).setCellValue("");
            return;
        }
        line.createCell(col).setCellValue(value.doubleValue());
    }

    @Transactional
    public void saveSale(AncSaleLineDTO dto) {
        String parentNo = dto.getParentOrderNo().trim();
        String subNo = dto.getSubOrderNo().trim();
        String product = dto.getProductName().trim();
        BigDecimal qty = money(dto.getQty(), 2);
        BigDecimal unitPrice = money(dto.getUnitPrice(), 2);
        BigDecimal payable = money(dto.getPayable(), 2);
        BigDecimal freight = money(dto.getFreight(), 2);
        BigDecimal refund = money(dto.getRefundAmount(), 2);
        BigDecimal net = AnchorCommissionCalculator.netGmv(payable, freight, refund);
        String spec = text(dto.getSpec());
        String remark = text(dto.getRemark());
        MappedProduct mapped = mappedProduct(dto, product, spec, remark);
        AccrueChoice accrue = accrueChoice(dto, mapped, product, spec, remark, qty);
        ResolvedAnchor resolved = resolveAnchor(dto.getAnchorId(), text(dto.getTalentId()), text(dto.getTalentName()),
                text(dto.getChannelCode()), text(dto.getShopName()));
        String traffic = StringUtils.hasText(dto.getTrafficType()) ? dto.getTrafficType().trim() : "直播";
        String user = currentUser();
        Timestamp payTime = dto.getPayTime() == null ? null : Timestamp.valueOf(dto.getPayTime());
        periodLock.assertSaleWritable(dto.getId(), dto.getPayTime(), resolved.channelCode());
        if (dto.getId() == null) {
            assertSubOrderFree(subNo, null);
            jdbc.update("""
                    INSERT INTO anc_sale_line
                      (parent_order_no, sub_order_no, pay_time, product_name, spec, standard_name, category, map_locked,
                       accrue_unit, accrue_basis, accrue_locked, qty, unit_price, payable, freight, refund_amount,
                       net_amount, order_status, talent_id, talent_name, after_sale_status, traffic_type, anchor_id,
                       channel_code, shop_name, remark, create_by, is_active)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1)
                    """, parentNo, subNo, payTime, product, spec, mapped.name(), mapped.category(), mapped.locked(),
                    accrue.unit(), accrue.basis(), accrue.locked(), qty, unitPrice, payable, freight, refund, net,
                    text(dto.getOrderStatus()), resolved.talentId(), resolved.talentName(), text(dto.getAfterSaleStatus()),
                    traffic, resolved.anchorId(), resolved.channelCode(), resolved.shopName(), remark, user);
            syncSaleAnchors();
            return;
        }
        assertSubOrderFree(subNo, dto.getId());
        int rows = jdbc.update("""
                UPDATE anc_sale_line
                SET parent_order_no = ?, sub_order_no = ?, pay_time = ?, product_name = ?, spec = ?,
                    standard_name = ?, category = ?, map_locked = 1, accrue_unit = ?, accrue_basis = ?, accrue_locked = 1,
                    qty = ?, unit_price = ?, payable = ?, freight = ?, refund_amount = ?, net_amount = ?, order_status = ?,
                    talent_id = ?, talent_name = ?, after_sale_status = ?, traffic_type = ?, anchor_id = ?,
                    channel_code = ?, shop_name = ?, remark = ?, update_by = ?
                WHERE id = ? AND is_active = 1
                """, parentNo, subNo, payTime, product, spec, mapped.name(), mapped.category(), accrue.unit(),
                accrue.basis(), qty, unitPrice, payable, freight, refund, net, text(dto.getOrderStatus()),
                resolved.talentId(), resolved.talentName(), text(dto.getAfterSaleStatus()), traffic, resolved.anchorId(),
                resolved.channelCode(), resolved.shopName(), remark, user, dto.getId());
        if (rows == 0) {
            throw new BusinessException("销售明细不存在");
        }
        syncSaleAnchors();
    }

    /**
     * 按周核算的规则回写归属主播：支付时间落在排班内，渠道一致时取开播更晚的一场。
     * 实际下播晚于排班时，下播按直播详情。对不上排班的不改。已发放的不改。
     */
    @Transactional
    public void syncSaleAnchors() {
        List<AnchorWeekCalculator.Session> sessions = jdbc.query("""
                SELECT id, anchor_id, channel_code, live_start, live_end
                FROM anc_schedule WHERE is_active = 1
                """, (rs, row) -> new AnchorWeekCalculator.Session(
                rs.getLong("id"), rs.getLong("anchor_id"), rs.getString("channel_code"),
                time(rs.getTimestamp("live_start")), time(rs.getTimestamp("live_end")), null, null));
        Map<Long, LocalDateTime> liveEnds = new HashMap<>();
        jdbc.query("""
                SELECT schedule_id, MAX(live_end) AS live_end
                FROM anc_live_session
                WHERE is_active = 1 AND schedule_id > 0
                GROUP BY schedule_id
                """, rs -> {
            LocalDateTime end = time(rs.getTimestamp("live_end"));
            if (end != null) {
                liveEnds.put(rs.getLong("schedule_id"), end);
            }
        });
        List<AnchorWeekCalculator.Session> widened = sessions.stream().map(session -> {
            LocalDateTime liveEnd = liveEnds.get(session.id());
            if (liveEnd != null && session.end() != null && liveEnd.isAfter(session.end())) {
                return new AnchorWeekCalculator.Session(session.id(), session.anchorId(), session.channelCode(),
                        session.start(), liveEnd, null, null);
            }
            return session;
        }).toList();
        AnchorPeriodLock.Checker paid = periodLock.checker();
        Map<Long, List<Long>> changes = new HashMap<>();
        jdbc.query("""
                SELECT id, pay_time, channel_code, anchor_id
                FROM anc_sale_line
                WHERE is_active = 1 AND traffic_type = ? AND pay_time IS NOT NULL
                """, rs -> {
            LocalDateTime payTime = time(rs.getTimestamp("pay_time"));
            String channel = rs.getString("channel_code");
            if (paid.sale(payTime, channel)) {
                return;
            }
            long current = rs.getLong("anchor_id");
            long next = AnchorWeekCalculator.attribute(payTime, channel, widened).anchorId();
            if (next > 0 && next != current) {
                changes.computeIfAbsent(next, id -> new ArrayList<>()).add(rs.getLong("id"));
            }
        }, AnchorWeekCalculator.TRAFFIC_LIVE);
        String user = currentUser();
        for (Map.Entry<Long, List<Long>> entry : changes.entrySet()) {
            List<Long> ids = entry.getValue();
            for (int i = 0; i < ids.size(); i += 400) {
                List<Long> part = ids.subList(i, Math.min(i + 400, ids.size()));
                String marks = String.join(",", part.stream().map(id -> "?").toList());
                List<Object> args = new ArrayList<>();
                args.add(entry.getKey());
                args.add(user);
                args.addAll(part);
                jdbc.update("""
                        UPDATE anc_sale_line SET anchor_id = ?, update_by = ?
                        WHERE is_active = 1 AND id IN (""" + marks + ")", args.toArray());
            }
        }
    }

    @Transactional
    public void deleteSale(Long id) {
        periodLock.assertSaleWritable(id, null, "");
        int rows = jdbc.update("""
                UPDATE anc_sale_line SET is_active = 0, update_by = ? WHERE id = ? AND is_active = 1
                """, currentUser(), id);
        if (rows == 0) {
            throw new BusinessException("销售明细不存在");
        }
    }

    private ResolvedAnchor resolveAnchor(Long anchorId, String talentId, String talentName, String channel, String shop) {
        if (anchorId != null && anchorId > 0) {
            findById(anchorId);
        } else {
            anchorId = 0L;
        }
        if (StringUtils.hasText(channel) && !CHANNELS.contains(channel)) {
            throw new BusinessException("渠道只能是小时达或旗舰店");
        }
        return new ResolvedAnchor(anchorId, talentId, talentName, channel, shop);
    }

    private AncAnchorVO findById(Long id) {
        List<AncAnchorVO> rows = jdbc.query("""
                SELECT id, anchor_name, douyin_id, douyin_nickname, channel_code, shop_name, phone, status, remark
                FROM anc_anchor
                WHERE is_active = 1 AND id = ?
                """, (rs, row) -> mapAnchor(rs.getLong("id"), rs.getString("anchor_name"), rs.getString("douyin_id"),
                rs.getString("douyin_nickname"), rs.getString("channel_code"), rs.getString("shop_name"),
                rs.getString("phone"), rs.getInt("status"), rs.getString("remark")), id);
        if (rows.isEmpty()) {
            throw new BusinessException("主播不存在");
        }
        return rows.get(0);
    }

    private void assertDouyinFree(String douyinId, Long excludeId) {
        Integer count = excludeId == null
                ? jdbc.queryForObject("""
                SELECT COUNT(1) FROM anc_anchor WHERE is_active = 1 AND douyin_id = ?
                """, Integer.class, douyinId)
                : jdbc.queryForObject("""
                SELECT COUNT(1) FROM anc_anchor WHERE is_active = 1 AND douyin_id = ? AND id <> ?
                """, Integer.class, douyinId, excludeId);
        if (count != null && count > 0) {
            throw new BusinessException("达人ID已存在");
        }
    }

    private void assertSubOrderFree(String subOrderNo, Long excludeId) {
        Integer count = excludeId == null
                ? jdbc.queryForObject("""
                SELECT COUNT(1) FROM anc_sale_line WHERE is_active = 1 AND sub_order_no = ?
                """, Integer.class, subOrderNo)
                : jdbc.queryForObject("""
                SELECT COUNT(1) FROM anc_sale_line WHERE is_active = 1 AND sub_order_no = ? AND id <> ?
                """, Integer.class, subOrderNo, excludeId);
        if (count != null && count > 0) {
            throw new BusinessException("子订单编号已存在");
        }
    }

    private static AncAnchorVO mapAnchor(long id, String name, String douyinId, String nickname, String channel,
                                          String shop, String phone, int status, String remark) {
        AncAnchorVO vo = new AncAnchorVO();
        vo.setId(id);
        vo.setAnchorName(name);
        vo.setDouyinId(douyinId);
        vo.setDouyinNickname(nickname);
        vo.setChannelCode(channel);
        vo.setChannelLabel(channelLabel(channel));
        vo.setShopName(shop);
        vo.setPhone(phone);
        vo.setStatus(status);
        vo.setRemark(remark);
        return vo;
    }

    static String channelLabel(String code) {
        if ("hour".equals(code)) {
            return "抖音小时达";
        }
        if ("flagship".equals(code)) {
            return "抖音旗舰店";
        }
        return code == null ? "" : code;
    }

    private static LocalDateTime parseTime(String text, boolean endOfDay) {
        if (!StringUtils.hasText(text)) {
            return null;
        }
        String value = text.trim();
        try {
            if (value.length() <= 10) {
                LocalDate date = LocalDate.parse(value);
                return endOfDay ? date.atTime(23, 59, 59) : date.atStartOfDay();
            }
            return LocalDateTime.parse(value, TIME);
        } catch (DateTimeParseException ex) {
            throw new BusinessException("支付时间格式应为 yyyy-MM-dd HH:mm:ss");
        }
    }

    private static BigDecimal money(BigDecimal value, int scale) {
        return (value == null ? BigDecimal.ZERO : value).setScale(scale, RoundingMode.HALF_UP);
    }

    private AccrueChoice accrueChoice(AncSaleLineDTO dto, MappedProduct mapped, String product, String spec,
                                      String remark, BigDecimal qty) {
        String unit = text(dto.getAccrueUnit());
        if (!unit.isEmpty() && !"piece".equals(unit) && !"kg".equals(unit)) {
            throw new BusinessException("核算维度只能是按件或按重量");
        }
        BigDecimal basis = dto.getAccrueBasis();
        if (basis != null && basis.signum() < 0) {
            throw new BusinessException("核算值不能为负");
        }
        boolean typed = StringUtils.hasText(dto.getAccrueUnit()) || dto.getAccrueBasis() != null;
        if (unit.isEmpty() || basis == null) {
            AnchorCommissionCalculator.AccrueBasis derived = deriveAccrue(mapped, product, spec, remark, qty);
            if (unit.isEmpty()) {
                unit = derived.unit();
            }
            if (basis == null && unit.equals(derived.unit())) {
                basis = derived.basis();
            }
        }
        if ("piece".equals(unit) && basis != null) {
            basis = basis.setScale(2, RoundingMode.HALF_UP);
        }
        if ("kg".equals(unit) && basis != null) {
            basis = basis.setScale(6, RoundingMode.HALF_UP);
        }
        int locked = dto.getId() != null || typed ? 1 : 0;
        return new AccrueChoice(unit, basis, locked);
    }

    private AnchorCommissionCalculator.AccrueBasis deriveAccrue(MappedProduct mapped, String product, String spec,
                                                                String remark, BigDecimal qty) {
        List<AnchorCommissionCalculator.ProductRule> rules = AnchorCatalog.rules(jdbc);
        AnchorProductMaps.Hit hit;
        if (StringUtils.hasText(mapped.name()) || StringUtils.hasText(mapped.category())) {
            hit = AnchorProductMaps.fromMaintained(mapped.name(), mapped.category(), product, spec, rules);
        } else {
            hit = AnchorProductMaps.resolve(product, spec, remark, AnchorCatalog.maps(jdbc), rules);
        }
        return AnchorCommissionCalculator.accrueBasis(hit.rule(), hit.grams(), qty);
    }

    private MappedProduct mappedProduct(AncSaleLineDTO dto, String product, String spec, String remark) {
        String name = clip(text(dto.getStandardName()), 200);
        String category = text(dto.getCategory());
        if (!category.isEmpty() && !CATEGORIES.contains(category)) {
            throw new BusinessException("分类不正确");
        }
        if (dto.getId() == null && name.isEmpty() && category.isEmpty()) {
            AnchorProductMaps.Hit hit = AnchorProductMaps.resolve(product, spec, remark,
                    AnchorCatalog.maps(jdbc), AnchorCatalog.rules(jdbc));
            if (hit.rule() != null) {
                name = clip(hit.rule().keyword() == null ? "" : hit.rule().keyword(), 200);
                category = hit.rule().category() == null ? "" : hit.rule().category();
            }
            return new MappedProduct(name, category, 0);
        }
        return new MappedProduct(name, category, 1);
    }

    private static String clip(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }

    private record MappedProduct(String name, String category, int locked) {
    }

    private record AccrueChoice(String unit, BigDecimal basis, int locked) {
    }

    private static LocalDateTime time(Timestamp value) {
        return value == null ? null : value.toLocalDateTime();
    }

    private static String text(String value) {
        return value == null ? "" : value.trim();
    }

    private static int pageNum(Integer pageNum) {
        return pageNum == null || pageNum < 1 ? 1 : pageNum;
    }

    private static int pageSize(Integer pageSize) {
        return pageSize == null || pageSize < 1 ? 10 : Math.min(pageSize, 200);
    }

    private static String currentUser() {
        String name = SecurityUtils.getCurrentUsername();
        return StringUtils.hasText(name) ? name : "";
    }

    private record ResolvedAnchor(Long anchorId, String talentId, String talentName, String channelCode, String shopName) {
    }

    private record SaleFilter(String where, List<Object> args) {
    }
}
