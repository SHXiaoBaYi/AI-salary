package com.base.admin.controller;

import com.base.admin.annotation.Log;
import com.base.admin.annotation.RequiresPermission;
import com.base.admin.common.Result;
import com.base.admin.domain.vo.AncImportResultVO;
import com.base.admin.service.AnchorImportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

@Tag(name = "主播基础数据导入", description = "按抖店、售后单、排班和粉丝表的列导入")
@RestController
@RequestMapping("/payroll/anchor/import")
@RequiredArgsConstructor
public class AnchorImportController {

    private final AnchorImportService anchorImportService;

    @Operation(summary = "下载导入模板")
    @GetMapping("/template")
    @RequiresPermission("payroll:anchor:edit")
    public void template(@RequestParam String type, HttpServletResponse response) throws IOException {
        byte[] body = anchorImportService.template(type);
        String fileName = URLEncoder.encode(fileName(type), StandardCharsets.UTF_8).replace("+", "%20");
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment; filename*=UTF-8''" + fileName);
        response.getOutputStream().write(body);
    }

    @Operation(summary = "导入基础数据")
    @PostMapping
    @RequiresPermission("payroll:anchor:edit")
    @Log(title = "主播基础数据导入", businessType = 1)
    public Result<AncImportResultVO> importFile(@RequestParam String type,
                                                 @RequestParam("file") MultipartFile file,
                                                 @RequestParam(required = false) String channelCode) {
        return Result.ok(anchorImportService.importFile(type, file, channelCode));
    }

    private static String fileName(String type) {
        return switch (type) {
            case "host" -> "主播导入模板.xlsx";
            case "sale" -> "销售明细导入模板.xlsx";
            case "refund" -> "售后退款导入模板.xlsx";
            case "schedule" -> "直播排班导入模板.xlsx";
            case "fan" -> "新增粉丝导入模板.xlsx";
            case "live" -> "直播详情导入模板.xlsx";
            case "rate" -> "单品标准导入模板.xlsx";
            default -> "导入模板.xlsx";
        };
    }
}
