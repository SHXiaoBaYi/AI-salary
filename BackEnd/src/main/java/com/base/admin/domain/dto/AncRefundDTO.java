package com.base.admin.domain.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Schema(description = "售后退款，字段与抖店售后单导出一致")
public class AncRefundDTO {

    @Schema(description = "主键，新增时为空")
    private Long id;

    @Size(max = 40, message = "售后单号过长")
    @Schema(description = "售后单号")
    private String afterSaleNo;

    @Size(max = 40, message = "订单号过长")
    @Schema(description = "订单号")
    private String orderNo;

    @NotBlank(message = "请填写商品单号")
    @Size(max = 40, message = "商品单号过长")
    @Schema(description = "商品单号，对应销售明细的子订单编号")
    private String subOrderNo;

    @Size(max = 200, message = "商品名称过长")
    @Schema(description = "商品名称")
    private String productName;

    @Size(max = 40, message = "商品ID过长")
    @Schema(description = "商品ID")
    private String productId;

    @Schema(description = "应付金额（元）")
    private BigDecimal payableAmount;

    @Schema(description = "商品运费（元）")
    private BigDecimal freightAmount;

    @Size(max = 32, message = "商品发货状态过长")
    @Schema(description = "商品发货状态")
    private String shipStatus;

    @Size(max = 32, message = "售后类型过长")
    @Schema(description = "售后类型", example = "未发货退款")
    private String afterSaleType;

    @NotNull(message = "请填写退商品金额")
    @DecimalMin(value = "0", message = "退商品金额不能为负")
    @Schema(description = "退商品金额（元）")
    private BigDecimal refundGoodsAmount;

    @Schema(description = "退运费金额（元）")
    private BigDecimal refundFreightAmount;

    @NotBlank(message = "请填写售后状态")
    @Size(max = 64, message = "售后状态过长")
    @Schema(description = "售后状态。只有「同意退款，退款成功」进入周净销售额", example = "同意退款，退款成功")
    private String afterSaleStatus;

    @Schema(description = "售后申请时间", example = "2026-11-23 12:25:25")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime applyTime;

    @Size(max = 32, message = "退款方式过长")
    @Schema(description = "退款方式", example = "原路退款")
    private String refundMethod;

    @Size(max = 200, message = "售后原因过长")
    @Schema(description = "售后原因")
    private String afterSaleReason;

    @Schema(description = "同意售后申请时间", example = "2026-11-23 12:25:25")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime agreeTime;

    @Schema(description = "商家退款时间", example = "2026-11-23 12:25:36")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime merchantRefundTime;

    @Schema(description = "用户到账时间", example = "2026-11-23 12:25:32")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime arrivalTime;

    @Schema(description = "售后完结时间", example = "2026-11-23 12:25:25")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime finishTime;

    @Size(max = 40, message = "商家编码过长")
    @Schema(description = "商家编码")
    private String merchantCode;

    @Size(max = 80, message = "门店名称过长")
    @Schema(description = "门店名称")
    private String shopName;

    @Schema(description = "用户到账时间，与 arrivalTime 相同", example = "2026-11-23 12:25:32")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime refundTime;

    @Size(max = 500, message = "售后备注过长")
    @Schema(description = "售后备注")
    private String remark;
}
