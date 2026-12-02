package com.base.admin.service;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 按小时达提成表里的真实列名读表，并生成同样列名的导入模板。
 */
public final class AnchorImportSupport {

    private static final Pattern SHIFT = Pattern.compile(
            "(\\d{1,2})\\s*[:：]\\s*(\\d{2})\\s*[-~～到至]+\\s*(\\d{1,2})\\s*[:：]\\s*(\\d{2})");
    private static final Pattern YEAR = Pattern.compile("(20\\d{2})");
    private static final Pattern MONTH_DAY = Pattern.compile("(\\d{1,2})\\s*月\\s*(\\d{1,2})\\s*日?");
    /** 与抖店「售后单」导出列一致，见仓库根目录售后单样表。 */
    private static final String[] REFUND_HEADERS = {
            "售后单号", "订单号", "商品单号", "商品名称", "商品ID", "应付金额（元）", "商品运费（元）",
            "支付优惠（元）", "商品税费（元）", "商品发货状态", "售后类型", "退商品金额（元）", "退运费金额（元）",
            "退支付优惠（元）", "退税费金额（元）", "售后状态", "售后申请时间", "退款方式", "是否已上传退款凭证",
            "售后原因", "售后原因标签", "退货物流单号", "退货异常", "退货发货时间", "退货物流公司", "自动处理截止时间",
            "同意售后申请时间", "商家退款时间", "用户到账时间", "售后关闭时间", "商家退货地址", "商家退货联系人姓名",
            "商家退货联系人电话", "仲裁状态", "纠纷责任方", "是否极速退款", "是否拒签后退款", "发货物流单号",
            "发货物流状态", "换货物流单号", "退货物流状态", "售后完结时间", "订单备注", "用户售后说明", "售后备注",
            "操作人", "协商记录", "换货商品信息", "商家编码", "门店名称", "标签"
    };
    private static final String[] SALE_HEADERS = {
            "主订单编号", "子订单编号", "选购商品", "商品规格", "商品数量", "商品ID", "商家编码", "商品单价",
            "订单应付金额", "运费", "优惠总金额", "平台优惠", "商家优惠", "达人优惠", "商家改价", "支付优惠",
            "红包抵扣", "支付方式", "手续费", "省", "市", "区", "街道", "是否修改过地址", "地址修改时段",
            "买家留言", "订单提交时间", "旗帜颜色", "商家备注", "订单完成时间", "支付完成时间", "APP渠道",
            "流量来源", "订单状态", "承诺发货时间", "订单类型", "鲁班落地页ID", "达人ID", "达人昵称",
            "所属门店ID", "售后状态", "取消原因", "预约发货时间", "仓库ID", "仓库名称", "是否安心购",
            "广告渠道", "流量类型", "流量体裁", "流量渠道", "发货主体", "发货主体明细", "发货时间",
            "降价类优惠", "平台实际承担优惠金额", "商家实际承担优惠金额", "达人实际承担优惠金额",
            "预计送达时间", "是否平台仓自流转", "车型", "商品69码", "发货SN码", "发货IMEI码1", "发货IMEI码2",
            "预约送达时间", "建议发货时间（起）", "建议发货时间（止）", "物流SN码", "物流IMEI码1", "物流IMEI码2"
    };
    private static final DateTimeFormatter OUT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final Set<String> SKIP_NAMES = Set.of(
            "合计", "总计", "主播", "时间", "店铺", "渠道", "试播半小时", "试播两小时", "全天培训", "备注");

    private AnchorImportSupport() {
    }

    public record HostRow(String name, String phone, String remark, int status) {
    }

    public record SaleRow(String parentOrderNo, String subOrderNo, LocalDateTime payTime, String productName,
                          String spec, BigDecimal qty, BigDecimal unitPrice, BigDecimal payable, BigDecimal freight,
                          String orderStatus, String talentId, String talentName, String afterSaleStatus,
                          String trafficType, String shopName, String channelCode, String anchorName,
                          String merchantRemark) {
    }

    public record RefundRow(String afterSaleNo, String orderNo, String subOrderNo, String productName,
                            String productId, BigDecimal payable, BigDecimal freight, String payDiscount,
                            BigDecimal taxAmount, String shipStatus, String afterSaleType, BigDecimal amount,
                            BigDecimal refundFreight, String refundPayDiscount, BigDecimal refundTax, String status,
                            LocalDateTime applyTime, String refundMethod, String voucherUploaded, String reason,
                            String reasonTag, String returnLogisticsNo, String returnException,
                            LocalDateTime returnShipTime, String returnLogisticsCompany, LocalDateTime autoDeadline,
                            LocalDateTime agreeTime, LocalDateTime merchantRefundTime, LocalDateTime arrivalTime,
                            LocalDateTime closeTime, String returnAddress, String returnContact, String returnPhone,
                            String arbitrationStatus, String disputeParty, String fastRefund, String rejectSignRefund,
                            String shipLogisticsNo, String shipLogisticsStatus, String exchangeLogisticsNo,
                            String returnLogisticsStatus, LocalDateTime finishTime, String orderRemark,
                            String buyerRemark, String remark, String operatorName, String negotiateLog,
                            String exchangeProduct, String merchantCode, String shopName, String rowTag) {
    }

    public record ScheduleRow(LocalDateTime start, LocalDateTime end, String channelCode, String anchorName,
                              Integer fans, String remark) {
    }

    public record FanRow(String douyinNo, String nickname, LocalDateTime liveStart) {
    }

    public record LiveRow(String accountName, String douyinNo, LocalDateTime start, LocalDateTime end,
                          Integer durationMinutes, Integer exposureUsers, Integer exposureCount,
                          Integer watchUsers, Integer watchCount, Integer peakOnline, Integer avgOnline,
                          BigDecimal avgWatchMinutes, Integer commentCount, Integer newGroupCount, int newFanCount) {
    }

    public record RateRow(String name, String category, BigDecimal grams, BigDecimal amount, String unit,
                          Integer accrue, String remark) {
    }

    public record FanRead(List<ScheduleRow> sessions, List<FanRow> people, List<String> errors) {
    }

    public record RateRead(List<RateRow> rates, List<String> names, List<String> errors) {
    }

