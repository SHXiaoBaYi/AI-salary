package com.base.admin.domain.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Schema(description = "售后退款，字段与抖店售后单导出一致")
public class AncRefundVO {

    @Schema(description = "主键")
    private Long id;

    @Schema(description = "售后单号")
    private String afterSaleNo;

    @Schema(description = "订单号")
    private String orderNo;

    @Schema(description = "商品单号")
    private String subOrderNo;

    @Schema(description = "商品名称")
    private String productName;

    @Schema(description = "商品ID")
    private String productId;

    @Schema(description = "应付金额（元）")
    private BigDecimal payableAmount;

    @Schema(description = "商品运费（元）")
    private BigDecimal freightAmount;

    @Schema(description = "支付优惠（元）")
    private String payDiscount;

    @Schema(description = "商品税费（元）")
    private BigDecimal taxAmount;

    @Schema(description = "商品发货状态")
    private String shipStatus;

    @Schema(description = "售后类型")
    private String afterSaleType;

    @Schema(description = "退商品金额（元）")
    private BigDecimal refundGoodsAmount;

    @Schema(description = "退运费金额（元）")
    private BigDecimal refundFreightAmount;

    @Schema(description = "退支付优惠（元）")
    private String refundPayDiscount;

    @Schema(description = "退税费金额（元）")
    private BigDecimal refundTaxAmount;

    @Schema(description = "售后状态")
    private String afterSaleStatus;

    @Schema(description = "是否进入周净销售额")
    private Boolean agreed;

    @Schema(description = "售后申请时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime applyTime;

    @Schema(description = "退款方式")
    private String refundMethod;

    @Schema(description = "是否已上传退款凭证")
    private String voucherUploaded;

    @Schema(description = "售后原因")
    private String afterSaleReason;

    @Schema(description = "售后原因标签")
    private String reasonTag;

    @Schema(description = "退货物流单号")
    private String returnLogisticsNo;

    @Schema(description = "退货异常")
    private String returnException;

    @Schema(description = "退货发货时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime returnShipTime;

    @Schema(description = "退货物流公司")
    private String returnLogisticsCompany;

    @Schema(description = "自动处理截止时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime autoDeadline;

    @Schema(description = "同意售后申请时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime agreeTime;

    @Schema(description = "商家退款时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime merchantRefundTime;

    @Schema(description = "用户到账时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime arrivalTime;

    @Schema(description = "售后关闭时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime closeTime;

    @Schema(description = "商家退货地址")
    private String returnAddress;

    @Schema(description = "商家退货联系人姓名")
    private String returnContact;

    @Schema(description = "商家退货联系人电话")
    private String returnPhone;

    @Schema(description = "仲裁状态")
    private String arbitrationStatus;

    @Schema(description = "纠纷责任方")
    private String disputeParty;

    @Schema(description = "是否极速退款")
    private String fastRefund;

    @Schema(description = "是否拒签后退款")
    private String rejectSignRefund;

    @Schema(description = "发货物流单号")
    private String shipLogisticsNo;

    @Schema(description = "发货物流状态")
    private String shipLogisticsStatus;

    @Schema(description = "换货物流单号")
    private String exchangeLogisticsNo;

    @Schema(description = "退货物流状态")
    private String returnLogisticsStatus;

    @Schema(description = "售后完结时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime finishTime;

    @Schema(description = "商家编码")
    private String merchantCode;

    @Schema(description = "门店名称")
    private String shopName;

    @Schema(description = "用户到账时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime refundTime;

    @Schema(description = "订单备注")
    private String orderRemark;

    @Schema(description = "用户售后说明")
    private String buyerRemark;

    @Schema(description = "售后备注")
    private String remark;

    @Schema(description = "操作人")
    private String operatorName;

    @Schema(description = "协商记录")
    private String negotiateLog;

    @Schema(description = "换货商品信息")
    private String exchangeProduct;

    @Schema(description = "标签")
    private String rowTag;

    @Schema(description = "提成已发放，页面不能再改")
    private Boolean commissionLocked;
}
