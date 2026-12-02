package com.base.admin.domain.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "直播详情查询")
public class AncLiveQueryDTO {

    @Schema(description = "直播账号昵称")
    private String accountName;

    @Schema(description = "排班主播姓名")
    private String anchorName;

    @Schema(description = "开播起", example = "2026-11-21 00:00:00")
    private String liveStartFrom;

    @Schema(description = "开播止", example = "2026-11-27 23:59:59")
    private String liveStartTo;

    @Schema(description = "页码", example = "1")
    private Integer pageNum;

    @Schema(description = "每页条数", example = "10")
    private Integer pageSize;
}
