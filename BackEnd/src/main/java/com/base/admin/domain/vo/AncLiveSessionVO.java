package com.base.admin.domain.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Schema(description = "一场直播的原始详情，新增粉丝数来自这一行")
public class AncLiveSessionVO {

    @Schema(description = "主键")
    private Long id;

    @Schema(description = "直播账号昵称")
    private String accountName;

    @Schema(description = "主播抖音号")
    private String douyinNo;

    @Schema(description = "直播开始时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime liveStart;

    @Schema(description = "直播结束时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime liveEnd;

    @Schema(description = "直播时长，分钟")
    private Integer durationMinutes;

    @Schema(description = "直播间曝光人数")
    private Integer exposureUsers;

    @Schema(description = "直播间观看人数")
    private Integer watchUsers;

    @Schema(description = "最高在线人数")
    private Integer peakOnline;

    @Schema(description = "平均在线人数")
    private Integer avgOnline;

    @Schema(description = "人均观看时长，分钟")
    private BigDecimal avgWatchMinutes;

    @Schema(description = "评论次数")
    private Integer commentCount;

    @Schema(description = "新加直播团人数")
    private Integer newGroupCount;

    @Schema(description = "新增粉丝数")
    private Integer newFanCount;

    @Schema(description = "关联排班")
    private Long scheduleId;

    @Schema(description = "排班主播")
    private Long anchorId;

    @Schema(description = "排班主播姓名")
    private String anchorName;

    @Schema(description = "渠道")
    private String channelCode;

    @Schema(description = "渠道名称")
    private String channelLabel;

    @Schema(description = "排班开播")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime scheduleStart;

    @Schema(description = "排班下播")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime scheduleEnd;

    @Schema(description = "是否已按开播时间挂上排班")
    private Boolean linked;

    @Schema(description = "提成已发放，页面不能再改")
    private Boolean commissionLocked;
}
