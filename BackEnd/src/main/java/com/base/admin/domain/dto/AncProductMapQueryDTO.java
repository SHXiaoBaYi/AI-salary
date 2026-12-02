package com.base.admin.domain.dto;

import com.base.admin.common.PageQuery;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "商品映射查询")
public class AncProductMapQueryDTO extends PageQuery {

    @Schema(description = "关键字")
    private String keyword;

    @Schema(description = "分类")
    private String category;

    @Schema(description = "0正常 1停用")
    private Integer status;
}