    public static byte[] template(String type) {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            switch (type) {
                case "host" -> sheet(wb, "主播", "主播姓名", "手机", "备注");
                case "sale" -> saleSheet(wb);
                case "refund" -> sheet(wb, "售后单", REFUND_HEADERS);
                case "schedule" -> scheduleSheet(wb);
                case "fan" -> {
                    sheet(wb, "直播粉丝", "主播", "店铺", "直播开始时间", "直播结束时间", "新增粉丝数");
                    sheet(wb, "粉丝明细", "粉丝抖音号", "粉丝昵称", "直播开始时间");
                }
                case "live" -> sheet(wb, "粉丝数",
                        "主播昵称", "主播抖音号", "直播开始时间", "直播结束时间", "直播时长(分钟)",
                        "直播间曝光人数", "直播间曝光次数", "直播间观看人数", "直播间观看次数",
                        "最高在线人数", "平均在线人数", "人均观看时长(分钟)", "评论次数", "新加直播团人数", "新增粉丝数");
                case "rate" -> sheet(wb, "单品标准",
                        "品名", "商品类别", "单件克重", "提成标准", "提成单位", "是否计提", "备注");
                default -> throw new IllegalArgumentException("未知模板");
            }
            wb.write(out);
            return out.toByteArray();
        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("生成模板失败", ex);
        }
    }

    public static List<HostRow> readHosts(Workbook wb, List<String> errors) {
        Map<String, HostRow> rows = new LinkedHashMap<>();
        DataFormatter fmt = new DataFormatter();
        for (int s = 0; s < wb.getNumberOfSheets(); s++) {
            Sheet sheet = wb.getSheetAt(s);
            for (int r = 0; r <= Math.min(sheet.getLastRowNum(), 80); r++) {
                Map<String, Integer> cols = header(sheet.getRow(r), fmt);
                if (!cols.containsKey("anchor")) {
                    continue;
                }
                int blank = 0;
                for (int i = r + 1; i <= sheet.getLastRowNum(); i++) {
                    Row row = sheet.getRow(i);
                    Map<String, Integer> next = header(row, fmt);
                    if (next.containsKey("anchor") && next.size() >= 2) {
                        break;
                    }
                    String name = cell(row, cols.get("anchor"), fmt);
                    if (name.isBlank()) {
                        if (++blank >= 2) {
                            break;
                        }
                        continue;
                    }
                    blank = 0;
                    if (!personName(name)) {
                        continue;
                    }
                    String phone = cell(row, cols.get("phone"), fmt);
                    String remark = cell(row, cols.get("remark"), fmt);
                    int status = status(cell(row, cols.get("status"), fmt));
                    HostRow previous = rows.get(name);
                    if (previous == null || (previous.phone().isBlank() && !phone.isBlank())) {
                        rows.put(name, new HostRow(name, phone, remark, status));
                    }
                }
            }
        }
        if (rows.isEmpty()) {
            errors.add("没有读到主播姓名。表头用「主播」或「主播姓名」");
        }
        return new ArrayList<>(rows.values());
    }

    public static List<SaleRow> readSales(Workbook wb, String fallbackChannel, List<String> errors) {
        Sheet sheet = preferred(wb, "抖店", "subOrder", "product", "commission");
        if (sheet == null) {
            errors.add("没有找到销售明细。需要表头含「子订单编号」和「选购商品」");
            return List.of();
        }
        DataFormatter fmt = new DataFormatter();
        Header found = firstHeader(sheet, fmt, "subOrder", "product");
        if (found == null) {
            errors.add("销售明细表头不在前几行");
            return List.of();
        }
        List<SaleRow> rows = new ArrayList<>();
        for (int i = found.row + 1; i <= sheet.getLastRowNum(); i++) {
            Row row = sheet.getRow(i);
            String sub = digits(cell(row, found.cols.get("subOrder"), fmt));
            String product = cell(row, found.cols.get("product"), fmt);
            if (sub.isBlank() && product.isBlank()) {
                continue;
            }
            if (sub.length() < 6) {
                errors.add(sheet.getSheetName() + " 第 " + (i + 1) + " 行没有有效的子订单编号");
                continue;
            }
            if (product.isBlank()) {
                errors.add("子订单 " + sub + " 没有选购商品");
                continue;
            }
            String channel = channelCode(cell(row, found.cols.get("channel"), fmt));
            if (channel.isBlank()) {
                channel = fallbackChannel == null ? "" : fallbackChannel;
            }
            rows.add(new SaleRow(
                    digits(cell(row, found.cols.get("parentOrder"), fmt)),
                    sub,
                    dateTime(at(row, found.cols.get("payTime")), fmt),
                    product,
                    cell(row, found.cols.get("spec"), fmt),
                    money(cell(row, found.cols.get("qty"), fmt), BigDecimal.ONE),
                    money(cell(row, found.cols.get("price"), fmt), BigDecimal.ZERO),
                    money(cell(row, found.cols.get("payable"), fmt), BigDecimal.ZERO),
                    money(cell(row, found.cols.get("freight"), fmt), BigDecimal.ZERO),
                    cell(row, found.cols.get("orderStatus"), fmt),
                    cell(row, found.cols.get("talentId"), fmt),
                    cell(row, found.cols.get("talentName"), fmt),
                    cell(row, found.cols.get("afterStatus"), fmt),
                    blank(cell(row, found.cols.get("traffic"), fmt), "直播"),
                    cell(row, found.cols.get("shop"), fmt),
                    channel,
                    cell(row, found.cols.get("anchor"), fmt),
                    cell(row, found.cols.get("merchantRemark"), fmt)));
        }
        return rows;
    }

    public static List<RefundRow> readRefunds(Workbook wb, List<String> errors) {
        Sheet sheet = preferred(wb, "售后", "afterNo", "refundAmount", "archive");
        if (sheet == null) {
            errors.add("没有找到售后单。需要表头含「售后单号」和「退商品金额」");
            return List.of();
        }
        DataFormatter fmt = new DataFormatter();
        Header found = firstHeader(sheet, fmt, "afterNo", "refundAmount");
        if (found == null) {
            errors.add("售后单表头不在前几行");
            return List.of();
        }
        List<RefundRow> rows = new ArrayList<>();
        for (int i = found.row + 1; i <= sheet.getLastRowNum(); i++) {
            Row row = sheet.getRow(i);
            String sub = digits(firstText(row, fmt, found.cols, "goodsNo", "subOrder"));
            String product = cell(row, found.cols.get("refundProduct"), fmt);
            if (product.isBlank()) {
                product = cell(row, found.cols.get("product"), fmt);
            }
            String amountText = cell(row, found.cols.get("refundAmount"), fmt);
            if (sub.isBlank() && product.isBlank() && amountText.isBlank()) {
                continue;
            }
            if (sub.length() < 6) {
                errors.add(sheet.getSheetName() + " 第 " + (i + 1) + " 行没有商品单号");
                continue;
            }
            rows.add(new RefundRow(
                    digits(plain(cell(row, found.cols.get("afterNo"), fmt))),
                    digits(plain(cell(row, found.cols.get("parentOrder"), fmt))),
                    sub,
                    product,
                    digits(plain(cell(row, found.cols.get("productId"), fmt))),
                    money(cell(row, found.cols.get("payable"), fmt), BigDecimal.ZERO),
                    money(cell(row, found.cols.get("freight"), fmt), BigDecimal.ZERO),
                    plain(cell(row, found.cols.get("payDiscount"), fmt)),
                    money(cell(row, found.cols.get("goodsTax"), fmt), BigDecimal.ZERO),
                    plain(cell(row, found.cols.get("shipStatus"), fmt)),
                    plain(cell(row, found.cols.get("afterType"), fmt)),
                    money(amountText, BigDecimal.ZERO),
                    money(cell(row, found.cols.get("refundFreight"), fmt), BigDecimal.ZERO),
                    plain(cell(row, found.cols.get("refundPayDiscount"), fmt)),
                    money(cell(row, found.cols.get("refundTax"), fmt), BigDecimal.ZERO),
                    plain(cell(row, found.cols.get("afterStatus"), fmt)),
                    dateTime(at(row, found.cols.get("applyTime")), fmt),
                    plain(cell(row, found.cols.get("refundMethod"), fmt)),
                    plain(cell(row, found.cols.get("voucher"), fmt)),
                    plain(cell(row, found.cols.get("reason"), fmt)),
                    plain(cell(row, found.cols.get("reasonTag"), fmt)),
                    plain(cell(row, found.cols.get("returnNo"), fmt)),
                    plain(cell(row, found.cols.get("returnException"), fmt)),
                    dateTime(at(row, found.cols.get("returnShipTime")), fmt),
                    plain(cell(row, found.cols.get("returnCompany"), fmt)),
                    dateTime(at(row, found.cols.get("autoDeadline")), fmt),
                    dateTime(at(row, found.cols.get("agreeTime")), fmt),
                    dateTime(at(row, found.cols.get("merchantRefundTime")), fmt),
                    dateTime(at(row, found.cols.get("arrivalTime")), fmt),
                    dateTime(at(row, found.cols.get("closeTime")), fmt),
                    plain(cell(row, found.cols.get("returnAddress"), fmt)),
                    plain(cell(row, found.cols.get("returnContact"), fmt)),
                    plain(cell(row, found.cols.get("returnPhone"), fmt)),
                    plain(cell(row, found.cols.get("arbitration"), fmt)),
                    plain(cell(row, found.cols.get("disputeParty"), fmt)),
                    plain(cell(row, found.cols.get("fastRefund"), fmt)),
                    plain(cell(row, found.cols.get("rejectSign"), fmt)),
                    plain(cell(row, found.cols.get("shipNo"), fmt)),
                    plain(cell(row, found.cols.get("shipLogisticsStatus"), fmt)),
                    plain(cell(row, found.cols.get("exchangeNo"), fmt)),
                    plain(cell(row, found.cols.get("returnLogisticsStatus"), fmt)),
                    dateTime(at(row, found.cols.get("finishTime")), fmt),
                    plain(cell(row, found.cols.get("orderRemark"), fmt)),
                    plain(cell(row, found.cols.get("buyerRemark"), fmt)),
                    plain(firstText(row, fmt, found.cols, "afterRemark", "remark")),
                    plain(cell(row, found.cols.get("operatorName"), fmt)),
                    plain(cell(row, found.cols.get("negotiate"), fmt)),
                    plain(cell(row, found.cols.get("exchangeProduct"), fmt)),
                    plain(cell(row, found.cols.get("merchantCode"), fmt)),
                    plain(cell(row, found.cols.get("shop"), fmt)),
                    plain(cell(row, found.cols.get("rowTag"), fmt))));
        }
        return rows;
    }

    public static List<ScheduleRow> readSchedules(Workbook wb, String fallbackChannel, List<String> errors) {
        List<ScheduleRow> rows = new ArrayList<>();
        DataFormatter fmt = new DataFormatter();
        for (int s = 0; s < wb.getNumberOfSheets(); s++) {
            Sheet sheet = wb.getSheetAt(s);
            int last = sheet.getLastRowNum();
            int yearHint = sheetYear(sheet, fmt);
            for (int r = 0; r <= last; r++) {
                Row row = sheet.getRow(r);
                Map<String, Integer> cols = header(row, fmt);
                if (cols.containsKey("time") && cols.containsKey("channel")) {
                    r = readMatrix(sheet, r, cols, fmt, fallbackChannel, yearHint, rows, errors);
                    continue;
                }
                if (cols.containsKey("liveStart") && cols.containsKey("anchor")) {
                    r = readLive(sheet, r, cols, fmt, fallbackChannel, rows, errors);
                    continue;
                }
                if (cols.containsKey("anchor") && (cols.containsKey("start") || cols.containsKey("date"))) {
                    r = readFlat(sheet, r, cols, fmt, fallbackChannel, rows, errors);
                }
            }
        }
        if (rows.isEmpty()) {
            errors.add("没有读到排班。可用「日期、开播时间、下播时间、店铺、主播」，或直播开始/结束时间，或时间加店铺的排班格");
        }
        return rows;
    }

    public static FanRead readFans(Workbook wb, String fallbackChannel) {
        List<String> errors = new ArrayList<>();
        List<FanRow> people = new ArrayList<>();
        List<ScheduleRow> sessions = new ArrayList<>();
        DataFormatter fmt = new DataFormatter();
        for (int s = 0; s < wb.getNumberOfSheets(); s++) {
            Sheet sheet = wb.getSheetAt(s);
            for (int r = 0; r <= sheet.getLastRowNum(); r++) {
                Map<String, Integer> cols = header(sheet.getRow(r), fmt);
                if (cols.containsKey("fanNo") && cols.containsKey("liveStart")) {
                    r = readFanPeople(sheet, r, cols, fmt, people, errors);
                    continue;
                }
                if (cols.containsKey("liveStart") && cols.containsKey("anchor") && cols.containsKey("fans")) {
                    r = readLive(sheet, r, cols, fmt, fallbackChannel, sessions, errors);
                }
            }
        }
        if (people.isEmpty() && sessions.isEmpty()) {
            errors.add("没有读到粉丝。直播场次用「主播、直播开始时间、新增粉丝数」；粉丝明细用「粉丝抖音号、直播开始时间」");
        }
        return new FanRead(sessions, people, errors);
    }

    public static List<LiveRow> readLiveSessions(Workbook wb, List<String> errors) {
        List<LiveRow> rows = new ArrayList<>();
        DataFormatter fmt = new DataFormatter();
        boolean found = false;
        for (int s = 0; s < wb.getNumberOfSheets(); s++) {
            Sheet sheet = wb.getSheetAt(s);
            for (int r = 0; r <= Math.min(sheet.getLastRowNum(), 8); r++) {
                Map<String, Integer> cols = header(sheet.getRow(r), fmt);
                if (!cols.containsKey("liveStart") || !cols.containsKey("fans") || cols.containsKey("fanNo")) {
                    continue;
                }
                if (!cols.containsKey("hostDouyin") && !cols.containsKey("accountName")) {
                    continue;
                }
                found = true;
                readLiveSheet(sheet, r, cols, fmt, rows, errors);
                break;
            }
        }
        if (!found || rows.isEmpty()) {
            errors.add("没有读到直播详情。表头要有「直播开始时间」「新增粉丝数」和「主播抖音号」");
        }
        return rows;
    }

    private static void readLiveSheet(Sheet sheet, int headerRow, Map<String, Integer> cols, DataFormatter fmt,
                                      List<LiveRow> rows, List<String> errors) {
        for (int i = headerRow + 1; i <= sheet.getLastRowNum(); i++) {
            Row row = sheet.getRow(i);
            LocalDateTime start = dateTime(at(row, cols.get("liveStart")), fmt);
            String account = plain(cell(row, cols.get("accountName"), fmt));
            String douyin = plain(cell(row, cols.get("hostDouyin"), fmt));
            if (start == null && account.isBlank() && douyin.isBlank()) {
                continue;
            }
            if (start == null) {
                errors.add(sheet.getSheetName() + " 第 " + (i + 1) + " 行没有直播开始时间");
                continue;
            }
            Integer fans = integer(cell(row, cols.get("fans"), fmt));
            rows.add(new LiveRow(
                    account,
                    douyin,
                    start,
                    dateTime(at(row, cols.get("liveEnd")), fmt),
                    integer(cell(row, cols.get("duration"), fmt)),
                    integer(cell(row, cols.get("exposureUsers"), fmt)),
                    integer(cell(row, cols.get("exposureCount"), fmt)),
                    integer(cell(row, cols.get("watchUsers"), fmt)),
                    integer(cell(row, cols.get("watchCount"), fmt)),
                    integer(cell(row, cols.get("peakOnline"), fmt)),
                    integer(cell(row, cols.get("avgOnline"), fmt)),
                    money(cell(row, cols.get("avgWatch"), fmt), null),
                    integer(cell(row, cols.get("commentCount"), fmt)),
                    integer(cell(row, cols.get("newGroup"), fmt)),
                    fans == null ? 0 : fans));
        }
    }

    public static RateRead readRates(Workbook wb) {
        List<String> errors = new ArrayList<>();
        List<RateRow> rates = new ArrayList<>();
        Set<String> names = new LinkedHashSet<>();
        DataFormatter fmt = new DataFormatter();
        for (int s = 0; s < wb.getNumberOfSheets(); s++) {
            Sheet sheet = wb.getSheetAt(s);
            for (int r = 0; r <= Math.min(sheet.getLastRowNum(), 5); r++) {
                Map<String, Integer> cols = header(sheet.getRow(r), fmt);
                if (cols.containsKey("archive") || cols.containsKey("explain")) {
                    break;
                }
                if (cols.containsKey("rateName") && cols.containsKey("amount")) {
                    readRateSheet(sheet, r, cols, fmt, rates, errors);
                    break;
                }
                if (cols.containsKey("product") && cols.containsKey("subOrder") && !cols.containsKey("commission")) {
                    collect(sheet, r, cols.get("product"), fmt, names);
                    break;
                }
                if (cols.containsKey("refundProduct") && (cols.containsKey("afterNo") || cols.containsKey("refundAmount"))) {
                    collect(sheet, r, cols.get("refundProduct"), fmt, names);
                    break;
                }
            }
        }
        if (rates.isEmpty() && names.isEmpty()) {
            errors.add("没有读到品名。标准表用「品名、提成标准」；也可以直接上传带「选购商品」或售后「商品名称」的表");
        }
        return new RateRead(rates, new ArrayList<>(names), errors);
    }

    public static String channelCode(String text) {
        if (text == null) {
            return "";
        }
        String value = text.replace(" ", "").trim();
        if (value.isEmpty()) {
            return "";
        }
        String lower = value.toLowerCase(Locale.ROOT);
        if ("hour".equals(lower) || value.contains("小时达")) {
            return "hour";
        }
        if ("flagship".equals(lower) || value.contains("旗舰")) {
            return "flagship";
        }
        return "";
    }

    private static int readMatrix(Sheet sheet, int headerRow, Map<String, Integer> cols, DataFormatter fmt,
                                  String fallbackChannel, int yearHint, List<ScheduleRow> rows, List<String> errors) {
        Row head = sheet.getRow(headerRow);
        int shopCol = cols.get("channel");
        int timeCol = cols.get("time");
        List<Integer> dateCols = new ArrayList<>();
        List<LocalDate> dates = new ArrayList<>();
        short last = head == null ? 0 : head.getLastCellNum();
        for (int c = shopCol + 1; c < last; c++) {
            LocalDate date = dateOnly(head.getCell(c), fmt, yearHint);
            if (date != null) {
                dateCols.add(c);
                dates.add(date);
            }
        }
        int r = headerRow + 1;
        int blank = 0;
        for (; r <= sheet.getLastRowNum(); r++) {
            Row row = sheet.getRow(r);
            Map<String, Integer> next = header(row, fmt);
            if (next.containsKey("time") && next.containsKey("channel") && r > headerRow) {
                return r - 1;
            }
            String timeText = cell(row, timeCol, fmt);
            Matcher shift = SHIFT.matcher(timeText);
            if (!shift.find()) {
                if (timeText.isBlank() && cell(row, shopCol, fmt).isBlank()) {
                    if (++blank >= 3) {
                        return r;
                    }
                }
                continue;
            }
            blank = 0;
            String channel = channelCode(cell(row, shopCol, fmt));
            if (channel.isBlank()) {
                channel = fallbackChannel == null ? "" : fallbackChannel;
            }
            if (channel.isBlank()) {
                errors.add(sheet.getSheetName() + " 第 " + (r + 1) + " 行没有店铺");
                continue;
            }
            LocalTime start = LocalTime.of(Integer.parseInt(shift.group(1)), Integer.parseInt(shift.group(2)));
            LocalTime end = LocalTime.of(Integer.parseInt(shift.group(3)), Integer.parseInt(shift.group(4)));
            for (int i = 0; i < dateCols.size(); i++) {
                String name = cell(row, dateCols.get(i), fmt);
                if (!personName(name)) {
                    continue;
                }
                LocalDate day = dates.get(i);
                LocalDateTime from = day.atTime(start);
                LocalDateTime to = day.atTime(end);
                if (!to.isAfter(from)) {
                    to = to.plusDays(1);
                }
                rows.add(new ScheduleRow(from, to, channel, name, null, ""));
            }
        }
        return r;
    }

    private static int readLive(Sheet sheet, int headerRow, Map<String, Integer> cols, DataFormatter fmt,
                                String fallbackChannel, List<ScheduleRow> rows, List<String> errors) {
        int r = headerRow + 1;
        int blank = 0;
        for (; r <= sheet.getLastRowNum(); r++) {
            Row row = sheet.getRow(r);
            if (header(row, fmt).containsKey("liveStart")) {
                return r - 1;
            }
            LocalDateTime start = dateTime(at(row, cols.get("liveStart")), fmt);
            String name = cell(row, cols.get("anchor"), fmt);
            if (start == null && name.isBlank()) {
                if (++blank >= 2) {
                    return r;
                }
                continue;
            }
            blank = 0;
            if (start == null || !personName(name)) {
                if (!name.isBlank() && personName(name)) {
                    errors.add(sheet.getSheetName() + " 第 " + (r + 1) + " 行没有直播开始时间");
                }
                continue;
            }
            LocalDateTime end = dateTime(at(row, cols.get("liveEnd")), fmt);
            if (end == null || !end.isAfter(start)) {
                errors.add(name + " " + OUT.format(start) + " 没有晚于开播的下播时间");
                continue;
            }
            String channel = channelCode(cell(row, cols.get("channel"), fmt));
            if (channel.isBlank()) {
                channel = fallbackChannel == null ? "" : fallbackChannel;
            }
            if (channel.isBlank()) {
                errors.add(name + " " + OUT.format(start) + " 没有店铺");
                continue;
            }
            Integer fans = integer(cell(row, cols.get("fans"), fmt));
            rows.add(new ScheduleRow(start, end, channel, name, fans, ""));
        }
        return r;
    }

    private static int readFlat(Sheet sheet, int headerRow, Map<String, Integer> cols, DataFormatter fmt,
                                String fallbackChannel, List<ScheduleRow> rows, List<String> errors) {
        int r = headerRow + 1;
        int blank = 0;
        for (; r <= sheet.getLastRowNum(); r++) {
            Row row = sheet.getRow(r);
            Map<String, Integer> next = header(row, fmt);
            if (next.containsKey("anchor") && (next.containsKey("start") || next.containsKey("date"))) {
                return r - 1;
            }
            String name = cell(row, cols.get("anchor"), fmt);
            if (name.isBlank()) {
                if (++blank >= 2) {
                    return r;
                }
                continue;
            }
            blank = 0;
            if (!personName(name)) {
                continue;
            }
            LocalDateTime start = dateTime(at(row, cols.get("start")), fmt);
            LocalDateTime end = dateTime(at(row, cols.get("end")), fmt);
            if (start == null) {
                LocalDate day = dateOnly(at(row, cols.get("date")), fmt);
                String range = cell(row, cols.get("range"), fmt);
                Matcher shift = SHIFT.matcher(range);
                if (day != null && shift.find()) {
                    start = day.atTime(Integer.parseInt(shift.group(1)), Integer.parseInt(shift.group(2)));
                    end = day.atTime(Integer.parseInt(shift.group(3)), Integer.parseInt(shift.group(4)));
                    if (!end.isAfter(start)) {
                        end = end.plusDays(1);
                    }
                }
            }
            if (start == null || end == null || !end.isAfter(start)) {
                errors.add(sheet.getSheetName() + " 第 " + (r + 1) + " 行开播或下播时间不对");
                continue;
            }
            String channel = channelCode(cell(row, cols.get("channel"), fmt));
            if (channel.isBlank()) {
                channel = fallbackChannel == null ? "" : fallbackChannel;
            }
            if (channel.isBlank()) {
                errors.add(name + " 的排班没有店铺");
                continue;
            }
            rows.add(new ScheduleRow(start, end, channel, name, integer(cell(row, cols.get("fans"), fmt)),
                    cell(row, cols.get("remark"), fmt)));
        }
        return r;
    }

    private static int readFanPeople(Sheet sheet, int headerRow, Map<String, Integer> cols, DataFormatter fmt,
                                     List<FanRow> people, List<String> errors) {
        int r = headerRow + 1;
        int blank = 0;
        for (; r <= sheet.getLastRowNum(); r++) {
            Row row = sheet.getRow(r);
            if (header(row, fmt).containsKey("fanNo")) {
                return r - 1;
            }
            String no = cell(row, cols.get("fanNo"), fmt);
            if (no.isBlank()) {
                if (++blank >= 2) {
                    return r;
                }
                continue;
            }
            blank = 0;
            LocalDateTime start = dateTime(at(row, cols.get("liveStart")), fmt);
            if (start == null) {
                errors.add("粉丝 " + no + " 没有直播开始时间");
                continue;
            }
            people.add(new FanRow(no, cell(row, cols.get("nickname"), fmt), start));
        }
        return r;
    }

    private static void readRateSheet(Sheet sheet, int headerRow, Map<String, Integer> cols, DataFormatter fmt,
                                      List<RateRow> rates, List<String> errors) {
        for (int i = headerRow + 1; i <= sheet.getLastRowNum(); i++) {
            Row row = sheet.getRow(i);
            String name = cell(row, cols.get("rateName"), fmt);
            if (name.isBlank()) {
                continue;
            }
            String category = category(cell(row, cols.get("category"), fmt));
            if (category.isBlank()) {
                errors.add("品名「" + name + "」没有商品类别");
                continue;
            }
            String unit = unit(cell(row, cols.get("unit"), fmt));
            if (unit.isBlank()) {
                unit = "cold".equals(category) || "combo".equals(category) ? "kg" : "piece";
            }
            BigDecimal amount = money(cell(row, cols.get("amount"), fmt), BigDecimal.ZERO);
            Integer accrue = accrue(cell(row, cols.get("accrue"), fmt));
            if (accrue == null) {
                accrue = "cooked".equals(category) || "produce".equals(category) || "other".equals(category)
                        || "trial".equals(category) ? 0 : 1;
            }
            BigDecimal grams = null;
            String gramText = cell(row, cols.get("grams"), fmt);
            if (!gramText.isBlank() && !"/".equals(gramText) && !"-".equals(gramText)) {
                grams = money(gramText, null);
            }
            rates.add(new RateRow(name, category, grams, amount, unit, accrue, cell(row, cols.get("remark"), fmt)));
        }
    }

    private static void collect(Sheet sheet, int headerRow, Integer col, DataFormatter fmt, Set<String> names) {
        if (col == null) {
            return;
        }
        int blank = 0;
        for (int i = headerRow + 1; i <= sheet.getLastRowNum(); i++) {
            String name = cell(sheet.getRow(i), col, fmt);
            if (name.isBlank()) {
                if (++blank >= 5) {
                    return;
                }
                continue;
            }
            blank = 0;
            if (name.startsWith("SUBTOTAL") || name.startsWith("=")) {
                continue;
            }
            names.add(name);
        }
    }

    private record Header(int row, Map<String, Integer> cols) {
    }

    private static Header firstHeader(Sheet sheet, DataFormatter fmt, String... required) {
        int limit = Math.min(sheet.getLastRowNum(), 8);
        for (int r = 0; r <= limit; r++) {
            Map<String, Integer> cols = header(sheet.getRow(r), fmt);
            boolean ok = true;
            for (String key : required) {
                if (!cols.containsKey(key)) {
                    ok = false;
                    break;
                }
            }
            if (ok) {
                return new Header(r, cols);
            }
        }
        return null;
    }

    private static Sheet preferred(Workbook wb, String nameHint, String requiredA, String requiredB, String avoid) {
        Sheet named = null;
        Sheet fallback = null;
        Sheet avoided = null;
        DataFormatter fmt = new DataFormatter();
        for (int s = 0; s < wb.getNumberOfSheets(); s++) {
            Sheet sheet = wb.getSheetAt(s);
            Header found = firstHeader(sheet, fmt, requiredA, requiredB);
            if (found == null) {
                continue;
            }
            if (avoid != null && found.cols.containsKey(avoid)) {
                if (avoided == null) {
                    avoided = sheet;
                }
                continue;
            }
            if (sheet.getSheetName().contains(nameHint)) {
                named = sheet;
            } else if (fallback == null) {
                fallback = sheet;
            }
        }
        if (named != null) {
            return named;
        }
        return fallback != null ? fallback : avoided;
    }

    private static Cell at(Row row, Integer col) {
        if (row == null || col == null || col < 0) {
            return null;
        }
        return row.getCell(col);
    }

    private static Map<String, Integer> header(Row row, DataFormatter fmt) {
        Map<String, Integer> cols = new LinkedHashMap<>();
        if (row == null) {
            return cols;
        }
        short last = row.getLastCellNum();
        int limit = Math.min(last, 80);
        for (int c = 0; c < limit; c++) {
            String key = canon(cell(row, c, fmt));
            if (!key.isEmpty()) {
                cols.putIfAbsent(key, c);
            }
        }
        return cols;
    }

    static String canon(String header) {
        String value = header == null ? "" : header.replace(" ", "").replace("\n", "").trim();
        return switch (value) {
            case "主播姓名", "主播" -> "anchor";
            case "手机", "手机号" -> "phone";
            case "商家备注" -> "merchantRemark";
            case "备注" -> "remark";
            case "状态" -> "status";
            case "主订单编号", "订单号" -> "parentOrder";
            case "子订单编号" -> "subOrder";
            case "商品单号" -> "goodsNo";
            case "选购商品" -> "product";
            case "商品规格" -> "spec";
            case "商品数量" -> "qty";
            case "商品单价" -> "price";
            case "订单应付金额", "应付金额", "应付金额（元）" -> "payable";
            case "运费", "商品运费（元）" -> "freight";
            case "支付优惠（元）", "支付优惠" -> "payDiscount";
            case "商品税费（元）", "商品税费" -> "goodsTax";
            case "支付完成时间" -> "payTime";
            case "订单状态" -> "orderStatus";
            case "达人ID" -> "talentId";
            case "达人昵称" -> "talentName";
            case "售后状态" -> "afterStatus";
            case "流量体裁" -> "traffic";
            case "门店名称" -> "shop";
            case "售后单号" -> "afterNo";
            case "商品名称" -> "refundProduct";
            case "退商品金额（元）", "退商品金额" -> "refundAmount";
            case "售后申请时间" -> "applyTime";
            case "同意售后申请时间" -> "agreeTime";
            case "商家退款时间" -> "merchantRefundTime";
            case "用户到账时间", "退款完成时间" -> "arrivalTime";
            case "售后完结时间" -> "finishTime";
            case "售后原因" -> "reason";
            case "售后备注" -> "afterRemark";
            case "退款方式" -> "refundMethod";
            case "售后类型" -> "afterType";
            case "商品发货状态" -> "shipStatus";
            case "退运费金额（元）", "退运费金额" -> "refundFreight";
            case "退支付优惠（元）", "退支付优惠" -> "refundPayDiscount";
            case "退税费金额（元）", "退税费金额" -> "refundTax";
            case "是否已上传退款凭证" -> "voucher";
            case "售后原因标签" -> "reasonTag";
            case "退货物流单号" -> "returnNo";
            case "退货异常" -> "returnException";
            case "退货发货时间" -> "returnShipTime";
            case "退货物流公司" -> "returnCompany";
            case "自动处理截止时间" -> "autoDeadline";
            case "售后关闭时间" -> "closeTime";
            case "商家退货地址" -> "returnAddress";
            case "商家退货联系人姓名" -> "returnContact";
            case "商家退货联系人电话" -> "returnPhone";
            case "仲裁状态" -> "arbitration";
            case "纠纷责任方" -> "disputeParty";
            case "是否极速退款" -> "fastRefund";
            case "是否拒签后退款" -> "rejectSign";
            case "发货物流单号" -> "shipNo";
            case "发货物流状态" -> "shipLogisticsStatus";
            case "换货物流单号" -> "exchangeNo";
            case "退货物流状态" -> "returnLogisticsStatus";
            case "订单备注" -> "orderRemark";
            case "用户售后说明" -> "buyerRemark";
            case "操作人" -> "operatorName";
            case "协商记录" -> "negotiate";
            case "换货商品信息" -> "exchangeProduct";
            case "标签" -> "rowTag";
            case "商品ID" -> "productId";
            case "商家编码" -> "merchantCode";
            case "日期" -> "date";
            case "开播时间", "开始时间" -> "start";
            case "下播时间", "结束时间" -> "end";
            case "时段" -> "range";
            case "店铺", "渠道" -> "channel";
            case "时间" -> "time";
            case "直播开始时间" -> "liveStart";
            case "直播结束时间" -> "liveEnd";
            case "新增粉丝数", "新增粉丝汇总" -> "fans";
            case "粉丝抖音号", "用户抖音号" -> "fanNo";
            case "主播昵称" -> "accountName";
            case "主播抖音号" -> "hostDouyin";
            case "直播时长(分钟)", "直播时长" -> "duration";
            case "直播间曝光人数" -> "exposureUsers";
            case "直播间曝光次数" -> "exposureCount";
            case "直播间观看人数" -> "watchUsers";
            case "直播间观看次数" -> "watchCount";
            case "最高在线人数" -> "peakOnline";
            case "平均在线人数" -> "avgOnline";
            case "人均观看时长(分钟)", "人均观看时长" -> "avgWatch";
            case "评论次数" -> "commentCount";
            case "新加直播团人数" -> "newGroup";
            case "粉丝昵称", "昵称" -> "nickname";
            case "品名" -> "rateName";
            case "商品类别", "分类" -> "category";
            case "单件克重", "克重", "克重/sku（单位：g)", "克重/sku（单位：g）" -> "grams";
            case "提成标准" -> "amount";
            case "提成单位", "提成單位", "计提单位" -> "unit";
            case "是否计提" -> "accrue";
            case "商品编码" -> "archive";
            case "讲解次数" -> "explain";
            case "提成额" -> "commission";
            default -> "";
        };
    }

    static boolean personName(String name) {
        if (name == null) {
            return false;
        }
        String value = name.trim();
        if (value.isEmpty() || value.length() > 20 || SKIP_NAMES.contains(value)) {
            return false;
        }
        if (value.startsWith("=") || value.contains("星期") || value.contains("差异") || value.contains("业绩")
                || value.chars().allMatch(Character::isDigit)) {
            return false;
        }
        return !value.contains("SUM") && !value.contains("!");
    }

    private static String cell(Row row, Integer col, DataFormatter fmt) {
        if (row == null || col == null || col < 0) {
            return "";
        }
        return text(row.getCell(col), fmt);
    }

    private static String text(Cell cell, DataFormatter fmt) {
        if (cell == null) {
            return "";
        }
        String value = fmt.formatCellValue(cell).replace('\n', ' ').trim();
        if (value.startsWith("=") || value.startsWith("_xlfn") || value.startsWith("SUBTOTAL")) {
            return "";
        }
        return value;
    }

    private static String firstText(Row row, DataFormatter fmt, Map<String, Integer> cols, String... keys) {
        for (String key : keys) {
            String value = cell(row, cols.get(key), fmt);
            if (!value.isBlank()) {
                return value;
            }
        }
        return "";
    }

    static LocalDateTime dateTime(Cell cell, DataFormatter fmt) {
        if (cell == null) {
            return null;
        }
        CellType type = cell.getCellType() == CellType.FORMULA ? cell.getCachedFormulaResultType() : cell.getCellType();
        if (type == CellType.NUMERIC) {
            double number = cell.getNumericCellValue();
            if (DateUtil.isCellDateFormatted(cell) || (number > 20000 && number < 80000)) {
                return DateUtil.getLocalDateTime(number, false);
            }
        }
        return parseDateTime(text(cell, fmt));
    }

    private static LocalDate dateOnly(Cell cell, DataFormatter fmt) {
        return dateOnly(cell, fmt, 0);
    }

    private static LocalDate dateOnly(Cell cell, DataFormatter fmt, int yearHint) {
        LocalDateTime time = dateTime(cell, fmt);
        if (time != null && time.getYear() > 2000) {
            return time.toLocalDate();
        }
        return monthDay(text(cell, fmt), yearHint);
    }

    static LocalDate monthDay(String raw, int yearHint) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        Matcher matcher = MONTH_DAY.matcher(raw);
        if (!matcher.find()) {
            return null;
        }
        int month = Integer.parseInt(matcher.group(1));
        int day = Integer.parseInt(matcher.group(2));
        int year = yearIn(raw);
        if (year == 0) {
            year = yearHint > 0 ? yearHint : closestYear(month, day);
        }
        try {
            return LocalDate.of(year, month, day);
        } catch (DateTimeException ex) {
            return null;
        }
    }

    private static int sheetYear(Sheet sheet, DataFormatter fmt) {
        int year = yearIn(sheet.getSheetName());
        if (year > 0) {
            return year;
        }
        int last = Math.min(sheet.getLastRowNum(), 8);
        for (int r = 0; r <= last; r++) {
            Row row = sheet.getRow(r);
            if (row == null) {
                continue;
            }
            int cols = Math.min(row.getLastCellNum(), 20);
            for (int c = 0; c < cols; c++) {
                year = yearIn(cell(row, c, fmt));
                if (year > 0) {
                    return year;
                }
            }
        }
        return 0;
    }

    private static int yearIn(String raw) {
        if (raw == null) {
            return 0;
        }
        Matcher matcher = YEAR.matcher(raw);
        return matcher.find() ? Integer.parseInt(matcher.group(1)) : 0;
    }

    private static int closestYear(int month, int day) {
        LocalDate today = LocalDate.now();
        int best = today.getYear();
        long bestDistance = Long.MAX_VALUE;
        for (int year = today.getYear() - 1; year <= today.getYear() + 1; year++) {
            try {
                long distance = Math.abs(java.time.temporal.ChronoUnit.DAYS.between(today, LocalDate.of(year, month, day)));
                if (distance < bestDistance) {
                    bestDistance = distance;
                    best = year;
                }
            } catch (DateTimeException ignored) {
                // 这一天在该年不存在
            }
        }
        return best;
    }

    /** 商家备注只留运营写的部位和公斤，去掉后面的收件人和电话。 */
    public static String merchantNote(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String note = raw;
        int at = note.indexOf("运营备注");
        if (at >= 0) {
            note = note.substring(at + "运营备注".length());
        }
        note = note.replaceFirst("^[：:\\s]+", "");
        int bar = note.indexOf('|');
        if (bar >= 0) {
            note = note.substring(0, bar);
        }
        note = note.replaceAll("1\\d{10}.*", "");
        note = note.replaceAll("[,，]\\s*[\\u4e00-\\u9fa5]{1,4}\\s*$", "");
        return note.trim();
    }

    private static String plain(String raw) {
        if (raw == null) {
            return "";
        }
        String value = raw.trim();
        if (value.isEmpty() || "-".equals(value) || "/".equals(value) || "—".equals(value)) {
            return "";
        }
        return value;
    }

    public static String jsonObject(String raw) {
        if (raw == null) {
            return "";
        }
        int start = raw.indexOf('{');
        int end = raw.lastIndexOf('}');
        if (start < 0 || end <= start) {
            return "";
        }
        return raw.substring(start, end + 1);
    }

    public static XSSFWorkbook scheduleGrid(String title, List<String> dates, List<List<String>> body) {
        XSSFWorkbook wb = new XSSFWorkbook();
        Sheet sheet = wb.createSheet("主播排班表");
        sheet.createRow(0).createCell(0).setCellValue(title == null ? "" : title);
        Row head = sheet.createRow(1);
        head.createCell(0).setCellValue("时间");
        head.createCell(1).setCellValue("店铺");
        if (dates != null) {
            for (int i = 0; i < dates.size(); i++) {
                head.createCell(2 + i).setCellValue(dates.get(i));
            }
        }
        if (body != null) {
            for (int r = 0; r < body.size(); r++) {
                Row row = sheet.createRow(2 + r);
                List<String> cells = body.get(r);
                for (int c = 0; c < cells.size(); c++) {
                    row.createCell(c).setCellValue(cells.get(c) == null ? "" : cells.get(c));
                }
            }
        }
        return wb;
    }

    private static void saleSheet(Workbook wb) {
        sheet(wb, "抖店原始数据", SALE_HEADERS);
    }

    private static void scheduleSheet(Workbook wb) {
        Sheet sheet = wb.createSheet("主播排班表");
        sheet.createRow(0).createCell(0).setCellValue("主播排班表（2026.11.21-11.27）");
        Row head = sheet.createRow(1);
        String[] titles = {"时间", "店铺", "11月21日", "11月22日", "11月23日", "11月24日", "11月25日", "11月26日", "11月27日"};
        for (int i = 0; i < titles.length; i++) {
            head.createCell(i).setCellValue(titles[i]);
            sheet.setColumnWidth(i, 16 * 256);
        }
        Row week = sheet.createRow(2);
        String[] weeks = {"", "", "星期六", "星期日", "星期一", "星期二", "星期三", "星期四", "星期五"};
        for (int i = 0; i < weeks.length; i++) {
            week.createCell(i).setCellValue(weeks[i]);
        }
        Row flagship = sheet.createRow(3);
        flagship.createCell(0).setCellValue("12:00-14:00");
        flagship.createCell(1).setCellValue("旗舰店");
        for (int i = 2; i <= 8; i++) {
            flagship.createCell(i).setCellValue("马雪琴");
        }
        Row hour = sheet.createRow(4);
        hour.createCell(0).setCellValue("16:00-18:00");
        hour.createCell(1).setCellValue("小时达");
        String[] hosts = {"刘婉婉", "刘婉婉", "刘婉婉", "马雪琴", "刘婉婉", "马雪琴", "马雪琴"};
        for (int i = 0; i < hosts.length; i++) {
            hour.createCell(2 + i).setCellValue(hosts[i]);
        }
        sheet.createRow(5).createCell(0).setCellValue("全天培训");
        sheet.createRow(6).createCell(0).setCellValue("试播半小时");
        sheet.createRow(7).createCell(0).setCellValue("试播两小时");
    }

    static LocalDateTime parseDateTime(String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim().replace("：", ":");
        if (value.isEmpty() || value.startsWith("=")) {
            return null;
        }
        String[] patterns = {"yyyy-MM-dd HH:mm:ss", "yyyy/MM/dd HH:mm:ss", "yyyy-M-d H:mm:ss", "yyyy/M/d H:mm:ss",
                "yyyy-MM-dd HH:mm", "yyyy/M/d H:mm", "yyyy-MM-dd", "yyyy/M/d"};
        for (String pattern : patterns) {
            try {
                if (pattern.contains("H")) {
                    return LocalDateTime.parse(value, DateTimeFormatter.ofPattern(pattern));
                }
                return LocalDate.parse(value, DateTimeFormatter.ofPattern(pattern)).atStartOfDay();
            } catch (DateTimeParseException ignored) {
                // try the next pattern
            }
        }
        String[] parts = value.split("[/\\-]");
        if (parts.length >= 3 && parts[0].chars().allMatch(Character::isDigit)) {
            int a = Integer.parseInt(parts[0]);
            int b = Integer.parseInt(parts[1]);
            String rest = parts[2];
            int space = rest.indexOf(' ');
            int c = Integer.parseInt(space < 0 ? rest : rest.substring(0, space));
            LocalDate day;
            if (a > 31) {
                day = LocalDate.of(a, b, c);
            } else {
                int year = c < 100 ? 2000 + c : c;
                day = LocalDate.of(year, a, b);
            }
            if (space < 0) {
                return day.atStartOfDay();
            }
            LocalTime time = LocalTime.parse(rest.substring(space + 1).trim(),
                    DateTimeFormatter.ofPattern("H:mm[:ss]"));
            return day.atTime(time);
        }
        return null;
    }

    static BigDecimal money(String raw, BigDecimal fallback) {
        if (raw == null) {
            return fallback;
        }
        String value = raw.replace("￥", "").replace("¥", "").replace(",", "").replace(" ", "").trim();
        if (value.isEmpty() || "-".equals(value) || "/".equals(value)) {
            return fallback;
        }
        try {
            return new BigDecimal(value);
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private static Integer integer(String raw) {
        BigDecimal value = money(raw, null);
        if (value == null) {
            return null;
        }
        return value.intValue();
    }

    private static String digits(String raw) {
        if (raw == null) {
            return "";
        }
        String value = raw.replace(",", "").replace(".0", "").trim();
        if (value.endsWith(".00")) {
            value = value.substring(0, value.length() - 3);
        }
        return value;
    }

    private static String blank(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private static int status(String raw) {
        if (raw == null) {
            return 0;
        }
        String value = raw.trim();
        if ("停用".equals(value) || "1".equals(value)) {
            return 1;
        }
        return 0;
    }

    static String category(String raw) {
        if (raw == null) {
            return "";
        }
        String value = raw.replace(" ", "").trim();
        return switch (value) {
            case "精品", "精品系列", "premium" -> "premium";
            case "冷鲜", "冷鲜系列", "cold" -> "cold";
            case "组合", "组合系列", "combo" -> "combo";
            case "熟食", "熟食系列", "cooked" -> "cooked";
            case "果蔬", "果蔬系列", "produce" -> "produce";
            case "其他", "other" -> "other";
            case "试播", "trial" -> "trial";
            default -> "";
        };
    }

    static String unit(String raw) {
        if (raw == null) {
            return "";
        }
        String value = raw.replace(" ", "").trim();
        if (value.isEmpty() || "/".equals(value) || "-".equals(value)) {
            return "";
        }
        if ("piece".equalsIgnoreCase(value) || value.contains("件")) {
            return "piece";
        }
        if ("kg".equalsIgnoreCase(value) || value.contains("公斤") || value.contains("千克")) {
            return "kg";
        }
        return "";
    }

    private static Integer accrue(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.trim();
        if ("1".equals(value) || "是".equals(value) || "计提".equals(value)) {
            return 1;
        }
        if ("0".equals(value) || "否".equals(value) || "不计提".equals(value)) {
            return 0;
        }
        return null;
    }

    private static void sheet(Workbook wb, String name, String... headers) {
        Sheet sheet = wb.createSheet(name);
        Row row = sheet.createRow(0);
        for (int i = 0; i < headers.length; i++) {
            row.createCell(i).setCellValue(headers[i]);
            sheet.setColumnWidth(i, 18 * 256);
        }
    }
}
