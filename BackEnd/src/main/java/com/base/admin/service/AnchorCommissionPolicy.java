package com.base.admin.service;

import com.base.admin.domain.vo.AncPolicyExampleVO;
import com.base.admin.domain.vo.AncPolicyStepVO;
import com.base.admin.domain.vo.AncPolicyVO;

import java.util.ArrayList;
import java.util.List;

/**
 * 把《主播提成核算方法整理》四个工作表整理成可执行口径。
 * origin=原表 的句子来自表格；origin=补齐 的句子是原表没写、按举例和前后文补上的。
 */
public final class AnchorCommissionPolicy {

    private AnchorCommissionPolicy() {
    }

    public static AncPolicyVO document() {
        AncPolicyVO vo = new AncPolicyVO();
        vo.setSteps(steps());
        vo.setExamples(examples());
        return vo;
    }

    private static List<AncPolicyStepVO> steps() {
        List<AncPolicyStepVO> steps = new ArrayList<>();
        steps.add(step(1, "取直播订单", "原表",
                "按核算时段从抖店下载订单。只保留流量体裁为直播、且支付完成时间不为空的行。"
                        + "带入主订单编号、子订单编号、支付完成时间、选购商品、商品规格、商品数量、商品单价、订单应付金额、运费、订单状态、达人ID、达人昵称、售后状态、流量体裁。"
                        + "商品单价只留作核对，不参与公式。订单状态原表没有再过滤，已支付的订单都进入明细，退款在后面单独处理。"));
        steps.add(step(2, "单品提成", "原表",
                "单品标准就是提成标准。选购商品先按商品映射归类：快手菜和肉蔬套餐按北疆羊肉的冷鲜公斤，只算肉重；南疆按南疆羊肉；熟食、果蔬、内脏和运费不计提。映射可以在商品映射里改。"
                        + "礼盒品名写在选购商品里就命中，去掉空白后更长的品名优先。"
                        + "一行里同时出现两个按件精品（例如羊鲜鲜和胡杨鸽）时，按件标准相加。"
                        + "同城现切、褐牛、北疆这些标题里没有标准品名的，按冷鲜公斤，标准用冷鲜羊肉。"
                        + "部位和公斤写在商品规格或商家备注里。备注里是火锅份数、又没有公斤数的，按熟食，提成记 0。"
                        + "肉蔬套餐按组合系列的冷鲜公斤，只算肉重，不按蔬菜。"
                        + "精品系列：提成标准 × 商品数量。冷鲜系列、组合系列：销售总克重 / 1000 × 提成标准。"
                        + "熟食、果蔬、其他、试播不核算提成。小时达和旗舰店的基础提成都用这一套标准。"));
        steps.add(step(3, "克重、组合和精品公式", "补齐",
                "原表写「精品提成 = 标准 × 数量 - 冷鲜肉品和精品系列核算提成」。按前后文理解为两句话：精品按件计，冷鲜和精品分开核算，精品不从金额里再减冷鲜。"
                        + "单件克重优先用标准上填写的克重。规格里写了「默认」或看不出克数时，就靠这一列，例如原切羊肉卷按 240 克。"
                        + "标准上没写克重时，再从商品规格解析克、千克、公斤、斤；规格里紧跟的乘号数量算进单件克重。"
                        + "规格用分号隔开时，取分号后面的销售重量，不取「打理方式」里一份的克数。例如 500克左右/份;2kg 按 2000 克。"
                        + "肉蔬套餐取「送」前面的肉重，不取后面的蔬菜克数，也不取分号后的整包克数。"
                        + "规格只有「北疆」时，从商家备注里的「一公斤」「2公斤」取重量。"
                        + "解析不出克重时，按公斤的商品提成记 0。"));
        steps.add(step(4, "退款和运费", "原表",
                "额外提成、业绩提成的周净销售额 = 订单应付金额 − 运费 − 退商品金额，小于 0 按 0。"
                        + "退款优先认售后单里状态为「同意退款，退款成功」的行，用子订单编号对售后商品单号，金额取退商品金额。"
                        + "没有售后单时，销售明细售后状态写着「退款成功」且不是售后关闭，按整单已退：单品提成记 0，应付减运费从周净销售额扣除。"
                        + "部分退款不按比例削减按件、按公斤的单品提成；退商品金额已经覆盖应付减运费时，该子订单单品提成记 0。"));
        steps.add(step(5, "主播归属", "原表",
                "主播只记姓名，不挂渠道。排班时选定店铺，小时达或旗舰店。"
                        + "订单按支付完成时间去对这场排班的开播、下播。这场直播详情的实际下播晚于排班下播时，下播按实际时间，超时支付的订单仍算这场。"
                        + "订单上带了渠道时，只对同一渠道的场次。两场重合取开播更晚的一场。"
                        + "达人ID是店铺达人，同一周里各主播的订单往往是同一个达人ID，所以不用达人ID认人。对不上排班的记为未归属。"
                        + "最终发放以抖店订单和排班为准。巨量百应只用来对销售金额。"));
        steps.add(step(6, "新增粉丝", "原表",
                "下载粉丝后剔除抖音号 49136593613（非主播号），这个剔除只作用于粉丝，不删订单。"
                        + "用直播开始时间对排班，再和新增粉丝汇总比对。有差异只标记数据有误，提成用核对确认后的人数。"
                        + "小时达：新增粉丝 1 到 40 人，每人 0.5 元；超过 40 的部分每人 1 元。正好 40 人仍按 0.5 元。0 人计 0。"
                        + "旗舰店：每增加 1 个粉丝 1 元，没有分段。"));
        steps.add(step(7, "周额外提成", "补齐",
                "阶梯是累进，不是整段一个比例。原表举例已经这样算：小时达 30000 元 = (15000−6000)×2% + (30000−15000)×3%；旗舰店 9000 元 = (8000−4000)×2% + (9000−8000)×2.5%。"
                        + "正好卡在档位上限时，高一档还不开始。小时达 6000 元、15000 元，旗舰店 4000 元、8000 元、15000 元都落在低一档。"
                        + "周界原表没写。仓库里的小时达周文件是 2026.10.31 至 11.6，即周六至周五，两个渠道都先按这个周界，可在渠道里改。"
                        + "小时达标题写的是 2026.4.11–2026.5.15。后面的周文件仍在用同一套，所以生效截止日留空，当作现行标准。"
                        + "旗舰店原表没有生效日期，同样当作现行周标准。"));
        return steps;
    }

