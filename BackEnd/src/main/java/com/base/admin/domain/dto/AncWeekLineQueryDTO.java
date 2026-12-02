package com.base.admin.domain.dto;

import com.base.admin.common.PageQuery;
import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;

@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "已核算销售明细查询")
public class AncWeekLineQueryDTO extends PageQuery {

    @Schema(description = "周内任意一天", example = "2026-11-24")
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate weekDate;

    @Schema(description = "渠道。空则两个渠道都看")
    private String channelCode;

    @Schema(description = "主播")
    private Long anchorId;
}
