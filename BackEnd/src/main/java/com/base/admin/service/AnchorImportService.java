package com.base.admin.service;

import com.base.admin.domain.vo.AncImportResultVO;
import com.base.admin.exception.BusinessException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.base.admin.service.AnchorImportSupport.FanRead;
import com.base.admin.service.AnchorImportSupport.FanRow;
import com.base.admin.service.AnchorImportSupport.LiveRow;
import com.base.admin.service.AnchorImportSupport.HostRow;
import com.base.admin.service.AnchorImportSupport.RateRead;
import com.base.admin.service.AnchorImportSupport.RateRow;
import com.base.admin.service.AnchorImportSupport.RefundRow;
import com.base.admin.service.AnchorImportSupport.SaleRow;
import com.base.admin.service.AnchorImportSupport.ScheduleRow;
import com.base.admin.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class AnchorImportService {

    private static final String SCHEDULE_IMAGE_PROMPT = """
            这是一张主播排班表截图。只输出 JSON，不要解释。
            格式：{"year":2026,"dates":["11月21日"],"rows":[{"time":"12:00-14:00","shop":"旗舰店","names":["马雪琴"]}]}
            dates 按表头从左到右，不要写星期。
            rows 只保留带时间段和店铺的行。全天培训、试播半小时、试播两小时不要。
            names 与 dates 一一对应，空格子用空字符串。时间保留原样。店铺只写旗舰店或小时达。
            year 从表标题读取，没有就填 0。
            """;

    private final JdbcTemplate jdbc;
    private final AnchorPeriodLock periodLock;
    private final AnchorCommissionService anchorCommissionService;
    private final AiChatService aiChatService;
    private final ObjectMapper objectMapper;
    private final AnchorLiveService anchorLiveService;
    private final AnchorRosterService anchorRosterService;

    public byte[] template(String type) {
        try {
            return AnchorImportSupport.template(type);
        } catch (IllegalArgumentException ex) {
            throw new BusinessException("没有这种导入模板");
        }
    }

    @Transactional
    public AncImportResultVO importFile(String type, MultipartFile file, String channelCode) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("请选择文件");
        }
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase();
        String channel = AnchorImportSupport.channelCode(channelCode);
        if ("schedule".equals(type) && isImage(name)) {
            return importScheduleImage(file, channel);
        }
        if (!name.endsWith(".xlsx")) {
            throw new BusinessException("请上传 xlsx 文件");
        }
        if ("sale".equals(type) && channel.isBlank()) {
            throw new BusinessException("导入销售明细要先选择渠道");
        }
        AncImportResultVO result = new AncImportResultVO();
        try (InputStream in = file.getInputStream(); Workbook wb = new XSSFWorkbook(in)) {
            switch (type) {
                case "host" -> importHosts(wb, result);
                case "sale" -> importSales(wb, channel, result);
                case "refund" -> importRefunds(wb, result);
                case "schedule" -> importSchedules(wb, channel, result);
                case "fan" -> importFans(wb, channel, result);
                case "live" -> importLive(wb, result);
                case "rate" -> importRates(wb, result);
                default -> throw new BusinessException("没有这种导入");
            }
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessException("Excel 打不开，请另存为 xlsx 后再传");
        }
        return result;
    }

    private void importHosts(Workbook wb, AncImportResultVO result) {
        List<String> errors = new ArrayList<>();
        for (HostRow row : AnchorImportSupport.readHosts(wb, errors)) {
            Long id = findAnchor(row.name());
            if (id == null) {
                jdbc.update("""
                        INSERT INTO anc_anchor
                          (anchor_name, douyin_id, douyin_nickname, channel_code, shop_name, phone, status, remark, create_by, is_active)
                        VALUES (?, '', '', '', '', ?, ?, ?, ?, 1)
                        """, row.name(), row.phone(), row.status(), row.remark(), user());
                result.setInserted(result.getInserted() + 1);
            } else {
                jdbc.update("""
                        UPDATE anc_anchor
                        SET phone = CASE WHEN ? = '' THEN phone ELSE ? END,
                            remark = CASE WHEN ? = '' THEN remark ELSE ? END,
                            status = ?, update_by = ?
                        WHERE id = ? AND is_active = 1
                        """, row.phone(), row.phone(), row.remark(), row.remark(), row.status(), user(), id);
                result.setUpdated(result.getUpdated() + 1);
            }
        }
        errors.forEach(result::error);
    }

    private void importSales(Workbook wb, String channel, AncImportResultVO result) {
        List<String> errors = new ArrayList<>();
        List<SaleRow> rows = AnchorImportSupport.readSales(wb, channel, errors);
        errors.forEach(result::error);
        Map<String, Long> anchors = new HashMap<>();
        List<AnchorCommissionCalculator.ProductRule> standards = AnchorCatalog.rules(jdbc);
        List<AnchorProductMaps.MapRule> maps = AnchorCatalog.maps(jdbc);
        for (SaleRow row : rows) {
            if (row.channelCode() == null || row.channelCode().isBlank()) {
                result.error("子订单 " + row.subOrderNo() + " 没有渠道");
                continue;
            }
            long anchorId = 0;
            if (AnchorImportSupport.personName(row.anchorName())) {
                anchorId = ensureAnchor(row.anchorName(), anchors);
            }
            BigDecimal qty = scale(row.qty(), 2);
            BigDecimal price = scale(row.unitPrice(), 2);
            BigDecimal payable = scale(row.payable(), 2);
            BigDecimal freight = scale(row.freight(), 2);
            BigDecimal net = AnchorCommissionCalculator.netGmv(payable, freight, BigDecimal.ZERO);
            Timestamp pay = row.payTime() == null ? null : Timestamp.valueOf(row.payTime());
            String product = trim(row.productName(), 200);
            String spec = trim(row.spec(), 200);
            String remark = trim(AnchorImportSupport.merchantNote(row.merchantRemark()), 200);
            AnchorProductMaps.Hit hit = AnchorProductMaps.resolve(product, spec, remark, maps, standards);
            String standardName = hit.rule() == null || hit.rule().keyword() == null ? "" : trim(hit.rule().keyword(), 200);
            String category = hit.rule() == null || hit.rule().category() == null ? "" : trim(hit.rule().category(), 16);
            Long id = oneLong("SELECT id FROM anc_sale_line WHERE is_active = 1 AND sub_order_no = ? LIMIT 1", row.subOrderNo());
            if (refused(result, "子订单 " + row.subOrderNo() + " ",
                    () -> periodLock.assertSaleWritable(id, row.payTime(), row.channelCode()))) {
                continue;
            }
            if (id == null) {
                jdbc.update("""
                        INSERT INTO anc_sale_line
                          (parent_order_no, sub_order_no, pay_time, product_name, spec, standard_name, category, map_locked,
                           qty, unit_price, payable, freight, refund_amount, net_amount, order_status, talent_id, talent_name,
                           after_sale_status, traffic_type, anchor_id, channel_code, shop_name, remark, create_by, is_active)
                        VALUES (?, ?, ?, ?, ?, ?, ?, 0, ?, ?, ?, ?, 0, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1)
                        """, text(row.parentOrderNo(), row.subOrderNo()), row.subOrderNo(), pay, product, spec,
                        standardName, category, qty, price, payable, freight, net, trim(row.orderStatus(), 32),
                        trim(row.talentId(), 32), trim(row.talentName(), 80), trim(row.afterSaleStatus(), 64),
                        trim(row.trafficType(), 32), anchorId, row.channelCode(), trim(row.shopName(), 80), remark, user());
                result.setInserted(result.getInserted() + 1);
            } else {
                Integer locked = jdbc.queryForObject(
                        "SELECT map_locked FROM anc_sale_line WHERE id = ?", Integer.class, id);
                if (locked != null && locked == 1) {
                    jdbc.update("""
                            UPDATE anc_sale_line
                            SET parent_order_no = ?, pay_time = ?, product_name = ?, spec = ?, qty = ?, unit_price = ?,
                                payable = ?, freight = ?, net_amount = ?, order_status = ?, talent_id = ?, talent_name = ?,
                                after_sale_status = ?, traffic_type = ?, anchor_id = ?, channel_code = ?, shop_name = ?,
                                remark = ?, update_by = ?
                            WHERE id = ? AND is_active = 1
                            """, text(row.parentOrderNo(), row.subOrderNo()), pay, product, spec, qty, price, payable, freight,
                            net, trim(row.orderStatus(), 32), trim(row.talentId(), 32), trim(row.talentName(), 80),
                            trim(row.afterSaleStatus(), 64), trim(row.trafficType(), 32), anchorId, row.channelCode(),
                            trim(row.shopName(), 80), remark, user(), id);
                } else {
                    jdbc.update("""
                            UPDATE anc_sale_line
                            SET parent_order_no = ?, pay_time = ?, product_name = ?, spec = ?, standard_name = ?, category = ?,
                                qty = ?, unit_price = ?, payable = ?, freight = ?, net_amount = ?, order_status = ?,
                                talent_id = ?, talent_name = ?, after_sale_status = ?, traffic_type = ?, anchor_id = ?,
                                channel_code = ?, shop_name = ?, remark = ?, update_by = ?
                            WHERE id = ? AND is_active = 1 AND map_locked = 0
                            """, text(row.parentOrderNo(), row.subOrderNo()), pay, product, spec, standardName, category,
                            qty, price, payable, freight, net, trim(row.orderStatus(), 32), trim(row.talentId(), 32),
                            trim(row.talentName(), 80), trim(row.afterSaleStatus(), 64), trim(row.trafficType(), 32),
                            anchorId, row.channelCode(), trim(row.shopName(), 80), remark, user(), id);
                }
                result.setUpdated(result.getUpdated() + 1);
            }
        }
        noteAnchors(anchors, result);
        anchorRosterService.syncSaleAnchors();
    }

    private void importRefunds(Workbook wb, AncImportResultVO result) {
        List<String> errors = new ArrayList<>();
        List<RefundRow> rows = AnchorImportSupport.readRefunds(wb, errors);
        errors.forEach(result::error);
        for (RefundRow row : rows) {
            Timestamp arrival = stamp(row.arrivalTime());
            Long id = row.afterSaleNo().isBlank()
                    ? oneLong("SELECT id FROM anc_refund WHERE is_active = 1 AND sub_order_no = ? LIMIT 1", row.subOrderNo())
                    : oneLong("""
                    SELECT id FROM anc_refund WHERE is_active = 1 AND after_sale_no = ? AND sub_order_no = ? LIMIT 1
                    """, row.afterSaleNo(), row.subOrderNo());
            if (refused(result, "售后单 " + row.afterSaleNo() + " ",
                    () -> periodLock.assertRefundWritable(id, row.subOrderNo()))) {
                continue;
            }
            BigDecimal amount = scale(row.amount(), 2);
            BigDecimal payable = scale(row.payable(), 2);
            BigDecimal freight = scale(row.freight(), 2);
            BigDecimal refundFreight = scale(row.refundFreight(), 2);
            Object[] values = refundImportArgs(row, amount, payable, freight, refundFreight, arrival);
            if (id == null) {
                Object[] insert = new Object[values.length + 1];
                System.arraycopy(values, 0, insert, 0, values.length);
                insert[values.length] = user();
                jdbc.update("""
                        INSERT INTO anc_refund
                          (after_sale_no, order_no, sub_order_no, product_name, product_id, payable_amount, freight_amount,
                           pay_discount, tax_amount, ship_status, after_sale_type, refund_goods_amount, refund_freight_amount,
                           refund_pay_discount, refund_tax_amount, after_sale_status, apply_time, refund_method,
                           voucher_uploaded, after_sale_reason, reason_tag, return_logistics_no, return_exception,
                           return_ship_time, return_logistics_company, auto_deadline, agree_time, merchant_refund_time,
                           arrival_time, close_time, return_address, return_contact, return_phone, arbitration_status,
                           dispute_party, fast_refund, reject_sign_refund, ship_logistics_no, ship_logistics_status,
                           exchange_logistics_no, return_logistics_status, finish_time, order_remark, buyer_remark,
                           merchant_code, shop_name, row_tag, refund_time, remark, operator_name, negotiate_log,
                           exchange_product, create_by, is_active)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1)
                        """, insert);
                result.setInserted(result.getInserted() + 1);
            } else {
                Object[] update = new Object[values.length + 1];
                System.arraycopy(values, 0, update, 0, values.length);
                update[values.length] = user();
                update = java.util.Arrays.copyOf(update, update.length + 1);
                update[update.length - 1] = id;
                jdbc.update("""
                        UPDATE anc_refund
                        SET after_sale_no = ?, order_no = ?, sub_order_no = ?, product_name = ?, product_id = ?,
                            payable_amount = ?, freight_amount = ?, pay_discount = ?, tax_amount = ?, ship_status = ?,
                            after_sale_type = ?, refund_goods_amount = ?, refund_freight_amount = ?, refund_pay_discount = ?,
                            refund_tax_amount = ?, after_sale_status = ?, apply_time = ?, refund_method = ?,
                            voucher_uploaded = ?, after_sale_reason = ?, reason_tag = ?, return_logistics_no = ?,
                            return_exception = ?, return_ship_time = ?, return_logistics_company = ?, auto_deadline = ?,
                            agree_time = ?, merchant_refund_time = ?, arrival_time = ?, close_time = ?, return_address = ?,
                            return_contact = ?, return_phone = ?, arbitration_status = ?, dispute_party = ?, fast_refund = ?,
                            reject_sign_refund = ?, ship_logistics_no = ?, ship_logistics_status = ?, exchange_logistics_no = ?,
                            return_logistics_status = ?, finish_time = ?, order_remark = ?, buyer_remark = ?, merchant_code = ?,
                            shop_name = ?, row_tag = ?, refund_time = ?, remark = ?, operator_name = ?, negotiate_log = ?,
                            exchange_product = ?, update_by = ?
                        WHERE id = ? AND is_active = 1
                        """, update);
                result.setUpdated(result.getUpdated() + 1);
            }
        }
    }

    private void importSchedules(Workbook wb, String channel, AncImportResultVO result) {
        List<String> errors = new ArrayList<>();
        saveSchedules(AnchorImportSupport.readSchedules(wb, channel, errors), errors, result);
        anchorLiveService.relinkLiveSessions(result);
    }

    private void importLive(Workbook wb, AncImportResultVO result) {
        List<String> errors = new ArrayList<>();
        List<LiveRow> rows = AnchorImportSupport.readLiveSessions(wb, errors);
        errors.forEach(result::error);
        for (LiveRow row : rows) {
            Timestamp start = Timestamp.valueOf(row.start());
            Timestamp end = row.end() == null ? null : Timestamp.valueOf(row.end());
            Long id = oneLong("""
                    SELECT id FROM anc_live_session
                    WHERE is_active = 1 AND douyin_no = ? AND live_start = ? LIMIT 1
                    """, row.douyinNo(), start);
            if (refused(result, row.douyinNo() + " " + row.start() + " ",
                    () -> periodLock.assertLiveWritable(id, row.start(), ""))) {
                continue;
            }
            if (id == null) {
                jdbc.update("""
                        INSERT INTO anc_live_session
                          (account_name, douyin_no, live_start, live_end, duration_minutes, exposure_users, exposure_count,
                           watch_users, watch_count, peak_online, avg_online, avg_watch_minutes, comment_count,
                           new_group_count, new_fan_count, remark, create_by, is_active)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, '', ?, 1)
                        """, trim(row.accountName(), 80), trim(row.douyinNo(), 40), start, end, row.durationMinutes(),
                        row.exposureUsers(), row.exposureCount(), row.watchUsers(), row.watchCount(), row.peakOnline(),
                        row.avgOnline(), row.avgWatchMinutes(), row.commentCount(), row.newGroupCount(),
                        row.newFanCount(), user());
                result.setInserted(result.getInserted() + 1);
            } else {
                jdbc.update("""
                        UPDATE anc_live_session
                        SET account_name = ?, live_end = ?, duration_minutes = ?, exposure_users = ?, exposure_count = ?,
                            watch_users = ?, watch_count = ?, peak_online = ?, avg_online = ?, avg_watch_minutes = ?,
                            comment_count = ?, new_group_count = ?, new_fan_count = ?, update_by = ?
                        WHERE id = ? AND is_active = 1
                        """, trim(row.accountName(), 80), end, row.durationMinutes(), row.exposureUsers(),
                        row.exposureCount(), row.watchUsers(), row.watchCount(), row.peakOnline(), row.avgOnline(),
                        row.avgWatchMinutes(), row.commentCount(), row.newGroupCount(), row.newFanCount(), user(), id);
                result.setUpdated(result.getUpdated() + 1);
            }
        }
        anchorLiveService.relinkLiveSessions(result);
    }

    private void importFans(Workbook wb, String channel, AncImportResultVO result) {
        FanRead read = AnchorImportSupport.readFans(wb, channel);
        int before = result.getInserted() + result.getUpdated();
        saveSchedules(read.sessions(), read.errors(), result);
        if (result.getInserted() + result.getUpdated() > before) {
            result.note("场次上的新增粉丝数写进了对应排班");
        }
        for (FanRow row : read.people()) {
            if (AnchorWeekCalculator.excludedFan(row.douyinNo())) {
                continue;
            }
            Timestamp start = Timestamp.valueOf(row.liveStart());
            Long id = oneLong("""
                    SELECT id FROM anc_fan WHERE is_active = 1 AND douyin_no = ? AND live_start = ? LIMIT 1
                    """, row.douyinNo(), start);
            if (refused(result, row.douyinNo() + " ",
                    () -> periodLock.assertFanWritable(id, row.liveStart()))) {
                continue;
            }
            if (id == null) {
                jdbc.update("""
                        INSERT INTO anc_fan (douyin_no, nickname, live_start, remark, create_by, is_active)
                        VALUES (?, ?, ?, '', ?, 1)
                        """, trim(row.douyinNo(), 40), trim(row.nickname(), 80), start, user());
                result.setInserted(result.getInserted() + 1);
            } else {
                jdbc.update("""
                        UPDATE anc_fan SET nickname = ?, update_by = ? WHERE id = ? AND is_active = 1
                        """, trim(row.nickname(), 80), user(), id);
                result.setUpdated(result.getUpdated() + 1);
            }
        }
    }

    private void importRates(Workbook wb, AncImportResultVO result) {
        RateRead read = AnchorImportSupport.readRates(wb);
        read.errors().forEach(result::error);
        Map<String, Long> existing = new HashMap<>();
        jdbc.query("SELECT id, product_name FROM anc_product_rate WHERE is_active = 1", rs -> {
            existing.putIfAbsent(AnchorCommissionCalculator.normalizeName(rs.getString("product_name")), rs.getLong("id"));
        });
        for (RateRow row : read.rates()) {
            String name = trim(row.name(), 200);
            String key = AnchorCommissionCalculator.normalizeName(name);
            Long id = existing.get(key);
            BigDecimal amount = row.amount() == null ? BigDecimal.ZERO : row.amount().setScale(4, RoundingMode.HALF_UP);
            if (id == null) {
                jdbc.update("""
                        INSERT INTO anc_product_rate
                          (sort_no, product_name, category, amount, unit, gram_weight, accrue, status, remark, create_by, is_active)
                        VALUES (0, ?, ?, ?, ?, ?, ?, 0, ?, ?, 1)
                        """, name, row.category(), amount, row.unit(), row.grams(), row.accrue(),
                        trim(row.remark(), 500), user());
                existing.put(key, 0L);
                result.setInserted(result.getInserted() + 1);
            } else if (id > 0) {
                jdbc.update("""
                        UPDATE anc_product_rate
                        SET category = ?, amount = ?, unit = ?, gram_weight = ?, accrue = ?, remark = ?, update_by = ?
                        WHERE id = ? AND is_active = 1
                        """, row.category(), amount, row.unit(), row.grams(), row.accrue(),
                        trim(row.remark(), 500), user(), id);
                result.setUpdated(result.getUpdated() + 1);
            }
        }
        result.setProducts(anchorCommissionService.ensureProductNames(read.names()));
    }

    private void saveSchedules(List<ScheduleRow> rows, List<String> errors, AncImportResultVO result) {
        errors.forEach(result::error);
        Map<String, Long> anchors = new HashMap<>();
        for (ScheduleRow row : rows) {
            long anchorId = ensureAnchor(row.anchorName(), anchors);
            Timestamp start = Timestamp.valueOf(row.start());
            Timestamp end = Timestamp.valueOf(row.end());
            Long id = oneLong("""
                    SELECT id FROM anc_schedule
                    WHERE is_active = 1 AND anchor_id = ? AND channel_code = ? AND live_start = ? LIMIT 1
                    """, anchorId, row.channelCode(), start);
            if (refused(result, row.anchorName() + " " + row.start() + " ",
                    () -> periodLock.assertScheduleWritable(id, row.start(), row.end(), row.channelCode()))) {
                continue;
            }
            if (id == null) {
                jdbc.update("""
                        INSERT INTO anc_schedule
                          (anchor_id, channel_code, live_start, live_end, summary_fan_count, confirmed_fan_count,
                           remark, create_by, is_active)
                        VALUES (?, ?, ?, ?, ?, NULL, ?, ?, 1)
                        """, anchorId, row.channelCode(), start, end, row.fans(), trim(row.remark(), 500), user());
                result.setInserted(result.getInserted() + 1);
            } else if (row.fans() == null) {
                jdbc.update("""
                        UPDATE anc_schedule
                        SET live_end = ?, remark = CASE WHEN ? = '' THEN remark ELSE ? END, update_by = ?
                        WHERE id = ? AND is_active = 1
                        """, end, text(row.remark(), ""), text(row.remark(), ""), user(), id);
                result.setUpdated(result.getUpdated() + 1);
            } else {
                jdbc.update("""
                        UPDATE anc_schedule
                        SET live_end = ?, summary_fan_count = ?,
                            remark = CASE WHEN ? = '' THEN remark ELSE ? END, update_by = ?
                        WHERE id = ? AND is_active = 1
                        """, end, row.fans(), text(row.remark(), ""), text(row.remark(), ""), user(), id);
                result.setUpdated(result.getUpdated() + 1);
            }
        }
        noteAnchors(anchors, result);
    }

    private long ensureAnchor(String name, Map<String, Long> cache) {
        Long cached = cache.get(name);
        if (cached != null) {
            return cached;
        }
        Long id = findAnchor(name);
        boolean created = false;
        if (id == null) {
            jdbc.update("""
                    INSERT INTO anc_anchor
                      (anchor_name, douyin_id, douyin_nickname, channel_code, shop_name, phone, status, remark, create_by, is_active)
                    VALUES (?, '', '', '', '', '', 0, '', ?, 1)
                    """, name, user());
            id = findAnchor(name);
            created = true;
        }
        cache.put(name, id);
        if (created) {
            cache.merge("\0created", 1L, Long::sum);
        }
        return id;
    }

    private void noteAnchors(Map<String, Long> cache, AncImportResultVO result) {
        Long created = cache.get("\0created");
        if (created != null && created > 0) {
            result.note("按表里的姓名补了 " + created + " 个主播，主播不挂渠道");
        }
    }

    private Long findAnchor(String name) {
        return oneLong("SELECT id FROM anc_anchor WHERE is_active = 1 AND anchor_name = ? ORDER BY id LIMIT 1", name);
    }

    private Long oneLong(String sql, Object... args) {
        List<Long> rows = jdbc.query(sql, (rs, row) -> rs.getLong(1), args);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private static Object[] refundImportArgs(RefundRow row, BigDecimal amount, BigDecimal payable, BigDecimal freight,
                                              BigDecimal refundFreight, Timestamp arrival) {
        return new Object[]{
                trim(row.afterSaleNo(), 40), trim(row.orderNo(), 40), row.subOrderNo(),
                trim(row.productName(), 200), trim(row.productId(), 40), payable, freight,
                trim(row.payDiscount(), 32), scale(row.taxAmount(), 2), trim(row.shipStatus(), 32),
                trim(row.afterSaleType(), 32), amount, refundFreight, trim(row.refundPayDiscount(), 32),
                scale(row.refundTax(), 2), trim(row.status(), 64), stamp(row.applyTime()), trim(row.refundMethod(), 32),
                trim(row.voucherUploaded(), 16), trim(row.reason(), 200), trim(row.reasonTag(), 100),
                trim(row.returnLogisticsNo(), 64), trim(row.returnException(), 64), stamp(row.returnShipTime()),
                trim(row.returnLogisticsCompany(), 64), stamp(row.autoDeadline()), stamp(row.agreeTime()),
                stamp(row.merchantRefundTime()), arrival, stamp(row.closeTime()), trim(row.returnAddress(), 255),
                trim(row.returnContact(), 50), trim(row.returnPhone(), 32), trim(row.arbitrationStatus(), 32),
                trim(row.disputeParty(), 64), trim(row.fastRefund(), 8), trim(row.rejectSignRefund(), 8),
                trim(row.shipLogisticsNo(), 64), trim(row.shipLogisticsStatus(), 32), trim(row.exchangeLogisticsNo(), 64),
                trim(row.returnLogisticsStatus(), 32), stamp(row.finishTime()), trim(row.orderRemark(), 500),
                trim(row.buyerRemark(), 500), trim(row.merchantCode(), 40), trim(row.shopName(), 80),
                trim(row.rowTag(), 100), arrival, trim(row.remark(), 500), trim(row.operatorName(), 200),
                trim(row.negotiateLog(), 1000), trim(row.exchangeProduct(), 200)
        };
    }

    private static BigDecimal scale(BigDecimal value, int digits) {
        return (value == null ? BigDecimal.ZERO : value).setScale(digits, RoundingMode.HALF_UP);
    }

    private static String text(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private static String trim(String value, int max) {
        String text = value == null ? "" : value.trim();
        return text.length() <= max ? text : text.substring(0, max);
    }

    private AncImportResultVO importScheduleImage(MultipartFile file, String channel) {
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (Exception ex) {
            throw new BusinessException("图片读不出来");
        }
        String mime = file.getContentType();
        String filename = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase();
        if (!StringUtils.hasText(mime) || !mime.startsWith("image/")) {
            mime = filename.endsWith(".png") ? "image/png" : filename.endsWith(".webp") ? "image/webp" : "image/jpeg";
        }
        String raw = aiChatService.askAboutImage(bytes, mime, SCHEDULE_IMAGE_PROMPT);
        JsonNode root;
        try {
            root = objectMapper.readTree(AnchorImportSupport.jsonObject(raw));
        } catch (Exception ex) {
            throw new BusinessException("排班截图没有识别成表格，请改传同样版式的 Excel");
        }
        if (root == null || !root.has("rows")) {
            throw new BusinessException("排班截图没有识别成表格，请改传同样版式的 Excel");
        }
        int year = root.path("year").asInt(0);
        String title = year > 2000 ? "主播排班表（" + year + "）" : "主播排班表";
        List<String> dates = new ArrayList<>();
        root.path("dates").forEach(item -> dates.add(item.asText("")));
        List<List<String>> body = new ArrayList<>();
        root.path("rows").forEach(item -> {
            List<String> cells = new ArrayList<>();
            cells.add(item.path("time").asText(""));
            cells.add(item.path("shop").asText(""));
            item.path("names").forEach(name -> cells.add(name.asText("")));
            body.add(cells);
        });
        AncImportResultVO result = new AncImportResultVO();
        List<String> errors = new ArrayList<>();
        try (Workbook wb = AnchorImportSupport.scheduleGrid(title, dates, body)) {
            saveSchedules(AnchorImportSupport.readSchedules(wb, channel, errors), errors, result);
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessException("排班截图没有识别成表格，请改传同样版式的 Excel");
        }
        result.note("排班来自截图，请核对主播、店铺和时间");
        return result;
    }

    private static boolean refused(AncImportResultVO result, String label, Runnable check) {
        try {
            check.run();
            return false;
        } catch (BusinessException ex) {
            result.error(label + ex.getMessage());
            return true;
        }
    }

    private static boolean isImage(String name) {
        return name.endsWith(".png") || name.endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".webp");
    }

    private static Timestamp stamp(LocalDateTime time) {
        return time == null ? null : Timestamp.valueOf(time);
    }

    private static String user() {
        String name = SecurityUtils.getCurrentUsername();
        return StringUtils.hasText(name) ? name : "";
    }
}
