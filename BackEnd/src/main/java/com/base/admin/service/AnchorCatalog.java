package com.base.admin.service;

import com.base.admin.service.AnchorCommissionCalculator.ProductRule;
import com.base.admin.service.AnchorProductMaps.MapRule;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

/** 核算用的单品标准和映射规则，销售明细、导入和周核算共用这一份。 */
public final class AnchorCatalog {

    private AnchorCatalog() {
    }

    public static List<ProductRule> rules(JdbcTemplate jdbc) {
        return jdbc.query("""
                SELECT product_name, category, amount, unit, accrue, gram_weight
                FROM anc_product_rate
                WHERE is_active = 1 AND status = 0
                """, (rs, row) -> new ProductRule(rs.getString("product_name"), rs.getString("category"),
                rs.getBigDecimal("amount"), rs.getString("unit"), rs.getInt("accrue") == 1,
                rs.getBigDecimal("gram_weight")));
    }

    public static List<MapRule> maps(JdbcTemplate jdbc) {
        return jdbc.query("""
                SELECT sort_no, rule_kind, keyword, unless_keyword, standard_name, category, gram_mode, remark
                FROM anc_product_map
                WHERE is_active = 1 AND status = 0
                ORDER BY sort_no, id
                """, (rs, row) -> new MapRule(rs.getInt("sort_no"), rs.getString("rule_kind"), rs.getString("keyword"),
                rs.getString("unless_keyword"), rs.getString("standard_name"), rs.getString("category"),
                rs.getString("gram_mode"), rs.getString("remark")));
    }
}
