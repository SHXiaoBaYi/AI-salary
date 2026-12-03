package com.base.admin.service;

import com.base.admin.common.PageResult;
import com.base.admin.domain.dto.AncFanDTO;
import com.base.admin.domain.dto.AncLiveQueryDTO;
import com.base.admin.domain.dto.AncFanQueryDTO;
import com.base.admin.domain.dto.AncRefundDTO;
import com.base.admin.domain.dto.AncRefundQueryDTO;
import com.base.admin.domain.dto.AncScheduleDTO;
import com.base.admin.domain.dto.AncScheduleQueryDTO;
import com.base.admin.domain.vo.AncFanVO;
import com.base.admin.domain.vo.AncImportResultVO;
import com.base.admin.domain.vo.AncLiveSessionVO;
import com.base.admin.domain.vo.AncRefundVO;
import com.base.admin.domain.vo.AncScheduleVO;
import com.base.admin.exception.BusinessException;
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
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class AnchorLiveService {

    private static final Set<String> CHANNELS = Set.of("hour", "flagship");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final JdbcTemplate jdbc;
    private final AnchorPeriodLock periodLock;
    private final AnchorRosterService anchorRosterService;

    public PageResult<AncRefundVO> pageRefunds(AncRefundQueryDTO query) {
        int pageNum = pageNum(query.getPageNum());
        int pageSize = pageSize(query.getPageSize());
        StringBuilder where = new StringBuilder(" WHERE is_active = 1");
        List<Object> args = new ArrayList<>();
        if (StringUtils.hasText(query.getAfterSaleNo())) {
            where.append(" AND after_sale_no LIKE ?");
            args.add("%" + query.getAfterSaleNo().trim() + "%");
        }
        if (StringUtils.hasText(query.getOrderNo())) {
            where.append(" AND order_no LIKE ?");
            args.add("%" + query.getOrderNo().trim() + "%");
        }
        if (StringUtils.hasText(query.getSubOrderNo())) {
            where.append(" AND sub_order_no LIKE ?");
            args.add("%" + query.getSubOrderNo().trim() + "%");
        }
        if (StringUtils.hasText(query.getAfterSaleStatus())) {
            where.append(" AND after_sale_status LIKE ?");
            args.add("%" + query.getAfterSaleStatus().trim() + "%");
        }
        if (StringUtils.hasText(query.getProductName())) {
            where.append(" AND product_name LIKE ?");
            args.add("%" + query.getProductName().trim() + "%");
        }
        Long total = jdbc.queryForObject("SELECT COUNT(1) FROM anc_refund" + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((pageNum - 1L) * pageSize);
        List<AncRefundVO> rows = jdbc.query("""
                SELECT id, after_sale_no, order_no, sub_order_no, product_name, product_id, payable_amount,
                       freight_amount, pay_discount, tax_amount, ship_status, after_sale_type, refund_goods_amount,
                       refund_freight_amount, refund_pay_discount, refund_tax_amount, after_sale_status, apply_time,
                       refund_method, voucher_uploaded, after_sale_reason, reason_tag, return_logistics_no,
                       return_exception, return_ship_time, return_logistics_company, auto_deadline, agree_time,
                       merchant_refund_time, arrival_time, close_time, return_address, return_contact, return_phone,
                       arbitration_status, dispute_party, fast_refund, reject_sign_refund, ship_logistics_no,
                       ship_logistics_status, exchange_logistics_no, return_logistics_status, finish_time,
                       order_remark, buyer_remark, remark, operator_name, negotiate_log, exchange_product,
                       merchant_code, shop_name, row_tag, refund_time
                FROM anc_refund
                """ + where + " ORDER BY id DESC LIMIT ? OFFSET ?",
                (rs, row) -> mapRefund(rs),
                pageArgs.toArray());
        periodLock.markRefunds(rows);
        return new PageResult<>(total == null ? 0 : total, rows);
    }

    @Transactional
    public void saveRefund(AncRefundDTO dto) {
        String status = dto.getAfterSaleStatus().trim();
        BigDecimal amount = dto.getRefundGoodsAmount().setScale(2, RoundingMode.HALF_UP);
        Timestamp arrival = dto.getArrivalTime() != null ? Timestamp.valueOf(dto.getArrivalTime())
                : dto.getRefundTime() == null ? null : Timestamp.valueOf(dto.getRefundTime());
        String user = currentUser();
        periodLock.assertRefundWritable(dto.getId(), dto.getSubOrderNo());
        if (dto.getId() == null) {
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
                    """, refundArgs(dto, amount, status, arrival, user));
            return;
        }
        Object[] updateArgs = refundArgs(dto, amount, status, arrival, user);
        Object[] withId = new Object[updateArgs.length + 1];
        System.arraycopy(updateArgs, 0, withId, 0, updateArgs.length - 1);
        withId[updateArgs.length - 1] = user;
        withId[updateArgs.length] = dto.getId();
        int rows = jdbc.update("""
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
                """, withId);
        if (rows == 0) {
            throw new BusinessException("退款记录不存在");
        }
    }

    @Transactional
    public void deleteRefund(Long id) {
        periodLock.assertRefundWritable(id, "");
        int rows = jdbc.update("""
                UPDATE anc_refund SET is_active = 0, update_by = ? WHERE id = ? AND is_active = 1
                """, currentUser(), id);
        if (rows == 0) {
            throw new BusinessException("退款记录不存在");
        }
    }

    public PageResult<AncScheduleVO> pageSchedules(AncScheduleQueryDTO query) {
        int pageNum = pageNum(query.getPageNum());
        int pageSize = pageSize(query.getPageSize());
        StringBuilder where = new StringBuilder(" WHERE s.is_active = 1");
        List<Object> args = new ArrayList<>();
        if (query.getAnchorId() != null) {
            where.append(" AND s.anchor_id = ?");
            args.add(query.getAnchorId());
        }
        if (StringUtils.hasText(query.getChannelCode())) {
            where.append(" AND s.channel_code = ?");
            args.add(query.getChannelCode().trim());
        }
        LocalDateTime from = parseTime(query.getLiveStartFrom(), false);
        LocalDateTime to = parseTime(query.getLiveStartTo(), true);
        if (from != null) {
            where.append(" AND s.live_start >= ?");
            args.add(Timestamp.valueOf(from));
        }
        if (to != null) {
            where.append(" AND s.live_start <= ?");
            args.add(Timestamp.valueOf(to));
        }
        String fromSql = """
                FROM anc_schedule s
                LEFT JOIN anc_anchor a ON a.id = s.anchor_id AND a.is_active = 1
                """;
        Long total = jdbc.queryForObject("SELECT COUNT(1) " + fromSql + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((pageNum - 1L) * pageSize);
        List<AncScheduleVO> rows = jdbc.query("""
                SELECT s.id, s.anchor_id, a.anchor_name, s.channel_code, s.live_start, s.live_end,
                       s.summary_fan_count, s.confirmed_fan_count, s.remark
                """ + fromSql + where + " ORDER BY s.live_start DESC, s.id DESC LIMIT ? OFFSET ?",
                (rs, row) -> {
                    AncScheduleVO vo = new AncScheduleVO();
                    vo.setId(rs.getLong("id"));
                    vo.setAnchorId(rs.getLong("anchor_id"));
                    vo.setAnchorName(rs.getString("anchor_name"));
                    vo.setChannelCode(rs.getString("channel_code"));
                    vo.setChannelLabel(AnchorRosterService.channelLabel(vo.getChannelCode()));
                    Timestamp start = rs.getTimestamp("live_start");
                    Timestamp end = rs.getTimestamp("live_end");
                    vo.setLiveStart(start == null ? null : start.toLocalDateTime());
                    vo.setLiveEnd(end == null ? null : end.toLocalDateTime());
                    vo.setSummaryFanCount(number(rs.getObject("summary_fan_count")));
                    vo.setConfirmedFanCount(number(rs.getObject("confirmed_fan_count")));
                    vo.setRemark(rs.getString("remark"));
                    return vo;
                }, pageArgs.toArray());
        fillRawFans(rows);
        periodLock.markSchedules(rows);
        return new PageResult<>(total == null ? 0 : total, rows);
    }

    @Transactional
    public void saveSchedule(AncScheduleDTO dto) {
        if (!dto.getLiveEnd().isAfter(dto.getLiveStart())) {
            throw new BusinessException("下播时间必须晚于开播时间");
        }
        AnchorHit anchor = requireAnchor(dto.getAnchorId());
        String channel = dto.getChannelCode() == null ? "" : dto.getChannelCode().trim();
        if (!CHANNELS.contains(channel)) {
            throw new BusinessException("请在排班上选择渠道");
        }
        String user = currentUser();
        Timestamp start = Timestamp.valueOf(dto.getLiveStart());
        Timestamp end = Timestamp.valueOf(dto.getLiveEnd());
        periodLock.assertScheduleWritable(dto.getId(), dto.getLiveStart(), dto.getLiveEnd(), channel);
        if (dto.getId() == null) {
            jdbc.update("""
                    INSERT INTO anc_schedule
                      (anchor_id, channel_code, live_start, live_end, summary_fan_count, confirmed_fan_count,
                       remark, create_by, is_active)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, 1)
                    """, anchor.id(), channel, start, end, dto.getSummaryFanCount(), dto.getConfirmedFanCount(),
                    text(dto.getRemark()), user);
            relinkLiveSessions(null);
            return;
        }
        int rows = jdbc.update("""
                UPDATE anc_schedule
                SET anchor_id = ?, channel_code = ?, live_start = ?, live_end = ?, summary_fan_count = ?,
                    confirmed_fan_count = ?, remark = ?, update_by = ?
                WHERE id = ? AND is_active = 1
                """, anchor.id(), channel, start, end, dto.getSummaryFanCount(), dto.getConfirmedFanCount(),
                text(dto.getRemark()), user, dto.getId());
        if (rows == 0) {
            throw new BusinessException("排班不存在");
        }
        relinkLiveSessions(null);
    }

    @Transactional
    public void deleteSchedule(Long id) {
        periodLock.assertScheduleWritable(id, null, null, "");
        int rows = jdbc.update("""
                UPDATE anc_schedule SET is_active = 0, update_by = ? WHERE id = ? AND is_active = 1
                """, currentUser(), id);
        if (rows == 0) {
            throw new BusinessException("排班不存在");
        }
        relinkLiveSessions(null);
    }

    /** 直播详情的开播时间落在排班内，就挂上这场排班的主播，并把新增粉丝数写回排班。 */
    @Transactional
    public void relinkLiveSessions(AncImportResultVO result) {
        List<AnchorWeekCalculator.Session> schedules = jdbc.query("""
                SELECT id, anchor_id, channel_code, live_start, live_end
                FROM anc_schedule WHERE is_active = 1
                """, (rs, row) -> new AnchorWeekCalculator.Session(
                rs.getLong("id"), rs.getLong("anchor_id"), rs.getString("channel_code"),
                rs.getTimestamp("live_start").toLocalDateTime(),
                rs.getTimestamp("live_end").toLocalDateTime(), null, null));
        Set<Long> affected = new HashSet<>();
        jdbc.query("""
                SELECT DISTINCT schedule_id FROM anc_live_session
                WHERE is_active = 1 AND schedule_id > 0
                """, rs -> {
            affected.add(rs.getLong("schedule_id"));
        });
        List<long[]> lives = new ArrayList<>();
        List<String> accounts = new ArrayList<>();
        List<String> liveChannels = new ArrayList<>();
        List<LocalDateTime> starts = new ArrayList<>();
        jdbc.query("""
                SELECT id, account_name, live_start, channel_code FROM anc_live_session WHERE is_active = 1
                """, rs -> {
            lives.add(new long[]{rs.getLong("id"), 0L});
            accounts.add(rs.getString("account_name"));
            liveChannels.add(rs.getString("channel_code"));
            Timestamp start = rs.getTimestamp("live_start");
            starts.add(start == null ? null : start.toLocalDateTime());
        });
        int linked = 0;
        int open = 0;
        for (int i = 0; i < lives.size(); i++) {
            try {
                periodLock.assertLiveWritable(lives.get(i)[0], starts.get(i), liveChannels.get(i));
            } catch (BusinessException locked) {
                continue;
            }
            AnchorWeekCalculator.Session best = AnchorWeekCalculator.matchSession(
                    starts.get(i), AnchorImportSupport.channelCode(accounts.get(i)), schedules);
            long scheduleId = best == null ? 0L : best.id();
            long anchorId = best == null ? 0L : best.anchorId();
            String channel = best == null ? "" : best.channelCode();
            jdbc.update("""
                    UPDATE anc_live_session
                    SET schedule_id = ?, anchor_id = ?, channel_code = ?
                    WHERE id = ? AND is_active = 1
                    """, scheduleId, anchorId, channel == null ? "" : channel, lives.get(i)[0]);
            if (scheduleId > 0) {
                linked++;
                affected.add(scheduleId);
            } else {
                open++;
            }
        }
        for (Long scheduleId : affected) {
            try {
                periodLock.assertScheduleWritable(scheduleId, null, null, "");
            } catch (BusinessException locked) {
                continue;
            }
            Integer sum = jdbc.queryForObject("""
                    SELECT COALESCE(SUM(new_fan_count), 0) FROM anc_live_session
                    WHERE is_active = 1 AND schedule_id = ?
                    """, Integer.class, scheduleId);
            jdbc.update("""
                    UPDATE anc_schedule SET summary_fan_count = ? WHERE id = ? AND is_active = 1
                    """, sum == null ? 0 : sum, scheduleId);
        }
        if (result != null && !lives.isEmpty()) {
            result.note("按开播时间对上排班 " + linked + " 场，新增粉丝数写进了对应排班");
            if (open > 0) {
                result.note(open + " 场开播时间对不上排班，还没有主播");
            }
        }
        syncLiveFans();
        anchorRosterService.syncSaleAnchors();
        if (result != null) {
            result.note("直播详情的新增粉丝已写入新增粉丝");
        }
    }

    /** 每场直播详情的新增粉丝写成新增粉丝菜单里的一行，周核算按这个人数计。已发放的周不改。 */
    @Transactional
    public void syncLiveFans() {
        String user = currentUser();
        jdbc.update("""
                INSERT INTO anc_fan
                  (douyin_no, nickname, live_start, fan_count, live_session_id, remark, create_by, is_active)
                SELECT CASE WHEN TRIM(s.douyin_no) = '' THEN LEFT(CONCAT('live-', s.id), 40) ELSE LEFT(s.douyin_no, 40) END,
                       LEFT(s.account_name, 80), s.live_start, s.new_fan_count, s.id, '直播详情', ?, 1
                FROM anc_live_session s
                WHERE s.is_active = 1
                  AND NOT EXISTS (
                    SELECT 1 FROM anc_week_close c
                    WHERE c.is_active = 1 AND c.pay_status = 1
                      AND s.live_start >= c.week_start
                      AND s.live_start < DATE_ADD(c.week_end, INTERVAL 1 DAY)
                      AND (s.channel_code = '' OR s.channel_code = c.channel_code)
                  )
                ON DUPLICATE KEY UPDATE
                  douyin_no = VALUES(douyin_no),
                  nickname = VALUES(nickname),
                  live_start = VALUES(live_start),
                  fan_count = VALUES(fan_count),
                  remark = '直播详情',
                  is_active = 1,
                  update_by = VALUES(create_by)
                """, user);
        jdbc.update("""
                UPDATE anc_fan f
                LEFT JOIN anc_live_session s ON s.id = f.live_session_id AND s.is_active = 1
                SET f.is_active = 0, f.update_by = ?
                WHERE f.is_active = 1 AND f.live_session_id IS NOT NULL AND s.id IS NULL
                  AND NOT EXISTS (
                    SELECT 1 FROM anc_week_close c
                    WHERE c.is_active = 1 AND c.pay_status = 1
                      AND f.live_start >= c.week_start
                      AND f.live_start < DATE_ADD(c.week_end, INTERVAL 1 DAY)
                  )
                """, user);
    }

    public PageResult<AncLiveSessionVO> pageLiveSessions(AncLiveQueryDTO query) {
        int pageNum = pageNum(query.getPageNum());
        int pageSize = pageSize(query.getPageSize());
        StringBuilder where = new StringBuilder(" WHERE s.is_active = 1");
        List<Object> args = new ArrayList<>();
        if (StringUtils.hasText(query.getAccountName())) {
            where.append(" AND s.account_name LIKE ?");
            args.add("%" + query.getAccountName().trim() + "%");
        }
        if (StringUtils.hasText(query.getAnchorName())) {
            where.append(" AND a.anchor_name LIKE ?");
            args.add("%" + query.getAnchorName().trim() + "%");
        }
        LocalDateTime from = parseTime(query.getLiveStartFrom(), false);
        LocalDateTime to = parseTime(query.getLiveStartTo(), true);
        if (from != null) {
            where.append(" AND s.live_start >= ?");
            args.add(Timestamp.valueOf(from));
        }
        if (to != null) {
            where.append(" AND s.live_start <= ?");
            args.add(Timestamp.valueOf(to));
        }
        String fromSql = """
                FROM anc_live_session s
                LEFT JOIN anc_anchor a ON a.id = s.anchor_id AND a.is_active = 1
                LEFT JOIN anc_schedule sch ON sch.id = s.schedule_id AND sch.is_active = 1
                """;
        Long total = jdbc.queryForObject("SELECT COUNT(1) " + fromSql + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((pageNum - 1L) * pageSize);
        List<AncLiveSessionVO> rows = jdbc.query("""
                SELECT s.id, s.account_name, s.douyin_no, s.live_start, s.live_end, s.duration_minutes,
                       s.exposure_users, s.watch_users, s.peak_online, s.avg_online, s.avg_watch_minutes,
                       s.comment_count, s.new_group_count, s.new_fan_count, s.schedule_id, s.anchor_id,
                       a.anchor_name, s.channel_code, sch.live_start AS schedule_start, sch.live_end AS schedule_end
                """ + fromSql + where + " ORDER BY s.live_start DESC, s.id DESC LIMIT ? OFFSET ?",
                (rs, row) -> mapLive(rs), pageArgs.toArray());
        periodLock.markLives(rows);
        return new PageResult<>(total == null ? 0 : total, rows);
    }

    @Transactional
    public void deleteLiveSession(Long id) {
        periodLock.assertLiveWritable(id, null, "");
        Long scheduleId = oneSchedule(id);
        int rows = jdbc.update("""
                UPDATE anc_live_session SET is_active = 0, update_by = ? WHERE id = ? AND is_active = 1
                """, currentUser(), id);
        if (rows == 0) {
            throw new BusinessException("直播详情不存在");
        }
        if (scheduleId != null && scheduleId > 0) {
            try {
                periodLock.assertScheduleWritable(scheduleId, null, null, "");
                Integer sum = jdbc.queryForObject("""
                        SELECT COALESCE(SUM(new_fan_count), 0) FROM anc_live_session
                        WHERE is_active = 1 AND schedule_id = ?
                        """, Integer.class, scheduleId);
                jdbc.update("""
                        UPDATE anc_schedule SET summary_fan_count = ? WHERE id = ? AND is_active = 1
                        """, sum == null ? 0 : sum, scheduleId);
            } catch (BusinessException locked) {
                // 排班所在周已发放，汇总不动。下面仍回写未发放订单的归属。
            }
        }
        syncLiveFans();
        anchorRosterService.syncSaleAnchors();
    }

    public PageResult<AncFanVO> pageFans(AncFanQueryDTO query) {
        int pageNum = pageNum(query.getPageNum());
        int pageSize = pageSize(query.getPageSize());
        StringBuilder where = new StringBuilder(" WHERE is_active = 1");
        List<Object> args = new ArrayList<>();
        if (StringUtils.hasText(query.getDouyinNo())) {
            where.append(" AND douyin_no LIKE ?");
            args.add("%" + query.getDouyinNo().trim() + "%");
        }
        LocalDateTime from = parseTime(query.getLiveStartFrom(), false);
        LocalDateTime to = parseTime(query.getLiveStartTo(), true);
        if (from != null) {
            where.append(" AND live_start >= ?");
            args.add(Timestamp.valueOf(from));
        }
        if (to != null) {
            where.append(" AND live_start <= ?");
            args.add(Timestamp.valueOf(to));
        }
        Long total = jdbc.queryForObject("SELECT COUNT(1) FROM anc_fan" + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((pageNum - 1L) * pageSize);
        List<AncFanVO> rows = jdbc.query("""
                SELECT id, douyin_no, nickname, live_start, fan_count, live_session_id, remark
                FROM anc_fan
                """ + where + " ORDER BY live_start DESC, id DESC LIMIT ? OFFSET ?",
                (rs, row) -> mapFan(rs.getLong("id"), rs.getString("douyin_no"), rs.getString("nickname"),
                        rs.getTimestamp("live_start"), rs.getInt("fan_count"), rs.getObject("live_session_id"),
                        rs.getString("remark")),
                pageArgs.toArray());
        periodLock.markFans(rows);
        return new PageResult<>(total == null ? 0 : total, rows);
    }

    @Transactional
    public void saveFan(AncFanDTO dto) {
        String douyin = dto.getDouyinNo().trim();
        Timestamp start = Timestamp.valueOf(dto.getLiveStart());
        String user = currentUser();
        periodLock.assertFanWritable(dto.getId(), dto.getLiveStart());
        assertManualFan(dto.getId());
        if (dto.getId() == null) {
            jdbc.update("""
                    INSERT INTO anc_fan (douyin_no, nickname, live_start, remark, create_by, is_active)
                    VALUES (?, ?, ?, ?, ?, 1)
                    """, douyin, text(dto.getNickname()), start, text(dto.getRemark()), user);
            return;
        }
        int rows = jdbc.update("""
                UPDATE anc_fan
                SET douyin_no = ?, nickname = ?, live_start = ?, remark = ?, update_by = ?
                WHERE id = ? AND is_active = 1
                """, douyin, text(dto.getNickname()), start, text(dto.getRemark()), user, dto.getId());
        if (rows == 0) {
            throw new BusinessException("粉丝记录不存在");
        }
    }

    @Transactional
    public void deleteFan(Long id) {
        periodLock.assertFanWritable(id, null);
        assertManualFan(id);
        int rows = jdbc.update("""
                UPDATE anc_fan SET is_active = 0, update_by = ? WHERE id = ? AND is_active = 1
                """, currentUser(), id);
        if (rows == 0) {
            throw new BusinessException("粉丝记录不存在");
        }
    }

    private void fillRawFans(List<AncScheduleVO> rows) {
        List<LocalDateTime> starts = rows.stream().map(AncScheduleVO::getLiveStart).filter(item -> item != null).distinct().toList();
        Map<LocalDateTime, Integer> raw = new HashMap<>();
        if (!starts.isEmpty()) {
            String marks = String.join(",", starts.stream().map(item -> "?").toList());
            List<Object> args = new ArrayList<>();
            args.add(AnchorWeekCalculator.FAN_EXCLUDED_DOUYIN);
            starts.forEach(item -> args.add(Timestamp.valueOf(item)));
            jdbc.query("""
                    SELECT live_start, SUM(fan_count) AS cnt
                    FROM anc_fan
                    WHERE is_active = 1 AND live_session_id IS NULL AND douyin_no <> ? AND live_start IN (""" + marks + """
                    )
                    GROUP BY live_start
                    """, rs -> {
                Timestamp start = rs.getTimestamp("live_start");
                if (start != null) {
                    raw.put(start.toLocalDateTime(), rs.getInt("cnt"));
                }
            }, args.toArray());
        }
        Map<Long, Integer> liveFans = new HashMap<>();
        List<Long> ids = rows.stream().map(AncScheduleVO::getId).filter(item -> item != null).toList();
        if (!ids.isEmpty()) {
            String marks = String.join(",", ids.stream().map(item -> "?").toList());
            jdbc.query("""
                    SELECT schedule_id, SUM(new_fan_count) AS cnt
                    FROM anc_live_session
                    WHERE is_active = 1 AND schedule_id IN (""" + marks + """
                    )
                    GROUP BY schedule_id
                    """, rs -> {
                liveFans.put(rs.getLong("schedule_id"), rs.getInt("cnt"));
            }, ids.toArray());
        }
        for (AncScheduleVO row : rows) {
            int count = liveFans.containsKey(row.getId())
                    ? liveFans.get(row.getId())
                    : row.getLiveStart() == null ? 0 : raw.getOrDefault(row.getLiveStart(), 0);
            row.setRawFanCount(count);
            row.setFanMismatch(row.getSummaryFanCount() != null && row.getSummaryFanCount() != count);
        }
    }

    private AnchorHit requireAnchor(Long id) {
        List<AnchorHit> rows = jdbc.query("""
                SELECT id, channel_code FROM anc_anchor
                WHERE id = ? AND is_active = 1 AND status = 0
                """, (rs, row) -> new AnchorHit(rs.getLong("id"), rs.getString("channel_code")), id);
        if (rows.isEmpty()) {
            throw new BusinessException("主播不存在或已停用");
        }
        return rows.get(0);
    }

    private static Object[] refundArgs(AncRefundDTO dto, BigDecimal amount, String status, Timestamp arrival, String user) {
        return new Object[]{
                text(dto.getAfterSaleNo()), text(dto.getOrderNo()), dto.getSubOrderNo().trim(),
                text(dto.getProductName()), text(dto.getProductId()), money(dto.getPayableAmount()),
                money(dto.getFreightAmount()), text(dto.getPayDiscount()), money(dto.getTaxAmount()),
                text(dto.getShipStatus()), text(dto.getAfterSaleType()), amount, money(dto.getRefundFreightAmount()),
                text(dto.getRefundPayDiscount()), money(dto.getRefundTaxAmount()), status, stamp(dto.getApplyTime()),
                text(dto.getRefundMethod()), text(dto.getVoucherUploaded()), text(dto.getAfterSaleReason()),
                text(dto.getReasonTag()), text(dto.getReturnLogisticsNo()), text(dto.getReturnException()),
                stamp(dto.getReturnShipTime()), text(dto.getReturnLogisticsCompany()), stamp(dto.getAutoDeadline()),
                stamp(dto.getAgreeTime()), stamp(dto.getMerchantRefundTime()), arrival, stamp(dto.getCloseTime()),
                text(dto.getReturnAddress()), text(dto.getReturnContact()), text(dto.getReturnPhone()),
                text(dto.getArbitrationStatus()), text(dto.getDisputeParty()), text(dto.getFastRefund()),
                text(dto.getRejectSignRefund()), text(dto.getShipLogisticsNo()), text(dto.getShipLogisticsStatus()),
                text(dto.getExchangeLogisticsNo()), text(dto.getReturnLogisticsStatus()), stamp(dto.getFinishTime()),
                text(dto.getOrderRemark()), text(dto.getBuyerRemark()), text(dto.getMerchantCode()),
                text(dto.getShopName()), text(dto.getRowTag()), arrival, text(dto.getRemark()),
                text(dto.getOperatorName()), text(dto.getNegotiateLog()), text(dto.getExchangeProduct()), user
        };
    }

    private static AncRefundVO mapRefund(java.sql.ResultSet rs) throws java.sql.SQLException {
        AncRefundVO vo = new AncRefundVO();
        vo.setId(rs.getLong("id"));
        vo.setAfterSaleNo(rs.getString("after_sale_no"));
        vo.setOrderNo(rs.getString("order_no"));
        vo.setSubOrderNo(rs.getString("sub_order_no"));
        vo.setProductName(rs.getString("product_name"));
        vo.setProductId(rs.getString("product_id"));
        vo.setPayableAmount(rs.getBigDecimal("payable_amount"));
        vo.setFreightAmount(rs.getBigDecimal("freight_amount"));
        vo.setPayDiscount(rs.getString("pay_discount"));
        vo.setTaxAmount(rs.getBigDecimal("tax_amount"));
        vo.setShipStatus(rs.getString("ship_status"));
        vo.setAfterSaleType(rs.getString("after_sale_type"));
        vo.setRefundGoodsAmount(rs.getBigDecimal("refund_goods_amount"));
        vo.setRefundFreightAmount(rs.getBigDecimal("refund_freight_amount"));
        vo.setRefundPayDiscount(rs.getString("refund_pay_discount"));
        vo.setRefundTaxAmount(rs.getBigDecimal("refund_tax_amount"));
        vo.setAfterSaleStatus(rs.getString("after_sale_status"));
        vo.setAgreed(AnchorWeekCalculator.agreedRefund(vo.getAfterSaleStatus()));
        vo.setApplyTime(time(rs.getTimestamp("apply_time")));
        vo.setRefundMethod(rs.getString("refund_method"));
        vo.setVoucherUploaded(rs.getString("voucher_uploaded"));
        vo.setAfterSaleReason(rs.getString("after_sale_reason"));
        vo.setReasonTag(rs.getString("reason_tag"));
        vo.setReturnLogisticsNo(rs.getString("return_logistics_no"));
        vo.setReturnException(rs.getString("return_exception"));
        vo.setReturnShipTime(time(rs.getTimestamp("return_ship_time")));
        vo.setReturnLogisticsCompany(rs.getString("return_logistics_company"));
        vo.setAutoDeadline(time(rs.getTimestamp("auto_deadline")));
        vo.setAgreeTime(time(rs.getTimestamp("agree_time")));
        vo.setMerchantRefundTime(time(rs.getTimestamp("merchant_refund_time")));
        vo.setArrivalTime(time(rs.getTimestamp("arrival_time")));
        vo.setCloseTime(time(rs.getTimestamp("close_time")));
        vo.setReturnAddress(rs.getString("return_address"));
        vo.setReturnContact(rs.getString("return_contact"));
        vo.setReturnPhone(rs.getString("return_phone"));
        vo.setArbitrationStatus(rs.getString("arbitration_status"));
        vo.setDisputeParty(rs.getString("dispute_party"));
        vo.setFastRefund(rs.getString("fast_refund"));
        vo.setRejectSignRefund(rs.getString("reject_sign_refund"));
        vo.setShipLogisticsNo(rs.getString("ship_logistics_no"));
        vo.setShipLogisticsStatus(rs.getString("ship_logistics_status"));
        vo.setExchangeLogisticsNo(rs.getString("exchange_logistics_no"));
        vo.setReturnLogisticsStatus(rs.getString("return_logistics_status"));
        vo.setFinishTime(time(rs.getTimestamp("finish_time")));
        vo.setOrderRemark(rs.getString("order_remark"));
        vo.setBuyerRemark(rs.getString("buyer_remark"));
        vo.setRemark(rs.getString("remark"));
        vo.setOperatorName(rs.getString("operator_name"));
        vo.setNegotiateLog(rs.getString("negotiate_log"));
        vo.setExchangeProduct(rs.getString("exchange_product"));
        vo.setMerchantCode(rs.getString("merchant_code"));
        vo.setShopName(rs.getString("shop_name"));
        vo.setRowTag(rs.getString("row_tag"));
        vo.setRefundTime(time(rs.getTimestamp("refund_time")));
        return vo;
    }

    private static java.time.LocalDateTime time(Timestamp value) {
        return value == null ? null : value.toLocalDateTime();
    }

    private static BigDecimal money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
    }

    private static Timestamp stamp(java.time.LocalDateTime value) {
        return value == null ? null : Timestamp.valueOf(value);
    }

    private static AncLiveSessionVO mapLive(java.sql.ResultSet rs) throws java.sql.SQLException {
        AncLiveSessionVO vo = new AncLiveSessionVO();
        vo.setId(rs.getLong("id"));
        vo.setAccountName(rs.getString("account_name"));
        vo.setDouyinNo(rs.getString("douyin_no"));
        vo.setLiveStart(time(rs.getTimestamp("live_start")));
        vo.setLiveEnd(time(rs.getTimestamp("live_end")));
        vo.setDurationMinutes(number(rs.getObject("duration_minutes")));
        vo.setExposureUsers(number(rs.getObject("exposure_users")));
        vo.setWatchUsers(number(rs.getObject("watch_users")));
        vo.setPeakOnline(number(rs.getObject("peak_online")));
        vo.setAvgOnline(number(rs.getObject("avg_online")));
        vo.setAvgWatchMinutes(rs.getBigDecimal("avg_watch_minutes"));
        vo.setCommentCount(number(rs.getObject("comment_count")));
        vo.setNewGroupCount(number(rs.getObject("new_group_count")));
        vo.setNewFanCount(rs.getInt("new_fan_count"));
        long scheduleId = rs.getLong("schedule_id");
        vo.setScheduleId(scheduleId);
        vo.setAnchorId(rs.getLong("anchor_id"));
        vo.setAnchorName(rs.getString("anchor_name"));
        vo.setChannelCode(rs.getString("channel_code"));
        vo.setChannelLabel(AnchorRosterService.channelLabel(vo.getChannelCode()));
        vo.setScheduleStart(time(rs.getTimestamp("schedule_start")));
        vo.setScheduleEnd(time(rs.getTimestamp("schedule_end")));
        vo.setLinked(scheduleId > 0 && vo.getAnchorName() != null);
        return vo;
    }

    private Long oneSchedule(Long id) {
        List<Long> rows = jdbc.query("""
                SELECT schedule_id FROM anc_live_session WHERE id = ? AND is_active = 1
                """, (rs, row) -> rs.getLong(1), id);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private void assertManualFan(Long id) {
        if (id == null || id <= 0) {
            return;
        }
        List<Long> rows = jdbc.query("""
                SELECT live_session_id FROM anc_fan WHERE id = ? AND is_active = 1
                """, (rs, row) -> {
            long liveId = rs.getLong("live_session_id");
            return rs.wasNull() ? null : liveId;
        }, id);
        if (!rows.isEmpty() && rows.get(0) != null && rows.get(0) > 0) {
            throw new BusinessException("这条新增粉丝来自直播详情，请改直播详情里的新增粉丝");
        }
    }

    private static AncFanVO mapFan(long id, String douyinNo, String nickname, Timestamp liveStart,
                                   int fanCount, Object liveSessionId, String remark) {
        AncFanVO vo = new AncFanVO();
        vo.setId(id);
        boolean fromLive = liveSessionId != null;
        vo.setDouyinNo(douyinNo);
        vo.setNickname(nickname);
        vo.setLiveStart(liveStart == null ? null : liveStart.toLocalDateTime());
        vo.setFanCount(fanCount);
        vo.setFromLive(fromLive);
        vo.setExcluded(!fromLive && AnchorWeekCalculator.excludedFan(douyinNo));
        vo.setRemark(remark);
        return vo;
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
            throw new BusinessException("时间格式应为 yyyy-MM-dd HH:mm:ss");
        }
    }

    private static Integer number(Object value) {
        return value == null ? null : ((Number) value).intValue();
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

    private record AnchorHit(long id, String channelCode) {
    }
}
