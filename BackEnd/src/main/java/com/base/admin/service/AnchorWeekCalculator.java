package com.base.admin.service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 周核算里和数据库无关的归属、退款认定、粉丝核对。
 */
public final class AnchorWeekCalculator {

    /** 原表认定的退款成功状态。只有这一状态的售后金额进入净销售额。 */
    public static final String REFUND_AGREED = "同意退款，退款成功";

    /** 非主播号。只从新增粉丝里剔除，不删订单。 */
    public static final String FAN_EXCLUDED_DOUYIN = "49136593613";

    public static final String TRAFFIC_LIVE = "直播";

    private AnchorWeekCalculator() {
    }

    public record Session(
            long id,
            long anchorId,
            String channelCode,
            LocalDateTime start,
            LocalDateTime end,
            Integer summaryFanCount,
            Integer confirmedFanCount) {
    }

    public record Attribution(long anchorId, String channelCode, String source) {
    }

    /**
     * 主播不挂渠道。支付时间落在排班的开播与下播之间，渠道用这场排班的店铺。
     * 订单上如果写了渠道，只对这一渠道的场次。多场重合取开播更晚的一场。
     * 达人 ID 是店铺达人，不拿来认人。
     */
    public static Attribution attribute(LocalDateTime payTime, String saleChannel, List<Session> sessions) {
        Session best = matchSession(payTime, saleChannel, sessions);
        if (best == null) {
            return new Attribution(0L, "", "none");
        }
        return new Attribution(best.anchorId, best.channelCode, "schedule");
    }

    /** 开播或支付时间落在排班内。写了渠道就只对这一渠道。多场重合取开播更晚的一场。 */
    public static Session matchSession(LocalDateTime time, String channelHint, List<Session> sessions) {
        if (time == null || sessions == null || sessions.isEmpty()) {
            return null;
        }
        String channel = channelHint == null ? "" : channelHint.trim();
        Session best = null;
        for (Session session : sessions) {
            if (session.start == null || session.end == null || session.anchorId <= 0) {
                continue;
            }
            if (session.channelCode == null || session.channelCode.isBlank()) {
                continue;
            }
            if (!channel.isEmpty() && !channel.equals(session.channelCode)) {
                continue;
            }
            if (time.isBefore(session.start) || time.isAfter(session.end)) {
                continue;
            }
            if (best == null || session.start.isAfter(best.start)
                    || (session.start.equals(best.start) && session.id > best.id)) {
                best = session;
            }
        }
        return best;
    }

    public record FanUse(int raw, Integer summary, int used, boolean mismatch, boolean pending) {
    }

    /**
     * 明细人数和汇总不一致时只标记，提成用核对人数。
     * 没填汇总时，明细人数就是核对结果。没填核对人数且两边不一致时，粉丝提成先按 0。
     */
    public static FanUse fansForSession(int raw, Integer summary, Integer confirmed) {
        int safeRaw = Math.max(raw, 0);
        boolean mismatch = summary != null && summary != safeRaw;
        if (confirmed != null) {
            return new FanUse(safeRaw, summary, Math.max(confirmed, 0), mismatch, false);
        }
        if (mismatch) {
            return new FanUse(safeRaw, summary, 0, true, true);
        }
        return new FanUse(safeRaw, summary, safeRaw, false, false);
    }

    public static boolean excludedFan(String douyinNo) {
        return FAN_EXCLUDED_DOUYIN.equals(douyinNo == null ? "" : douyinNo.trim());
    }

    public static boolean agreedRefund(String status) {
        return REFUND_AGREED.equals(status == null ? "" : status.trim());
    }

    /** 销售明细上的售后状态。抖店这列写「退款成功」，售后单上写「同意退款，退款成功」。关闭的不算。 */
    public static boolean saleRefunded(String status) {
        String value = status == null ? "" : status.trim();
        if (value.isEmpty() || "-".equals(value) || value.contains("关闭")) {
            return false;
        }
        return value.contains("退款成功");
    }
}
