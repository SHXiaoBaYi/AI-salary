package com.base.admin.domain.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "选购商品到单品标准的映射")
public class AncProductMapVO {

    @Schema(description = "主键")
    private Long id;

    @Schema(description = "排序")
    private Integer sortNo;

    @Schema(description = "规则类型")
    private String ruleKind;

    @Schema(description = "规则类型名称")
    private String ruleKindLabel;

    @Schema(description = "关键字")
    private String keyword;

    @Schema(description = "排除词")
    private String unlessKeyword;

    @Schema(description = "单品标准品名")
    private String standardName;

    @Schema(description = "分类编码")
    private String category;

    @Schema(description = "分类名称")
    private String categoryLabel;

    @Schema(description = "克重算法")
    private String gramMode;

    @Schema(description = "克重算法名称")
    private String gramModeLabel;

    @Schema(description = "0正常 1停用")
    private Integer status;

    @Schema(description = "备注")
    private String remark;
}