    private static List<AncPolicyExampleVO> examples() {
        List<AncPolicyExampleVO> rows = new ArrayList<>();
        rows.add(example("小时达", "周净销售额 5000 元", "只算单品，额外提成 0"));
        rows.add(example("小时达", "周净销售额 8000 元", "额外 (8000−6000)×2% = 40 元"));
        rows.add(example("小时达", "周净销售额 30000 元", "额外 (15000−6000)×2% + (30000−15000)×3% = 630 元"));
        rows.add(example("小时达", "新增粉丝 40 人", "40×0.5 = 20 元"));
        rows.add(example("小时达", "新增粉丝 41 人", "40×0.5 + 1×1 = 21 元"));
        rows.add(example("旗舰店", "周净销售额 2800 元", "只算单品，额外提成 0"));
        rows.add(example("旗舰店", "周净销售额 5000 元", "额外 (5000−4000)×2% = 20 元"));
        rows.add(example("旗舰店", "周净销售额 9000 元", "额外 (8000−4000)×2% + (9000−8000)×2.5% = 105 元"));
        rows.add(example("旗舰店", "新增粉丝", "每人 1 元"));
        return rows;
    }

    private static AncPolicyStepVO step(int seq, String title, String origin, String detail) {
        AncPolicyStepVO vo = new AncPolicyStepVO();
        vo.setSeq(seq);
        vo.setTitle(title);
        vo.setOrigin(origin);
        vo.setDetail(detail);
        return vo;
    }

    private static AncPolicyExampleVO example(String channel, String scene, String result) {
        AncPolicyExampleVO vo = new AncPolicyExampleVO();
        vo.setChannel(channel);
        vo.setScene(scene);
        vo.setResult(result);
        return vo;
    }
}
