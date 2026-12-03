package com.base.admin.service;

import com.base.admin.domain.vo.AncFanVO;
import com.base.admin.domain.vo.AncLiveSessionVO;
import com.base.admin.domain.vo.AncRefundVO;
import com.base.admin.domain.vo.AncSaleLineVO;
import com.base.admin.domain.vo.AncScheduleVO;
import com.base.admin.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** 提成发放之后，锁住这一周已经参与核算的业务数据。 */
@Service
@RequiredArgsConstructor
public class AnchorPeriodLock {

    public static final String MESSAGE = "提成已发放，不能再改";

    private final JdbcTemplate jdbc;

    /** 一次取出已发放的周，批量回写销售明细时不用逐行再查。 */
    public Checker checker() {
        return new Checker(paidWeeks());
    }

    public boolean paid(LocalDate weekStart, String channelCode) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(1) FROM anc_week_close
                WHERE is_active = 1 AND pay_status = 1 AND week_start = ? AND channel_code = ?
                """, Integer.class, java.sql.Date.valueOf(weekStart), channelCode);
        return count != null && count > 0;
    }

    public void assertSaleWritable(Long id, LocalDateTime payTime, String channelCode) {
        if (id != null && id > 0) {
            List<Stamp> rows = jdbc.query("""
                    SELECT pay_time, channel_code FROM anc_sale_line WHERE id = ? AND is_active = 1
                    """, (rs, row) -> new Stamp(time(rs.getTimestamp("pay_time")), rs.getString("channel_code"), null), id);
            if (!rows.isEmpty()) {
                deny(covers(rows.get(0).start(), rows.get(0).channel()));
            }
        }
        deny(covers(payTime, channelCode));
    }

    public void assertRefundWritable(Long id, String subOrderNo) {
        if (id != null && id > 0) {
            List<String> existing = jdbc.query("""
                    SELECT sub_order_no FROM anc_refund WHERE id = ? AND is_active = 1
                    """, (rs, row) -> rs.getString("sub_order_no"), id);
            if (!existing.isEmpty()) {
                deny(subOrderLocked(existing.get(0)));
            }
        }
        deny(subOrderLocked(subOrderNo));
    }

    public void assertScheduleWritable(Long id, LocalDateTime start, LocalDateTime end, String channelCode) {
        if (id != null && id > 0) {
            List<Stamp> rows = jdbc.query("""
                    SELECT live_start, live_end, channel_code FROM anc_schedule WHERE id = ? AND is_active = 1
                    """, (rs, row) -> new Stamp(time(rs.getTimestamp("live_start")), rs.getString("channel_code"),
                    time(rs.getTimestamp("live_end"))), id);
            if (!rows.isEmpty()) {
                deny(overlaps(rows.get(0).start(), rows.get(0).end(), rows.get(0).channel()));
            }
        }
        deny(overlaps(start, end, channelCode));
    }

    public void assertFanWritable(Long id, LocalDateTime liveStart) {
        if (id != null && id > 0) {
            List<LocalDateTime> rows = jdbc.query("""
                    SELECT live_start FROM anc_fan WHERE id = ? AND is_active = 1
                    """, (rs, row) -> time(rs.getTimestamp("live_start")), id);
            if (!rows.isEmpty()) {
                deny(covers(rows.get(0), ""));
            }
        }
        deny(covers(liveStart, ""));
    }

    public void assertLiveWritable(Long id, LocalDateTime liveStart, String channelCode) {
        if (id != null && id > 0) {
            List<Stamp> rows = jdbc.query("""
                    SELECT live_start, channel_code FROM anc_live_session WHERE id = ? AND is_active = 1
                    """, (rs, row) -> new Stamp(time(rs.getTimestamp("live_start")), rs.getString("channel_code"), null), id);
            if (!rows.isEmpty()) {
                deny(covers(rows.get(0).start(), rows.get(0).channel()));
            }
        }
        deny(covers(liveStart, channelCode));
    }

    public void markSales(List<AncSaleLineVO> rows) {
        List<PaidWeek> weeks = paidWeeks();
        for (AncSaleLineVO row : rows) {
            row.setCommissionLocked(covers(weeks, row.getPayTime(), row.getChannelCode()));
        }
    }

    public void markRefunds(List<AncRefundVO> rows) {
        Set<String> locked = lockedSubOrders(rows.stream().map(AncRefundVO::getSubOrderNo).toList());
        for (AncRefundVO row : rows) {
            row.setCommissionLocked(locked.contains(row.getSubOrderNo()));
        }
    }

    public void markSchedules(List<AncScheduleVO> rows) {
        List<PaidWeek> weeks = paidWeeks();
        for (AncScheduleVO row : rows) {
            row.setCommissionLocked(overlaps(weeks, row.getLiveStart(), row.getLiveEnd(), row.getChannelCode()));
        }
    }

    public void markFans(List<AncFanVO> rows) {
        List<PaidWeek> weeks = paidWeeks();
        for (AncFanVO row : rows) {
            row.setCommissionLocked(covers(weeks, row.getLiveStart(), ""));
        }
    }

    public void markLives(List<AncLiveSessionVO> rows) {
        List<PaidWeek> weeks = paidWeeks();
        for (AncLiveSessionVO row : rows) {
            row.setCommissionLocked(covers(weeks, row.getLiveStart(), row.getChannelCode()));
        }
    }

    private boolean subOrderLocked(String subOrderNo) {
        if (!StringUtils.hasText(subOrderNo)) {
            return false;
        }
        return !lockedSubOrders(List.of(subOrderNo.trim())).isEmpty();
    }

    private Set<String> lockedSubOrders(Collection<String> subOrders) {
        List<String> keys = subOrders.stream().filter(StringUtils::hasText).map(String::trim).distinct().toList();
        Set<String> locked = new HashSet<>();
        for (int i = 0; i < keys.size(); i += 400) {
            List<String> part = keys.subList(i, Math.min(i + 400, keys.size()));
            String marks = String.join(",", part.stream().map(item -> "?").toList());
            List<Object> args = new ArrayList<>(part);
            args.addAll(part);
            jdbc.query("""
                    SELECT sub_order_no FROM anc_sale_line s
                    JOIN anc_week_close c ON c.is_active = 1 AND c.pay_status = 1
                      AND s.pay_time >= c.week_start AND s.pay_time < DATE_ADD(c.week_end, INTERVAL 1 DAY)
                      AND (s.channel_code = '' OR s.channel_code = c.channel_code)
                    WHERE s.is_active = 1 AND s.sub_order_no IN (""" + marks + """
                    )
                    UNION
                    SELECT l.sub_order_no FROM anc_week_line l
                    JOIN anc_week_close c ON c.is_active = 1 AND c.pay_status = 1
                      AND c.week_start = l.week_start AND c.channel_code = l.channel_code
                    WHERE l.sub_order_no IN (""" + marks + ")",
                    rs -> {
                        locked.add(rs.getString(1));
                    }, args.toArray());
        }
        return locked;
    }

    private boolean covers(LocalDateTime time, String channelCode) {
        return covers(paidWeeks(), time, channelCode);
    }

    private boolean overlaps(LocalDateTime start, LocalDateTime end, String channelCode) {
        return overlaps(paidWeeks(), start, end, channelCode);
    }

    private static boolean covers(List<PaidWeek> weeks, LocalDateTime time, String channelCode) {
        if (time == null) {
            return false;
        }
        for (PaidWeek week : weeks) {
            if (!channelMatches(week.channelCode(), channelCode)) {
                continue;
            }
            if (!time.isBefore(week.start()) && time.isBefore(week.endExclusive())) {
                return true;
            }
        }
        return false;
    }

    private static boolean overlaps(List<PaidWeek> weeks, LocalDateTime start, LocalDateTime end, String channelCode) {
        if (start == null || end == null) {
            return false;
        }
        for (PaidWeek week : weeks) {
            if (!channelMatches(week.channelCode(), channelCode)) {
                continue;
            }
            if (start.isBefore(week.endExclusive()) && end.isAfter(week.start())) {
                return true;
            }
        }
        return false;
    }

    private static boolean channelMatches(String paidChannel, String rowChannel) {
        return !StringUtils.hasText(rowChannel) || paidChannel.equals(rowChannel.trim());
    }

    private List<PaidWeek> paidWeeks() {
        return jdbc.query("""
                SELECT week_start, week_end, channel_code
                FROM anc_week_close
                WHERE is_active = 1 AND pay_status = 1
                """, (rs, row) -> new PaidWeek(rs.getDate("week_start").toLocalDate(),
                rs.getDate("week_end").toLocalDate(), rs.getString("channel_code")));
    }

    private static void deny(boolean locked) {
        if (locked) {
            throw new BusinessException(MESSAGE);
        }
    }

    private static LocalDateTime time(Timestamp value) {
        return value == null ? null : value.toLocalDateTime();
    }

    public static final class Checker {
        private final List<PaidWeek> weeks;

        private Checker(List<PaidWeek> weeks) {
            this.weeks = weeks;
        }

        public boolean sale(LocalDateTime time, String channelCode) {
            return covers(weeks, time, channelCode);
        }
    }

    private record PaidWeek(LocalDate weekStart, LocalDate weekEnd, String channelCode) {
        private LocalDateTime start() {
            return weekStart.atStartOfDay();
        }

        private LocalDateTime endExclusive() {
            return weekEnd.plusDays(1).atStartOfDay();
        }
    }

    private record Stamp(LocalDateTime start, String channel, LocalDateTime end) {
    }
}
