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
                          String trafficType, String shopName, String channelCode, String anchorName) {
    }

    public record RefundRow(String afterSaleNo, String subOrderNo, String productName, BigDecimal amount,
                            String status, LocalDateTime refundTime, String remark) {
    }

    public record ScheduleRow(LocalDateTime start, LocalDateTime end, String channelCode, String anchorName,
                              Integer fans, String remark) {
    }

    public record FanRow(String douyinNo, String nickname, LocalDateTime liveStart) {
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
                case "sale" -> sheet(wb, "销售明细",
                        "主订单编号", "子订单编号", "选购商品", "商品规格", "商品数量", "商品单价",
                        "订单应付金额", "运费", "支付完成时间", "订单状态", "达人ID", "达人昵称",
                        "售后状态", "流量体裁", "门店名称");
                case "refund" -> sheet(wb, "售后单",
                        "售后单号", "订单号", "商品单号", "商品名称", "退商品金额（元）", "售后状态",
                        "售后申请时间", "售后原因");
                case "schedule" -> sheet(wb, "排班",
                        "日期", "开播时间", "下播时间", "店铺", "主播", "新增粉丝数", "备注");
                case "fan" -> {
                    sheet(wb, "直播粉丝", "主播", "店铺", "直播开始时间", "直播结束时间", "新增粉丝数");
                    sheet(wb, "粉丝明细", "粉丝抖音号", "粉丝昵称", "直播开始时间");
                }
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
                    cell(row, found.cols.get("anchor"), fmt)));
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
            String status = cell(row, found.cols.get("afterStatus"), fmt);
            if (status.isBlank()) {
                status = "同意退款，退款成功";
            }
            Integer timeCol = found.cols.get("refundTime");
            if (timeCol == null) {
                timeCol = found.cols.get("applyTime");
            }
            rows.add(new RefundRow(
                    digits(cell(row, found.cols.get("afterNo"), fmt)),
                    sub,
                    product,
                    money(amountText, BigDecimal.ZERO),
                    status,
                    dateTime(at(row, timeCol), fmt),
                    cell(row, found.cols.get("reason"), fmt)));
        }
        return rows;
    }

    public static List<ScheduleRow> readSchedules(Workbook wb, String fallbackChannel, List<String> errors) {
        List<ScheduleRow> rows = new ArrayList<>();
        DataFormatter fmt = new DataFormatter();
        for (int s = 0; s < wb.getNumberOfSheets(); s++) {
            Sheet sheet = wb.getSheetAt(s);
            int last = sheet.getLastRowNum();
            for (int r = 0; r <= last; r++) {
                Row row = sheet.getRow(r);
                Map<String, Integer> cols = header(row, fmt);
                if (cols.containsKey("time") && cols.containsKey("channel")) {
                    r = readMatrix(sheet, r, cols, fmt, fallbackChannel, rows, errors);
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
                                  String fallbackChannel, List<ScheduleRow> rows, List<String> errors) {
        Row head = sheet.getRow(headerRow);
        int shopCol = cols.get("channel");
        int timeCol = cols.get("time");
        List<Integer> dateCols = new ArrayList<>();
        List<LocalDate> dates = new ArrayList<>();
        short last = head == null ? 0 : head.getLastCellNum();
        for (int c = shopCol + 1; c < last; c++) {
            LocalDate date = dateOnly(head.getCell(c), fmt);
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
            case "售后申请时间", "退款完成时间" -> "applyTime";
            case "售后原因" -> "reason";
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
        LocalDateTime time = dateTime(cell, fmt);
        if (time != null && time.getYear() > 2000) {
            return time.toLocalDate();
        }
        return null;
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
        String value = raw.replace(".0", "").trim();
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
