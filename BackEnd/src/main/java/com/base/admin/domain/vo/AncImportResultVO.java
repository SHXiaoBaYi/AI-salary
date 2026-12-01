package com.base.admin.domain.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
@Schema(description = "主播基础数据导入结果")
public class AncImportResultVO {

    @Schema(description = "新增行数")
    private int inserted;

    @Schema(description = "更新行数")
    private int updated;

    @Schema(description = "失败行数")
    private int failed;

    @Schema(description = "同步进单品标准的新品名数")
    private int products;

    @Schema(description = "补充说明")
    private List<String> notes = new ArrayList<>();

    @Schema(description = "失败原因，最多 30 条")
    private List<String> errors = new ArrayList<>();

    public void error(String message) {
        failed++;
        if (errors.size() < 30 && message != null && !message.isBlank()) {
            errors.add(message);
        }
    }

    public void note(String message) {
        if (message != null && !message.isBlank() && notes.size() < 10) {
            notes.add(message);
        }
    }
}
