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

    @Size(max = 32, message = "支付优惠过长")
    @Schema(description = "支付优惠（元）")
    private String payDiscount;

    @Schema(description = "商品税费（元）")
    private BigDecimal taxAmount;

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

    @Size(max = 32, message = "退支付优惠过长")
    @Schema(description = "退支付优惠（元）")
    private String refundPayDiscount;

    @Schema(description = "退税费金额（元）")
    private BigDecimal refundTaxAmount;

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

    @Size(max = 16, message = "退款凭证标记过长")
    @Schema(description = "是否已上传退款凭证")
    private String voucherUploaded;

    @Size(max = 200, message = "售后原因过长")
    @Schema(description = "售后原因")
    private String afterSaleReason;

    @Size(max = 100, message = "售后原因标签过长")
    @Schema(description = "售后原因标签")
    private String reasonTag;

    @Size(max = 64, message = "退货物流单号过长")
    @Schema(description = "退货物流单号")
    private String returnLogisticsNo;

    @Size(max = 64, message = "退货异常过长")
    @Schema(description = "退货异常")
    private String returnException;

    @Schema(description = "退货发货时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime returnShipTime;

    @Size(max = 64, message = "退货物流公司过长")
    @Schema(description = "退货物流公司")
    private String returnLogisticsCompany;

    @Schema(description = "自动处理截止时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime autoDeadline;

    @Schema(description = "同意售后申请时间", example = "2026-11-23 12:25:25")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime agreeTime;

    @Schema(description = "商家退款时间", example = "2026-11-23 12:25:36")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime merchantRefundTime;

    @Schema(description = "用户到账时间", example = "2026-11-23 12:25:32")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime arrivalTime;

    @Schema(description = "售后关闭时间", example = "2026-11-27 09:28:45")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime closeTime;

    @Size(max = 255, message = "商家退货地址过长")
    @Schema(description = "商家退货地址")
    private String returnAddress;

    @Size(max = 50, message = "商家退货联系人过长")
    @Schema(description = "商家退货联系人姓名")
    private String returnContact;

    @Size(max = 32, message = "商家退货联系人电话过长")
    @Schema(description = "商家退货联系人电话")
    private String returnPhone;

    @Size(max = 32, message = "仲裁状态过长")
    @Schema(description = "仲裁状态")
    private String arbitrationStatus;

    @Size(max = 64, message = "纠纷责任方过长")
    @Schema(description = "纠纷责任方")
    private String disputeParty;

    @Size(max = 8, message = "是否极速退款过长")
    @Schema(description = "是否极速退款")
    private String fastRefund;

    @Size(max = 8, message = "是否拒签后退款过长")
    @Schema(description = "是否拒签后退款")
    private String rejectSignRefund;

    @Size(max = 64, message = "发货物流单号过长")
    @Schema(description = "发货物流单号")
    private String shipLogisticsNo;

    @Size(max = 32, message = "发货物流状态过长")
    @Schema(description = "发货物流状态")
    private String shipLogisticsStatus;

    @Size(max = 64, message = "换货物流单号过长")
    @Schema(description = "换货物流单号")
    private String exchangeLogisticsNo;

    @Size(max = 32, message = "退货物流状态过长")
    @Schema(description = "退货物流状态")
    private String returnLogisticsStatus;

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

    @Size(max = 500, message = "订单备注过长")
    @Schema(description = "订单备注")
    private String orderRemark;

    @Size(max = 500, message = "用户售后说明过长")
    @Schema(description = "用户售后说明")
    private String buyerRemark;

    @Size(max = 500, message = "售后备注过长")
    @Schema(description = "售后备注")
    private String remark;

    @Size(max = 200, message = "操作人过长")
    @Schema(description = "操作人")
    private String operatorName;

    @Size(max = 1000, message = "协商记录过长")
    @Schema(description = "协商记录")
    private String negotiateLog;

    @Size(max = 200, message = "换货商品信息过长")
    @Schema(description = "换货商品信息")
    private String exchangeProduct;

    @Size(max = 100, message = "标签过长")
    @Schema(description = "标签")
    private String rowTag;
}
