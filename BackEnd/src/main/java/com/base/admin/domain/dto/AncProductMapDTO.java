package com.base.admin.domain.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
@Schema(description = "选购商品到单品标准的映射")
public class AncProductMapDTO {

    @Schema(description = "主键，新增时为空")
    private Long id;

    @Schema(description = "排序，小的先命中", example = "90")
    private Integer sortNo;

    @NotBlank(message = "请选择规则类型")
    @Schema(description = "keyword关键字 alias别名 piece品名 meat现切", example = "keyword")
    private String ruleKind;

    @Size(max = 100, message = "关键字不能超过100字")
    @Schema(description = "选购商品或规格里要出现的词", example = "快手菜")
    private String keyword;

    @Size(max = 100, message = "排除词不能超过100字")
    @Schema(description = "出现这个词则跳过本条", example = "小巴依小羊")
    private String unlessKeyword;

    @Size(max = 200, message = "标准品名不能超过200字")
    @Schema(description = "单品标准品名", example = "北疆羊肉")
    private String standardName;

    @Schema(description = "premium/cold/combo/cooked/produce/other", example = "combo")
    private String category;

    @NotBlank(message = "请选择克重算法")
    @Schema(description = "meat肉重 piece按件 none不取克重", example = "meat")
    private String gramMode;

    @Schema(description = "0正常 1停用", example = "0")
    private Integer status;

    @Size(max = 500, message = "备注不能超过500字")
    @Schema(description = "备注")
    private String remark;
}
