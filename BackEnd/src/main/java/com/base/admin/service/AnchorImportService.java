package com.base.admin.service;

import com.base.admin.domain.vo.AncImportResultVO;
import com.base.admin.exception.BusinessException;
import com.base.admin.service.AnchorImportSupport.FanRead;
import com.base.admin.service.AnchorImportSupport.FanRow;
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
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class AnchorImportService {

    private final JdbcTemplate jdbc;
    private final AnchorCommissionService anchorCommissionService;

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
            throw new BusinessException("请选择 Excel 文件");
        }
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase();
        if (!name.endsWith(".xlsx")) {
            throw new BusinessException("请上传 xlsx 文件");
        }
        String channel = AnchorImportSupport.channelCode(channelCode);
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
        List<String> names = new ArrayList<>();
        Map<String, Long> anchors = new HashMap<>();
        for (SaleRow row : rows) {
            if (row.channelCode() == null || row.channelCode().isBlank()) {
                result.error("子订单 " + row.subOrderNo() + " 没有渠道");
                continue;
            }
            names.add(row.productName());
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
            Long id = oneLong("SELECT id FROM anc_sale_line WHERE is_active = 1 AND sub_order_no = ? LIMIT 1", row.subOrderNo());
            if (id == null) {
                jdbc.update("""
                        INSERT INTO anc_sale_line
                          (parent_order_no, sub_order_no, pay_time, product_name, spec, qty, unit_price, payable, freight,
                           refund_amount, net_amount, order_status, talent_id, talent_name, after_sale_status, traffic_type,
                           anchor_id, channel_code, shop_name, remark, create_by, is_active)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?, ?, ?, ?, ?, ?, ?, ?, ?, '', ?, 1)
                        """, text(row.parentOrderNo(), row.subOrderNo()), row.subOrderNo(), pay, trim(row.productName(), 200),
                        trim(row.spec(), 200), qty, price, payable, freight, net, trim(row.orderStatus(), 32),
                        trim(row.talentId(), 32), trim(row.talentName(), 80), trim(row.afterSaleStatus(), 64),
                        trim(row.trafficType(), 32), anchorId, row.channelCode(), trim(row.shopName(), 80), user());
                result.setInserted(result.getInserted() + 1);
            } else {
                jdbc.update("""
                        UPDATE anc_sale_line
                        SET parent_order_no = ?, pay_time = ?, product_name = ?, spec = ?, qty = ?, unit_price = ?,
                            payable = ?, freight = ?, net_amount = ?, order_status = ?, talent_id = ?, talent_name = ?,
                            after_sale_status = ?, traffic_type = ?, anchor_id = ?, channel_code = ?, shop_name = ?,
                            update_by = ?
                        WHERE id = ? AND is_active = 1
                        """, text(row.parentOrderNo(), row.subOrderNo()), pay, trim(row.productName(), 200),
                        trim(row.spec(), 200), qty, price, payable, freight, net, trim(row.orderStatus(), 32),
                        trim(row.talentId(), 32), trim(row.talentName(), 80), trim(row.afterSaleStatus(), 64),
                        trim(row.trafficType(), 32), anchorId, row.channelCode(), trim(row.shopName(), 80), user(), id);
                result.setUpdated(result.getUpdated() + 1);
            }
        }
        result.setProducts(anchorCommissionService.ensureProductNames(names));
        noteAnchors(anchors, result);
    }

    private void importRefunds(Workbook wb, AncImportResultVO result) {
        List<String> errors = new ArrayList<>();
        List<RefundRow> rows = AnchorImportSupport.readRefunds(wb, errors);
        errors.forEach(result::error);
        List<String> names = new ArrayList<>();
        for (RefundRow row : rows) {
            if (StringUtils.hasText(row.productName())) {
                names.add(row.productName());
            }
            Timestamp time = row.refundTime() == null ? null : Timestamp.valueOf(row.refundTime());
            Long id = row.afterSaleNo().isBlank()
                    ? oneLong("SELECT id FROM anc_refund WHERE is_active = 1 AND sub_order_no = ? LIMIT 1", row.subOrderNo())
                    : oneLong("""
                    SELECT id FROM anc_refund WHERE is_active = 1 AND after_sale_no = ? AND sub_order_no = ? LIMIT 1
                    """, row.afterSaleNo(), row.subOrderNo());
            BigDecimal amount = scale(row.amount(), 2);
            if (id == null) {
                jdbc.update("""
                        INSERT INTO anc_refund
                          (after_sale_no, sub_order_no, refund_goods_amount, after_sale_status, product_name, refund_time,
                           remark, create_by, is_active)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, 1)
                        """, trim(row.afterSaleNo(), 40), row.subOrderNo(), amount, trim(row.status(), 64),
                        trim(row.productName(), 200), time, trim(row.remark(), 500), user());
                result.setInserted(result.getInserted() + 1);
            } else {
                jdbc.update("""
                        UPDATE anc_refund
                        SET refund_goods_amount = ?, after_sale_status = ?, product_name = ?, refund_time = ?,
                            remark = ?, update_by = ?
                        WHERE id = ? AND is_active = 1
                        """, amount, trim(row.status(), 64), trim(row.productName(), 200), time,
                        trim(row.remark(), 500), user(), id);
                result.setUpdated(result.getUpdated() + 1);
            }
        }
        result.setProducts(anchorCommissionService.ensureProductNames(names));
    }

    private void importSchedules(Workbook wb, String channel, AncImportResultVO result) {
        List<String> errors = new ArrayList<>();
        saveSchedules(AnchorImportSupport.readSchedules(wb, channel, errors), errors, result);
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

    private static String user() {
        String name = SecurityUtils.getCurrentUsername();
        return StringUtils.hasText(name) ? name : "";
    }
}
