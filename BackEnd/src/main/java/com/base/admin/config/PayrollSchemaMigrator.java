package com.base.admin.config;

import com.base.admin.service.AnchorCatalog;
import com.base.admin.service.AnchorCommissionCalculator;
import com.base.admin.service.AnchorLiveService;
import com.base.admin.service.AnchorRosterService;
import com.base.admin.service.AnchorProductMaps;
import com.base.admin.service.AnchorCommissionCalculator.ProductRule;
import com.base.admin.service.AnchorProductMaps.Hit;
import com.base.admin.service.AnchorProductMaps.MapRule;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 30)
@RequiredArgsConstructor
public class PayrollSchemaMigrator implements ApplicationRunner {

    private final JdbcTemplate jdbc;
    private final AnchorLiveService anchorLiveService;
    private final AnchorRosterService anchorRosterService;

    @Override
    public void run(ApplicationArguments args) {
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS pay_dept (
                  id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '部门ID',
                  dept_name   VARCHAR(50)  NOT NULL                COMMENT '部门名称',
                  sort_order  INT          NOT NULL DEFAULT 0      COMMENT '排序',
                  status      TINYINT      NOT NULL DEFAULT 0      COMMENT '0正常 1停用',
                  dingtalk_dept_id BIGINT   NOT NULL DEFAULT 0      COMMENT '钉钉部门ID，0表示手工维护',
                  create_by   VARCHAR(50)  DEFAULT ''              COMMENT '创建者',
                  create_time DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                  update_by   VARCHAR(50)  DEFAULT ''              COMMENT '更新者',
                  update_time DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                  is_active   TINYINT      NOT NULL DEFAULT 1      COMMENT '1有效 0删除',
                  PRIMARY KEY (id),
                  KEY idx_ding_dept (dingtalk_dept_id)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='算薪部门'
                """);
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS pay_post (
                  id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '岗位ID',
                  post_name   VARCHAR(50)  NOT NULL                COMMENT '岗位名称',
                  sort_order  INT          NOT NULL DEFAULT 0      COMMENT '排序',
                  status      TINYINT      NOT NULL DEFAULT 0      COMMENT '0正常 1停用',
                  create_by   VARCHAR(50)  DEFAULT ''              COMMENT '创建者',
                  create_time DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                  update_by   VARCHAR(50)  DEFAULT ''              COMMENT '更新者',
                  update_time DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                  is_active   TINYINT      NOT NULL DEFAULT 1      COMMENT '1有效 0删除',
                  PRIMARY KEY (id)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='算薪岗位'
                """);
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS pay_leave_rule (
                  id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
                  rule_code   VARCHAR(32)  NOT NULL                COMMENT 'personal_1/personal_2',
                  title       VARCHAR(50)  NOT NULL                COMMENT '显示名',
                  meaning     VARCHAR(500) NOT NULL DEFAULT ''     COMMENT '统一口径',
                  unit        VARCHAR(16)  NOT NULL DEFAULT 'day'  COMMENT 'day天 hour小时',
                  deduct_pay  TINYINT      NOT NULL DEFAULT 1      COMMENT '1扣薪 0不扣薪',
                  sort_order  INT          NOT NULL DEFAULT 0      COMMENT '排序',
                  create_by   VARCHAR(50)  DEFAULT ''              COMMENT '创建者',
                  create_time DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                  update_by   VARCHAR(50)  DEFAULT ''              COMMENT '更新者',
                  update_time DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                  is_active   TINYINT      NOT NULL DEFAULT 1      COMMENT '1有效 0删除',
                  PRIMARY KEY (id),
                  UNIQUE KEY uk_rule_code (rule_code)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='事假口径'
                """);
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS pay_employee (
                  id               BIGINT        NOT NULL AUTO_INCREMENT COMMENT '员工ID',
                  dept_id          BIGINT        NOT NULL                COMMENT '部门',
                  post_id          BIGINT        NOT NULL                COMMENT '岗位',
                  employee_name    VARCHAR(50)   NOT NULL                COMMENT '姓名',
                  hire_date        DATE          NOT NULL                COMMENT '入职时间',
                  salary_standard  DECIMAL(12,2) NOT NULL DEFAULT 0      COMMENT '工资标准',
                  employee_no      VARCHAR(32)   NOT NULL DEFAULT ''     COMMENT '工号',
                  phone            VARCHAR(20)   NOT NULL DEFAULT ''     COMMENT '手机号',
                  id_card          VARCHAR(32)   NOT NULL DEFAULT ''     COMMENT '身份证号',
                  bank_account     VARCHAR(40)   NOT NULL DEFAULT ''     COMMENT '银行卡号',
                  bank_name        VARCHAR(80)   NOT NULL DEFAULT ''     COMMENT '开户行',
                  job_status       TINYINT       NOT NULL DEFAULT 1      COMMENT '1在职 0离职',
                  dingtalk_user_id VARCHAR(64)   NOT NULL DEFAULT ''     COMMENT '钉钉企业用户ID',
                  create_by        VARCHAR(50)   DEFAULT ''              COMMENT '创建者',
                  create_time      DATETIME      DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                  update_by        VARCHAR(50)   DEFAULT ''              COMMENT '更新者',
                  update_time      DATETIME      DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                  is_active        TINYINT       NOT NULL DEFAULT 1      COMMENT '1有效 0删除',
                  PRIMARY KEY (id),
                  KEY idx_dept (dept_id),
                  KEY idx_post (post_id),
                  KEY idx_ding_user (dingtalk_user_id)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='算薪员工'
                """);
        ensureColumn("pay_dept", "dingtalk_dept_id",
                "ALTER TABLE pay_dept ADD COLUMN dingtalk_dept_id BIGINT NOT NULL DEFAULT 0 COMMENT '钉钉部门ID，0表示手工维护' AFTER status");
        ensureIndex("pay_dept", "idx_ding_dept", "ALTER TABLE pay_dept ADD INDEX idx_ding_dept (dingtalk_dept_id)");
        ensureColumn("pay_employee", "dingtalk_user_id",
                "ALTER TABLE pay_employee ADD COLUMN dingtalk_user_id VARCHAR(64) NOT NULL DEFAULT '' COMMENT '钉钉企业用户ID' AFTER job_status");
        ensureIndex("pay_employee", "idx_ding_user", "ALTER TABLE pay_employee ADD INDEX idx_ding_user (dingtalk_user_id)");
        ensureColumn("pay_employee", "hukou_type",
                "ALTER TABLE pay_employee ADD COLUMN hukou_type VARCHAR(10) NOT NULL DEFAULT '' COMMENT '户口性质：城镇/农村' AFTER job_status");
        ensureColumn("pay_employee", "work_place",
                "ALTER TABLE pay_employee ADD COLUMN work_place VARCHAR(10) NOT NULL DEFAULT '' COMMENT '工作地：上海/新疆' AFTER job_status");
        ensureIndex("pay_employee", "idx_work_place", "ALTER TABLE pay_employee ADD INDEX idx_work_place (work_place)");
        ensureColumn("pay_employee", "social_base",
                "ALTER TABLE pay_employee ADD COLUMN social_base DECIMAL(12,2) NULL COMMENT '社保缴费基数' AFTER hukou_type");
        ensureColumn("pay_employee", "social_account",
                "ALTER TABLE pay_employee ADD COLUMN social_account VARCHAR(40) NOT NULL DEFAULT '' COMMENT '个人社保账号' AFTER social_base");
        ensureColumn("pay_employee", "grade_id",
                "ALTER TABLE pay_employee ADD COLUMN grade_id BIGINT NOT NULL DEFAULT 0 COMMENT '职级，0未设置' AFTER post_id");
        ensureIndex("pay_employee", "idx_grade", "ALTER TABLE pay_employee ADD INDEX idx_grade (grade_id)");
        ensureSalaryCompositionColumns();
        createGradeTables();
        fillUnsetEmployeeDefaults();
        createSocialTables();
        seedSocialRules();
        createFeeTables();
        createPerformanceTable();
        createRewardTable();
        widenRewardKind();
        createAttendanceSummaryTable();
        createPullTables();
        createWorkCalendar();
        jdbc.update("""
                INSERT INTO sys_menu (menu_id, menu_name, parent_id, sort_order, path, component, menu_type, perms, icon, visible, status, remark, is_active)
                VALUES
                (400, '高管', 0, 2, '/exec', '', 'M', '', 'CrownOutlined', 0, 0, '看工资明细和主播提成结果', 1),
                (410, '财务助理', 0, 3, '/finance', '', 'M', '', 'WalletOutlined', 0, 0, '维护算薪资料、提成标准，并做周核算', 1),
                (420, '运营助理', 0, 4, '/ops', '', 'M', '', 'VideoCameraOutlined', 0, 0, '维护主播、订单、退款、排班和粉丝', 1),
                (401, '工资明细', 400, 1, 'payroll/wage', 'payroll/wage/index', 'C', 'payroll:employee:list', 'PayCircleOutlined', 0, 0, '按当前筛选生成工资明细，不维护员工档案', 1),
                (201, '员工管理', 410, 1, 'payroll/employee', 'payroll/employee/index', 'C', 'payroll:employee:list', 'TeamOutlined', 0, 0, '', 1),
                (202, '员工编辑', 201, 1, '', '', 'F', 'payroll:employee:edit', '#', 0, 0, '', 1),
                (207, '部门', 410, 2, 'payroll/dept', 'payroll/dept/index', 'C', 'payroll:base:list', 'BankOutlined', 0, 0, '维护部门', 1),
                (208, '部门编辑', 207, 1, '', '', 'F', 'payroll:base:edit', '#', 0, 0, '', 1),
                (209, '岗位', 410, 3, 'payroll/post', 'payroll/post/index', 'C', 'payroll:base:list', 'IdcardOutlined', 0, 0, '维护岗位', 1),
                (210, '岗位编辑', 209, 1, '', '', 'F', 'payroll:base:edit', '#', 0, 0, '', 1),
                (219, '职级', 410, 4, 'payroll/grade', 'payroll/grade/index', 'C', 'payroll:base:list', 'TrophyOutlined', 0, 0, '维护职级，事假扣款按职级配置', 1),
                (220, '职级编辑', 219, 1, '', '', 'F', 'payroll:base:edit', '#', 0, 0, '', 1),
                (203, '职级规则', 410, 5, 'payroll/base', 'payroll/base/index', 'C', 'payroll:base:list', 'ProfileOutlined', 0, 0, '按职级配置事假扣款与通报奖惩单价', 1),
                (204, '职级规则编辑', 203, 1, '', '', 'F', 'payroll:base:edit', '#', 0, 0, '', 1),
                (205, '社保缴纳规则', 410, 6, 'payroll/social', 'payroll/social/index', 'C', 'payroll:social:list', 'SafetyCertificateOutlined', 0, 0, '上海、新疆城镇与农村社保比例', 1),
                (206, '社保规则编辑', 205, 1, '', '', 'F', 'payroll:social:edit', '#', 0, 0, '', 1),
                (211, '额外费用', 410, 7, 'payroll/fee', 'payroll/fee/index', 'C', 'payroll:fee:list', 'MoneyCollectOutlined', 0, 0, '核算工资时维护员工额外费用', 1),
                (212, '额外费用编辑', 211, 1, '', '', 'F', 'payroll:fee:edit', '#', 0, 0, '', 1),
                (221, '绩效考核', 410, 8, 'payroll/performance', 'payroll/performance/index', 'C', 'payroll:performance:list', 'FundOutlined', 0, 0, '按月维护员工绩效考核系数', 1),
                (222, '绩效考核编辑', 221, 1, '', '', 'F', 'payroll:performance:edit', '#', 0, 0, '', 1),
                (213, '考勤记录', 410, 9, 'payroll/attendance', 'payroll/attendance/index', 'C', 'payroll:attendance:list', 'CalendarOutlined', 0, 0, '钉钉考勤，核算工资前同步', 1),
                (214, '考勤同步', 213, 1, '', '', 'F', 'payroll:attendance:sync', '#', 0, 0, '', 1),
                (215, '行政通报', 410, 10, 'payroll/bulletin', 'payroll/bulletin/index', 'C', 'payroll:bulletin:list', 'NotificationOutlined', 0, 0, '钉钉行政通报原文', 1),
                (216, '通报同步', 215, 1, '', '', 'F', 'payroll:bulletin:sync', '#', 0, 0, '', 1),
                (223, '通报奖惩', 410, 11, 'payroll/reward', 'payroll/reward/index', 'C', 'payroll:reward:list', 'StarOutlined', 0, 0, '按月维护员工行政通报奖惩金额', 1),
                (224, '通报奖惩编辑', 223, 1, '', '', 'F', 'payroll:reward:edit', '#', 0, 0, '', 1),
                (217, '计薪天数', 410, 12, 'payroll/calendar', 'payroll/calendar/index', 'C', 'payroll:calendar:list', 'ScheduleOutlined', 0, 0, '按国务院放假安排生成，可改休息出勤计薪', 1),
                (218, '计薪天数编辑', 217, 1, '', '', 'F', 'payroll:calendar:edit', '#', 0, 0, '', 1)
                ON DUPLICATE KEY UPDATE
                  component = VALUES(component),
                  menu_type = VALUES(menu_type),
                  perms = VALUES(perms),
                  is_active = 1
                """);
        // 名称、上级目录、排序和 path 以库里手工调整为准，启动时不覆盖。
        // 发版被旧包冲掉后，菜单行可能还在但角色授权被关掉，强制给超管加回
        jdbc.update("""
                INSERT IGNORE INTO sys_role_menu (role_id, menu_id, is_active)
                SELECT 1, menu_id, 1 FROM sys_menu WHERE menu_id IN (400, 410, 420, 401, 201, 202, 203, 204, 205, 206, 207, 208, 209, 210, 211, 212, 213, 214, 215, 216, 217, 218, 219, 220, 221, 222, 223, 224)
                """);
        jdbc.update("""
                UPDATE sys_role_menu
                SET is_active = 1
                WHERE role_id = 1
                  AND menu_id IN (400, 410, 420, 401, 201, 202, 203, 204, 205, 206, 207, 208, 209, 210, 211, 212, 213, 214, 215, 216, 217, 218, 219, 220, 221, 222, 223, 224)
                """);
        seedAnchorCommission();
        Integer menuCount = jdbc.queryForObject("""
                SELECT COUNT(1) FROM sys_menu
                WHERE is_active = 1 AND menu_id BETWEEN 200 AND 224
                """, Integer.class);
        Integer roleMenuCount = jdbc.queryForObject("""
                SELECT COUNT(1) FROM sys_role_menu
                WHERE is_active = 1 AND role_id = 1 AND menu_id BETWEEN 200 AND 224
                """, Integer.class);
        log.info("算薪菜单已恢复 menu={} roleMenu={}", menuCount, roleMenuCount);
        log.info("算薪部门、岗位、职级、事假规则、社保规则与员工档案已同步");
    }

    private void createGradeTables() {
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS pay_grade (
                  id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '职级ID',
                  grade_name  VARCHAR(50)  NOT NULL                COMMENT '职级名称',
                  sort_order  INT          NOT NULL DEFAULT 0      COMMENT '排序',
                  status      TINYINT      NOT NULL DEFAULT 0      COMMENT '0正常 1停用',
                  create_by   VARCHAR(50)  DEFAULT ''              COMMENT '创建者',
                  create_time DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                  update_by   VARCHAR(50)  DEFAULT ''              COMMENT '更新者',
                  update_time DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                  is_active   TINYINT      NOT NULL DEFAULT 1      COMMENT '1有效 0删除',
                  PRIMARY KEY (id)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='算薪职级'
                """);
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS pay_late_rule (
                  id                BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
                  grade_id          BIGINT        NOT NULL                COMMENT '职级',
                  allow_count       INT           NOT NULL DEFAULT 3      COMMENT '事假2起算门槛：迟到早退超过该次数才记事假2',
                  personal1_amount  DECIMAL(12,2) NOT NULL DEFAULT 0      COMMENT '事假1整月定额，当月有迟到早退即扣，超门槛仍扣',
                  personal2_amount  DECIMAL(12,2) NOT NULL DEFAULT 0      COMMENT '事假2每次扣款',
                  reward_amount       DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '兼容旧字段：通报嘉奖',
                  punish_amount       DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '兼容旧字段：通报批评',
                  amt_verbal_praise   DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '口头表扬一次',
                  amt_commendation    DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '通报嘉奖一次',
                  amt_merit           DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '记功一次',
                  amt_major_merit     DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '记大功一次',
                  amt_verbal_critic   DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '口头批评一次',
                  amt_bulletin_critic DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '通报批评一次',
                  amt_demerit         DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '记过一次',
                  amt_major_demerit   DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '记大过一次',
                  create_by         VARCHAR(50)   DEFAULT ''              COMMENT '创建者',
                  create_time       DATETIME      DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                  update_by         VARCHAR(50)   DEFAULT ''              COMMENT '更新者',
                  update_time       DATETIME      DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                  is_active         TINYINT       NOT NULL DEFAULT 1      COMMENT '1有效 0删除',
                  PRIMARY KEY (id),
                  UNIQUE KEY uk_late_grade (grade_id)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='职级事假与通报奖惩单价'
                """);
        ensureColumn("pay_late_rule", "reward_amount",
                "ALTER TABLE pay_late_rule ADD COLUMN reward_amount DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '兼容旧字段：通报嘉奖' AFTER personal2_amount");
        ensureColumn("pay_late_rule", "punish_amount",
                "ALTER TABLE pay_late_rule ADD COLUMN punish_amount DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '兼容旧字段：通报批评' AFTER reward_amount");
        ensureColumn("pay_late_rule", "amt_verbal_praise",
                "ALTER TABLE pay_late_rule ADD COLUMN amt_verbal_praise DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '口头表扬一次' AFTER punish_amount");
        ensureColumn("pay_late_rule", "amt_commendation",
                "ALTER TABLE pay_late_rule ADD COLUMN amt_commendation DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '通报嘉奖一次' AFTER amt_verbal_praise");
        ensureColumn("pay_late_rule", "amt_merit",
                "ALTER TABLE pay_late_rule ADD COLUMN amt_merit DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '记功一次' AFTER amt_commendation");
        ensureColumn("pay_late_rule", "amt_major_merit",
                "ALTER TABLE pay_late_rule ADD COLUMN amt_major_merit DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '记大功一次' AFTER amt_merit");
        ensureColumn("pay_late_rule", "amt_verbal_critic",
                "ALTER TABLE pay_late_rule ADD COLUMN amt_verbal_critic DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '口头批评一次' AFTER amt_major_merit");
        ensureColumn("pay_late_rule", "amt_bulletin_critic",
                "ALTER TABLE pay_late_rule ADD COLUMN amt_bulletin_critic DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '通报批评一次' AFTER amt_verbal_critic");
        ensureColumn("pay_late_rule", "amt_demerit",
                "ALTER TABLE pay_late_rule ADD COLUMN amt_demerit DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '记过一次' AFTER amt_bulletin_critic");
        ensureColumn("pay_late_rule", "amt_major_demerit",
                "ALTER TABLE pay_late_rule ADD COLUMN amt_major_demerit DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '记大过一次' AFTER amt_demerit");
        jdbc.update("""
                UPDATE pay_late_rule
                SET amt_commendation = reward_amount
                WHERE is_active = 1 AND amt_commendation = 0 AND reward_amount <> 0
                """);
        jdbc.update("""
                UPDATE pay_late_rule
                SET amt_bulletin_critic = punish_amount
                WHERE is_active = 1 AND amt_bulletin_critic = 0 AND punish_amount <> 0
                """);
    }

    /** 工作地、职级只补空值：工作地默认新疆，职级默认一线员工。已填写的不改。 */
    private void fillUnsetEmployeeDefaults() {
        jdbc.update("""
                INSERT INTO pay_grade (grade_name, sort_order, status, create_by, is_active)
                SELECT '一线员工', 0, 0, 'system', 1
                WHERE NOT EXISTS (
                  SELECT 1 FROM pay_grade WHERE grade_name = '一线员工' AND is_active = 1
                )
                """);
        List<Long> gradeIds = jdbc.query("""
                SELECT id FROM pay_grade
                WHERE grade_name = '一线员工' AND is_active = 1
                ORDER BY status, id
                LIMIT 1
                """, (rs, row) -> rs.getLong(1));
        if (gradeIds.isEmpty()) {
            log.warn("未找到职级「一线员工」，跳过员工默认职级回填");
            return;
        }
        Long gradeId = gradeIds.get(0);
        Integer rules = jdbc.queryForObject("""
                SELECT COUNT(1) FROM pay_late_rule WHERE grade_id = ? AND is_active = 1
                """, Integer.class, gradeId);
        if (rules == null || rules == 0) {
            jdbc.update("""
                    INSERT INTO pay_late_rule
                      (grade_id, allow_count, personal1_amount, personal2_amount, reward_amount, punish_amount, create_by, is_active)
                    VALUES (?, 3, 0, 0, 0, 0, 'system', 1)
                    """, gradeId);
        }
        int places = jdbc.update("""
                UPDATE pay_employee
                SET work_place = '新疆'
                WHERE is_active = 1 AND (work_place IS NULL OR work_place = '')
                """);
        int grades = jdbc.update("""
                UPDATE pay_employee
                SET grade_id = ?
                WHERE is_active = 1 AND (grade_id IS NULL OR grade_id = 0)
                """, gradeId);
        log.info("未设置的工作地补为新疆 {} 人，未设置的职级补为一线员工 {} 人", places, grades);
    }

    private void createFeeTables() {
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS pay_fee_category (
                  id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
                  category_name VARCHAR(40)  NOT NULL                COMMENT '费用类目',
                  month_rule    VARCHAR(10)  NOT NULL DEFAULT ''     COMMENT 'hire=归属入职月且不可改',
                  fee_kind      VARCHAR(10)  NOT NULL DEFAULT 'deduct' COMMENT 'add加钱类 deduct扣费类',
                  sort_order    INT          NOT NULL DEFAULT 0      COMMENT '排序',
                  create_by     VARCHAR(50)  DEFAULT ''              COMMENT '创建者',
                  create_time   DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                  update_by     VARCHAR(50)  DEFAULT ''              COMMENT '更新者',
                  update_time   DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                  is_active     TINYINT      NOT NULL DEFAULT 1      COMMENT '1有效 0删除',
                  PRIMARY KEY (id)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='员工额外费用类目'
                """);
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS pay_employee_fee (
                  id           BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
                  employee_id  BIGINT        NOT NULL                COMMENT '员工',
                  category_id  BIGINT        NOT NULL                COMMENT '费用类目',
                  fee_month    CHAR(7)       NOT NULL DEFAULT ''     COMMENT '归属月份 yyyy-MM',
                  amount       DECIMAL(12,2) NOT NULL                COMMENT '金额',
                  image_url    VARCHAR(255)  NOT NULL DEFAULT ''     COMMENT '截图路径',
                  remark       VARCHAR(500)  NOT NULL DEFAULT ''     COMMENT '备注',
                  create_by    VARCHAR(50)   DEFAULT ''              COMMENT '创建者',
                  create_time  DATETIME      DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                  update_by    VARCHAR(50)   DEFAULT ''              COMMENT '更新者',
                  update_time  DATETIME      DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                  is_active    TINYINT       NOT NULL DEFAULT 1      COMMENT '1有效 0删除',
                  PRIMARY KEY (id),
                  KEY idx_fee_employee (employee_id),
                  KEY idx_fee_category (category_id),
                  KEY idx_fee_month (fee_month)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='员工额外费用'
                """);
        ensureColumn("pay_employee_fee", "fee_month",
                "ALTER TABLE pay_employee_fee ADD COLUMN fee_month CHAR(7) NOT NULL DEFAULT '' COMMENT '归属月份 yyyy-MM' AFTER category_id");
        ensureIndex("pay_employee_fee", "idx_fee_month",
                "ALTER TABLE pay_employee_fee ADD INDEX idx_fee_month (fee_month)");
        ensureColumn("pay_fee_category", "month_rule",
                "ALTER TABLE pay_fee_category ADD COLUMN month_rule VARCHAR(10) NOT NULL DEFAULT '' COMMENT 'hire=归属入职月且不可改' AFTER category_name");
        ensureColumn("pay_fee_category", "fee_kind",
                "ALTER TABLE pay_fee_category ADD COLUMN fee_kind VARCHAR(10) NOT NULL DEFAULT 'deduct' COMMENT 'add加钱类 deduct扣费类' AFTER month_rule");
        jdbc.update("""
                INSERT INTO pay_fee_category (category_name, month_rule, fee_kind, sort_order, create_by, is_active)
                SELECT '新入职人员碳14费用', 'hire', 'deduct', 1, 'system', 1
                WHERE NOT EXISTS (
                  SELECT 1 FROM pay_fee_category WHERE category_name = '新入职人员碳14费用' AND is_active = 1
                )
                """);
        jdbc.update("""
                INSERT INTO pay_fee_category (category_name, month_rule, fee_kind, sort_order, create_by, is_active)
                SELECT '个税', '', 'deduct', 2, 'system', 1
                WHERE NOT EXISTS (
                  SELECT 1 FROM pay_fee_category WHERE category_name = '个税' AND is_active = 1
                )
                """);
        jdbc.update("""
                UPDATE pay_fee_category
                SET month_rule = 'hire'
                WHERE category_name = '新入职人员碳14费用' AND is_active = 1 AND month_rule = ''
                """);
        jdbc.update("""
                UPDATE pay_fee_category
                SET fee_kind = 'deduct'
                WHERE is_active = 1 AND (fee_kind IS NULL OR fee_kind = '')
                """);
        jdbc.update("""
                UPDATE pay_fee_category
                SET fee_kind = 'deduct'
                WHERE category_name = '个税' AND is_active = 1 AND fee_kind <> 'deduct'
                """);
    }

    private void createPerformanceTable() {
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS pay_performance (
                  id           BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
                  employee_id  BIGINT        NOT NULL                COMMENT '员工',
                  period       CHAR(7)       NOT NULL                COMMENT '考核月份 yyyy-MM',
                  coefficient  DECIMAL(8,4)  NOT NULL DEFAULT 1.0000 COMMENT '绩效考核系数',
                  remark       VARCHAR(500)  NOT NULL DEFAULT ''     COMMENT '备注',
                  create_by    VARCHAR(50)   DEFAULT ''              COMMENT '创建者',
                  create_time  DATETIME      DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                  update_by    VARCHAR(50)   DEFAULT ''              COMMENT '更新者',
                  update_time  DATETIME      DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                  is_active    TINYINT       NOT NULL DEFAULT 1      COMMENT '1有效 0删除',
                  PRIMARY KEY (id),
                  UNIQUE KEY uk_perf_emp_period (employee_id, period),
                  KEY idx_perf_period (period)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='员工月度绩效考核系数'
                """);
    }

    private void ensureSalaryCompositionColumns() {
        ensureColumn("pay_employee", "amt_post",
                "ALTER TABLE pay_employee ADD COLUMN amt_post DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '岗位工资' AFTER salary_standard");
        ensureColumn("pay_employee", "amt_full_attendance",
                "ALTER TABLE pay_employee ADD COLUMN amt_full_attendance DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '全勤工资' AFTER amt_post");
        ensureColumn("pay_employee", "amt_social_subsidy",
                "ALTER TABLE pay_employee ADD COLUMN amt_social_subsidy DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '社会保险补贴' AFTER amt_full_attendance");
        ensureColumn("pay_employee", "amt_housing_subsidy",
                "ALTER TABLE pay_employee ADD COLUMN amt_housing_subsidy DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '公积金补贴' AFTER amt_social_subsidy");
        ensureColumn("pay_employee", "amt_transport",
                "ALTER TABLE pay_employee ADD COLUMN amt_transport DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '交通通讯补助' AFTER amt_housing_subsidy");
        ensureColumn("pay_employee", "amt_noncompete",
                "ALTER TABLE pay_employee ADD COLUMN amt_noncompete DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '竞业费' AFTER amt_transport");
        ensureColumn("pay_employee", "amt_hygiene",
                "ALTER TABLE pay_employee ADD COLUMN amt_hygiene DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '洗理费' AFTER amt_noncompete");
        ensureColumn("pay_employee", "amt_fixed_overtime",
                "ALTER TABLE pay_employee ADD COLUMN amt_fixed_overtime DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '固定加班费' AFTER amt_hygiene");
        // 历史只有工资标准、构成全 0 的，先全部记到岗位工资，便于后续拆分
        jdbc.update("""
                UPDATE pay_employee
                SET amt_post = salary_standard
                WHERE is_active = 1
                  AND salary_standard > 0
                  AND amt_post = 0 AND amt_full_attendance = 0 AND amt_social_subsidy = 0
                  AND amt_housing_subsidy = 0 AND amt_transport = 0 AND amt_noncompete = 0
                  AND amt_hygiene = 0 AND amt_fixed_overtime = 0
                """);
    }

    private void widenRewardKind() {
        Integer len = jdbc.queryForObject("""
                SELECT CHARACTER_MAXIMUM_LENGTH FROM information_schema.COLUMNS
                WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'pay_reward' AND COLUMN_NAME = 'reward_kind'
                """, Integer.class);
        if (len != null && len < 20) {
            jdbc.execute("""
                    ALTER TABLE pay_reward
                    MODIFY COLUMN reward_kind VARCHAR(20) NOT NULL
                    COMMENT '口头表扬/通报嘉奖/记功/记大功/口头批评/通报批评/记过/记大过'
                    """);
        }
    }

    private void createAttendanceSummaryTable() {
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS pay_attendance_summary (
                  id                    BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
                  period                CHAR(7)       NOT NULL                COMMENT '算薪月份',
                  employee_id           BIGINT        NOT NULL DEFAULT 0      COMMENT '员工',
                  dingtalk_user_id      VARCHAR(64)   NOT NULL DEFAULT ''     COMMENT '钉钉用户ID',
                  employee_name         VARCHAR(50)   NOT NULL DEFAULT ''     COMMENT '姓名',
                  dept_name             VARCHAR(50)   NOT NULL DEFAULT ''     COMMENT '部门',
                  late_early_count      INT           NOT NULL DEFAULT 0      COMMENT '迟到早退次数',
                  personal1_count       INT           NOT NULL DEFAULT 0      COMMENT '事假1次数(0或1)',
                  personal2_count       INT           NOT NULL DEFAULT 0      COMMENT '事假2次数',
                  absent_count          INT           NOT NULL DEFAULT 0      COMMENT '旷工次数',
                  missing_card_count    INT           NOT NULL DEFAULT 0      COMMENT '缺卡次数',
                  annual_leave_days     DECIMAL(8,2)  NOT NULL DEFAULT 0      COMMENT '年假天数',
                  special_leave_days    DECIMAL(8,2)  NOT NULL DEFAULT 0      COMMENT '婚丧产假天数',
                  actual_rest_days      DECIMAL(8,2)  NOT NULL DEFAULT 0      COMMENT '本月实休(调休使用)',
                  remaining_comp_days   DECIMAL(8,2)  NOT NULL DEFAULT 0      COMMENT '剩余调休',
                  create_time           DATETIME      DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                  update_time           DATETIME      DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                  PRIMARY KEY (id),
                  UNIQUE KEY uk_att_sum (period, dingtalk_user_id),
                  KEY idx_att_sum_emp (employee_id),
                  KEY idx_att_sum_period (period)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='员工月度考勤汇总'
                """);
    }

    private void createRewardTable() {
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS pay_reward (
                  id              BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
                  period          CHAR(7)       NOT NULL                COMMENT '算薪月份 yyyy-MM',
                  employee_id     BIGINT        NOT NULL                COMMENT '员工',
                  bulletin_id     BIGINT        NULL                    COMMENT '关联行政通报',
                  blackboard_id   VARCHAR(64)   NOT NULL DEFAULT ''     COMMENT '钉钉公告ID',
                  reward_kind     VARCHAR(20)   NOT NULL                COMMENT '口头表扬/通报嘉奖/记功/记大功/口头批评/通报批评/记过/记大过',
                  reason          VARCHAR(500)  NOT NULL DEFAULT ''     COMMENT '事由',
                  times           INT           NOT NULL DEFAULT 1      COMMENT '次数',
                  unit_amount     DECIMAL(12,2) NULL                    COMMENT '职级单价',
                  amount          DECIMAL(12,2) NOT NULL DEFAULT 0      COMMENT '最终金额，奖为正惩为负',
                  amount_source   VARCHAR(20)   NOT NULL DEFAULT 'grade' COMMENT 'bulletin明文/grade职级/manual手工',
                  remark          VARCHAR(500)  NOT NULL DEFAULT ''     COMMENT '备注',
                  create_by       VARCHAR(50)   DEFAULT ''              COMMENT '创建者',
                  create_time     DATETIME      DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                  update_by       VARCHAR(50)   DEFAULT ''              COMMENT '更新者',
                  update_time     DATETIME      DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                  is_active       TINYINT       NOT NULL DEFAULT 1      COMMENT '1有效 0删除',
                  PRIMARY KEY (id),
                  KEY idx_reward_period (period),
                  KEY idx_reward_employee (employee_id),
                  KEY idx_reward_bulletin (bulletin_id)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='员工月度行政通报奖惩'
                """);
    }

    private void createPullTables() {
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS pay_attendance (
                  id               BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
                  period           CHAR(7)      NOT NULL                COMMENT '核算月份 yyyy-MM',
                  dingtalk_user_id VARCHAR(64)  NOT NULL DEFAULT ''     COMMENT '钉钉用户ID',
                  employee_name    VARCHAR(50)  NOT NULL DEFAULT ''     COMMENT '姓名',
                  dept_name        VARCHAR(50)  NOT NULL DEFAULT ''     COMMENT '部门',
                  work_date        DATE         NOT NULL                COMMENT '工作日',
                  check_type       VARCHAR(20)  NOT NULL DEFAULT ''     COMMENT 'OnDuty上班 OffDuty下班',
                  time_result      VARCHAR(32)  NOT NULL DEFAULT ''     COMMENT '打卡结果',
                  location_result  VARCHAR(20)  NOT NULL DEFAULT ''     COMMENT '位置结果',
                  user_check_time  DATETIME     NULL                    COMMENT '实际打卡时间',
                  base_check_time  DATETIME     NULL                    COMMENT '应打卡时间',
                  source_id        VARCHAR(64)  NOT NULL DEFAULT ''     COMMENT '钉钉记录ID',
                  PRIMARY KEY (id),
                  KEY idx_att_period (period, work_date),
                  KEY idx_att_user (dingtalk_user_id)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='钉钉考勤打卡结果'
                """);
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS pay_bulletin (
                  id             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
                  period         CHAR(7)      NOT NULL                COMMENT '核算月份 yyyy-MM',
                  blackboard_id  VARCHAR(64)  NOT NULL                COMMENT '钉钉公告ID',
                  title          VARCHAR(200) NOT NULL DEFAULT ''     COMMENT '标题',
                  category_name  VARCHAR(80)  NOT NULL DEFAULT ''     COMMENT '分类',
                  author         VARCHAR(50)  NOT NULL DEFAULT ''     COMMENT '发布人',
                  bulletin_kind  VARCHAR(20)  NOT NULL DEFAULT ''     COMMENT '口头表扬等八类或通报',
                  plain_content  MEDIUMTEXT                           COMMENT '正文纯文本',
                  publish_time   DATETIME     NULL                    COMMENT '发布时间',
                  receiver_text  VARCHAR(500) NOT NULL DEFAULT ''     COMMENT '接收范围',
                  PRIMARY KEY (id),
                  UNIQUE KEY uk_bulletin_period (period, blackboard_id)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='钉钉行政通报'
                """);
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS pay_dingtalk_pull (
                  id           BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
                  pull_type    VARCHAR(20) NOT NULL                COMMENT 'attendance/bulletin',
                  period       CHAR(7)     NOT NULL                COMMENT '核算月份',
                  record_count INT         NOT NULL DEFAULT 0      COMMENT '条数',
                  synced_at    DATETIME    NOT NULL                COMMENT '同步时间',
                  synced_by    VARCHAR(50) NOT NULL DEFAULT ''     COMMENT '操作人',
                  PRIMARY KEY (id),
                  UNIQUE KEY uk_pull (pull_type, period)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='钉钉考勤与通报同步记录'
                """);
    }

    private void createWorkCalendar() {
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS pay_work_calendar (
                  id             BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
                  cal_year       INT         NOT NULL                COMMENT '年份',
                  cal_month      INT         NOT NULL                COMMENT '月份',
                  calendar_days  INT         NOT NULL                COMMENT '日历天数',
                  holiday_name   VARCHAR(20) NOT NULL DEFAULT ''     COMMENT '法定假名称',
                  holiday_days   INT         NOT NULL DEFAULT 0      COMMENT '法定假天数',
                  dual_rest      INT         NOT NULL DEFAULT 0      COMMENT '双休休息',
                  dual_work      INT         NOT NULL DEFAULT 0      COMMENT '双休出勤',
                  dual_pay       INT         NOT NULL DEFAULT 0      COMMENT '双休计薪',
                  single_rest    INT         NOT NULL DEFAULT 0      COMMENT '单休休息',
                  single_work    INT         NOT NULL DEFAULT 0      COMMENT '单休出勤',
                  single_pay     INT         NOT NULL DEFAULT 0      COMMENT '单休计薪',
                  alt_rest       INT         NOT NULL DEFAULT 0      COMMENT '大小周休息',
                  alt_work       INT         NOT NULL DEFAULT 0      COMMENT '大小周出勤',
                  alt_pay        INT         NOT NULL DEFAULT 0      COMMENT '大小周计薪',
                  PRIMARY KEY (id),
                  UNIQUE KEY uk_work_calendar (cal_year, cal_month)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='计薪天数'
                """);
        Integer seeded = jdbc.queryForObject(
                "SELECT COUNT(1) FROM pay_work_calendar WHERE cal_year = 2026", Integer.class);
        if (seeded != null && seeded > 0) {
            return;
        }
        jdbc.update("""
                INSERT INTO pay_work_calendar
                  (cal_year, cal_month, calendar_days, holiday_name, holiday_days,
                   dual_rest, dual_work, dual_pay, single_rest, single_work, single_pay,
                   alt_rest, alt_work, alt_pay)
                VALUES
                (2026, 1, 31, '元旦', 1, 10, 21, 22, 5, 26, 27, 8, 23, 24),
                (2026, 2, 28, '春节', 4, 12, 16, 20, 8, 20, 24, 10, 18, 22),
                (2026, 3, 31, '', 0, 9, 22, 22, 5, 26, 26, 7, 24, 24),
                (2026, 4, 30, '清明节', 1, 9, 21, 22, 4, 26, 27, 6, 24, 25),
                (2026, 5, 31, '劳动节', 2, 12, 19, 21, 7, 24, 26, 9, 22, 24),
                (2026, 6, 30, '端午节', 1, 9, 21, 22, 5, 25, 26, 7, 23, 24),
                (2026, 7, 31, '', 0, 8, 23, 23, 4, 27, 27, 6, 25, 25),
                (2026, 8, 31, '', 0, 10, 21, 21, 5, 26, 26, 8, 23, 23),
                (2026, 9, 30, '中秋节', 1, 8, 22, 23, 5, 25, 26, 7, 23, 24),
                (2026, 10, 31, '国庆节', 3, 13, 18, 21, 7, 24, 27, 9, 22, 25),
                (2026, 11, 30, '', 0, 9, 21, 21, 5, 25, 25, 7, 23, 23),
                (2026, 12, 31, '', 0, 8, 23, 23, 4, 27, 27, 6, 25, 25)
                """);
    }

    private void createSocialTables() {
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS pay_social_rule (
                  id           BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
                  rule_code    VARCHAR(32)   NOT NULL                COMMENT '规则编码',
                  region_name  VARCHAR(20)   NOT NULL                COMMENT '地区',
                  hukou_type   VARCHAR(10)   NOT NULL                COMMENT '城镇/农村',
                  base_min     DECIMAL(12,2) NOT NULL                COMMENT '缴费基数下限',
                  base_max     DECIMAL(12,2) NOT NULL                COMMENT '缴费基数上限',
                  remark       VARCHAR(500)  NOT NULL DEFAULT ''     COMMENT '口径说明',
                  sort_order   INT           NOT NULL DEFAULT 0      COMMENT '排序',
                  create_by    VARCHAR(50)   DEFAULT ''              COMMENT '创建者',
                  create_time  DATETIME      DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                  update_by    VARCHAR(50)   DEFAULT ''              COMMENT '更新者',
                  update_time  DATETIME      DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                  is_active    TINYINT       NOT NULL DEFAULT 1      COMMENT '1有效 0删除',
                  PRIMARY KEY (id),
                  UNIQUE KEY uk_social_rule (rule_code)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='社保缴纳规则'
                """);
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS pay_social_rule_item (
                  id             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
                  rule_id        BIGINT       NOT NULL                COMMENT '规则ID',
                  item_code      VARCHAR(32)  NOT NULL                COMMENT '险种编码',
                  item_name      VARCHAR(40)  NOT NULL                COMMENT '险种名称',
                  employer_rate  DECIMAL(6,2) NOT NULL DEFAULT 0      COMMENT '单位比例，百分数',
                  personal_rate  DECIMAL(6,2) NOT NULL DEFAULT 0      COMMENT '个人比例，百分数',
                  base_min       DECIMAL(12,2) NULL                   COMMENT '本险种基数下限，空则用社保基数',
                  base_max       DECIMAL(12,2) NULL                   COMMENT '本险种基数上限，空则用社保基数',
                  sort_order     INT          NOT NULL DEFAULT 0      COMMENT '排序',
                  is_active      TINYINT      NOT NULL DEFAULT 1      COMMENT '1有效 0删除',
                  PRIMARY KEY (id),
                  UNIQUE KEY uk_rule_item (rule_id, item_code)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='社保缴纳规则险种'
                """);
        ensureColumn("pay_social_rule_item", "base_min",
                "ALTER TABLE pay_social_rule_item ADD COLUMN base_min DECIMAL(12,2) NULL COMMENT '本险种基数下限，空则用社保基数' AFTER personal_rate");
        ensureColumn("pay_social_rule_item", "base_max",
                "ALTER TABLE pay_social_rule_item ADD COLUMN base_max DECIMAL(12,2) NULL COMMENT '本险种基数上限，空则用社保基数' AFTER base_min");
    }

    private void seedSocialRules() {
        seedSocialRule("sh_urban", "上海", "城镇", "7546.00", "37731.00", 1,
                "适用2026年7月至2027年6月。在职职工不因户口区分比例，与农村相同。工伤默认一类行业0.2%，实际费率0.2%–1.9%。医疗含生育。",
                items("pension", "养老保险", "16", "8", 1,
                        "medical", "医疗保险（含生育）", "9", "2", 2,
                        "unemployment", "失业保险", "0.50", "0.50", 3,
                        "injury", "工伤保险", "0.20", "0", 4));
        seedSocialRule("sh_rural", "上海", "农村", "7546.00", "37731.00", 2,
                "适用2026年7月至2027年6月。上海在职职工城镇与农村缴费比例相同。工伤默认一类行业0.2%。医疗含生育。",
                items("pension", "养老保险", "16", "8", 1,
                        "medical", "医疗保险（含生育）", "9", "2", 2,
                        "unemployment", "失业保险", "0.50", "0.50", 3,
                        "injury", "工伤保险", "0.20", "0", 4));
        seedSocialRule("xj_urban", "新疆", "城镇", "5246.00", "26231.00", 3,
                "2026年职工养老、失业、工伤基数5246–26231元。医疗、失业、工伤、生育按乌鲁木齐现行职工标准，工伤默认一类0.2%。",
                items("pension", "养老保险", "16", "8", 1,
                        "medical", "医疗保险", "9", "2", 2,
                        "unemployment", "失业保险", "0.50", "0.50", 3,
                        "injury", "工伤保险", "0.20", "0", 4,
                        "maternity", "生育保险", "0.80", "0", 5));
        seedSocialRule("xj_rural", "新疆", "农村", "5246.00", "26231.00", 4,
                "与新疆城镇职工相同，但失业保险个人不缴。农民合同工由单位缴纳失业保险0.5%，个人不扣。",
                items("pension", "养老保险", "16", "8", 1,
                        "medical", "医疗保险", "9", "2", 2,
                        "unemployment", "失业保险", "0.50", "0", 3,
                        "injury", "工伤保险", "0.20", "0", 4,
                        "maternity", "生育保险", "0.80", "0", 5));
        ensureHousingFund("sh_urban", "7", "7", "2740.00", "37731.00",
                "住房公积金基数2740–37731元，单位和个人各5%–7%，默认各7%。补充公积金自愿，各1%–5%。");
        ensureHousingFund("sh_rural", "7", "7", "2740.00", "37731.00",
                "住房公积金基数2740–37731元，单位和个人各5%–7%，默认各7%。城镇与农村职工相同。");
        ensureHousingFund("xj_urban", "12", "12", "2070.00", "35071.00",
                "住房公积金基数2070–35071元，单位和个人各5%–12%且比例相同，默认各12%。");
        ensureHousingFund("xj_rural", "12", "12", "2070.00", "35071.00",
                "住房公积金与新疆城镇职工相同：基数2070–35071元，默认各12%。");
    }

    private void ensureHousingFund(String ruleCode, String employer, String personal, String baseMin, String baseMax, String note) {
        List<Long> ids = jdbc.query(
                "SELECT id FROM pay_social_rule WHERE rule_code = ? AND is_active = 1",
                (rs, row) -> rs.getLong(1), ruleCode);
        if (ids.isEmpty()) {
            return;
        }
        Long ruleId = ids.get(0);
        Integer exists = jdbc.queryForObject("""
                SELECT COUNT(1) FROM pay_social_rule_item
                WHERE rule_id = ? AND item_code = 'housing' AND is_active = 1
                """, Integer.class, ruleId);
        if (exists == null || exists == 0) {
            jdbc.update("""
                    INSERT INTO pay_social_rule_item
                      (rule_id, item_code, item_name, employer_rate, personal_rate, base_min, base_max, sort_order, is_active)
                    VALUES (?, 'housing', '住房公积金', ?, ?, ?, ?, 6, 1)
                    """, ruleId, new java.math.BigDecimal(employer), new java.math.BigDecimal(personal),
                    new java.math.BigDecimal(baseMin), new java.math.BigDecimal(baseMax));
        }
        jdbc.update("""
                UPDATE pay_social_rule
                SET remark = CONCAT(remark, ' ', ?)
                WHERE id = ? AND remark NOT LIKE '%公积金%'
                """, note, ruleId);
    }

    private void seedSocialRule(String code, String region, String hukou, String baseMin, String baseMax, int sort,
                                String remark, Object[][] ruleItems) {
        Integer exists = jdbc.queryForObject(
                "SELECT COUNT(1) FROM pay_social_rule WHERE rule_code = ?", Integer.class, code);
        if (exists != null && exists > 0) {
            return;
        }
        jdbc.update("""
                INSERT INTO pay_social_rule
                  (rule_code, region_name, hukou_type, base_min, base_max, remark, sort_order, create_by, is_active)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'system', 1)
                """, code, region, hukou, new java.math.BigDecimal(baseMin), new java.math.BigDecimal(baseMax), remark, sort);
        Long ruleId = jdbc.queryForObject("SELECT id FROM pay_social_rule WHERE rule_code = ?", Long.class, code);
        for (Object[] item : ruleItems) {
            jdbc.update("""
                    INSERT INTO pay_social_rule_item
                      (rule_id, item_code, item_name, employer_rate, personal_rate, sort_order, is_active)
                    VALUES (?, ?, ?, ?, ?, ?, 1)
                    """, ruleId, item[0], item[1], new java.math.BigDecimal((String) item[2]),
                    new java.math.BigDecimal((String) item[3]), item[4]);
        }
    }

    private static Object[][] items(Object... values) {
        Object[][] rows = new Object[values.length / 5][5];
        for (int i = 0; i < rows.length; i++) {
            System.arraycopy(values, i * 5, rows[i], 0, 5);
        }
        return rows;
    }

    private void seedAnchorCommission() {
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS anc_product_rate (
                  id            BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
                  sort_no       INT           NOT NULL DEFAULT 0      COMMENT '排序',
                  product_name  VARCHAR(200)  NOT NULL                COMMENT '单品标准品名',
                  category      VARCHAR(16)   NOT NULL                COMMENT 'premium/cold/combo/cooked/produce/other/trial',
                  amount        DECIMAL(12,4) NOT NULL DEFAULT 0      COMMENT '提成标准，元',
                  unit          VARCHAR(8)    NOT NULL                COMMENT 'piece每件 kg每公斤',
                  gram_weight   DECIMAL(12,2) NULL                    COMMENT '单件克重，克。空则从规格解析',
                  accrue        TINYINT       NOT NULL DEFAULT 1      COMMENT '1计提 0不计提',
                  status        TINYINT       NOT NULL DEFAULT 0      COMMENT '0正常 1停用',
                  remark        VARCHAR(500)  NOT NULL DEFAULT ''     COMMENT '备注',
                  create_by     VARCHAR(50)   DEFAULT ''              COMMENT '创建者',
                  create_time   DATETIME      DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                  update_by     VARCHAR(50)   DEFAULT ''              COMMENT '更新者',
                  update_time   DATETIME      DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                  is_active     TINYINT       NOT NULL DEFAULT 1      COMMENT '1有效 0删除',
                  PRIMARY KEY (id),
                  KEY idx_anc_product_name (product_name)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='主播单品提成标准'
                """);
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS anc_channel_rule (
                  id              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
                  channel_code    VARCHAR(32)  NOT NULL                COMMENT 'hour/flagship',
                  channel_name    VARCHAR(50)  NOT NULL                COMMENT '渠道名称',
                  week_start      TINYINT      NOT NULL DEFAULT 6      COMMENT '周起始 1周一至7周日',
                  effective_from  DATE         NULL                    COMMENT '生效起',
                  effective_to    DATE         NULL                    COMMENT '生效止，空表示现行',
                  remark          VARCHAR(500) NOT NULL DEFAULT ''     COMMENT '备注',
                  sort_order      INT          NOT NULL DEFAULT 0      COMMENT '排序',
                  status          TINYINT      NOT NULL DEFAULT 0      COMMENT '0正常 1停用',
                  create_by       VARCHAR(50)  DEFAULT ''              COMMENT '创建者',
                  create_time     DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                  update_by       VARCHAR(50)  DEFAULT ''              COMMENT '更新者',
                  update_time     DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                  is_active       TINYINT      NOT NULL DEFAULT 1      COMMENT '1有效 0删除',
                  PRIMARY KEY (id),
                  UNIQUE KEY uk_anc_channel (channel_code)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='主播渠道提成规则'
                """);
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS anc_tier (
                  id               BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
                  channel_id       BIGINT        NOT NULL                COMMENT '渠道',
                  tier_type        VARCHAR(8)    NOT NULL                COMMENT 'gmv/fan',
                  lower_exclusive  DECIMAL(14,2) NOT NULL DEFAULT 0      COMMENT '下限，不含',
                  upper_inclusive  DECIMAL(14,2) NULL                    COMMENT '上限，含，空表示以上',
                  rate             DECIMAL(12,6) NOT NULL DEFAULT 0      COMMENT '业绩为比例，粉丝为元/人',
                  sort_no          INT           NOT NULL DEFAULT 0      COMMENT '排序',
                  is_active        TINYINT       NOT NULL DEFAULT 1      COMMENT '1有效 0删除',
                  PRIMARY KEY (id),
                  KEY idx_anc_tier_channel (channel_id, tier_type)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='主播提成阶梯'
                """);
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS anc_anchor (
                  id               BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
                  anchor_name      VARCHAR(50)  NOT NULL                COMMENT '主播姓名',
                  douyin_id        VARCHAR(32)  NOT NULL DEFAULT ''     COMMENT '预留，订单不靠达人ID归属',
                  douyin_nickname  VARCHAR(80)  NOT NULL DEFAULT ''     COMMENT '达人昵称',
                  channel_code     VARCHAR(32)  NOT NULL DEFAULT ''     COMMENT '不再使用，渠道写在排班',
                  shop_name        VARCHAR(80)  NOT NULL DEFAULT ''     COMMENT '直播店铺',
                  phone            VARCHAR(20)  NOT NULL DEFAULT ''     COMMENT '手机号',
                  status           TINYINT      NOT NULL DEFAULT 0      COMMENT '0正常 1停用',
                  remark           VARCHAR(500) NOT NULL DEFAULT ''     COMMENT '备注',
                  create_by        VARCHAR(50)  DEFAULT ''              COMMENT '创建者',
                  create_time      DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                  update_by        VARCHAR(50)  DEFAULT ''              COMMENT '更新者',
                  update_time      DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                  is_active        TINYINT      NOT NULL DEFAULT 1      COMMENT '1有效 0删除',
                  PRIMARY KEY (id),
                  KEY idx_anc_anchor_douyin (douyin_id)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='主播档案'
                """);
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS anc_sale_line (
                  id                 BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
                  parent_order_no    VARCHAR(40)   NOT NULL                COMMENT '主订单编号',
                  sub_order_no       VARCHAR(40)   NOT NULL                COMMENT '子订单编号',
                  pay_time           DATETIME      NULL                    COMMENT '支付完成时间',
                  product_name       VARCHAR(200)  NOT NULL                COMMENT '选购商品',
                  spec               VARCHAR(200)  NOT NULL DEFAULT ''     COMMENT '商品规格',
                  standard_name      VARCHAR(200)  NOT NULL DEFAULT ''     COMMENT '映射后的标准品名，核算以此为准',
                  category           VARCHAR(16)   NOT NULL DEFAULT ''     COMMENT '商品分类',
                  map_locked         TINYINT       NOT NULL DEFAULT 0      COMMENT '1人工改过标准品名或分类，导入不覆盖',
                  accrue_unit        VARCHAR(8)    NOT NULL DEFAULT ''     COMMENT '核算维度 piece按件 kg按重量',
                  accrue_basis       DECIMAL(14,6) NULL                    COMMENT '核算值，按件为件数，按重量为公斤',
                  accrue_locked      TINYINT       NOT NULL DEFAULT 0      COMMENT '1人工改过核算维度或核算值，导入不覆盖',
                  qty                DECIMAL(12,2) NOT NULL DEFAULT 1      COMMENT '商品数量',
                  unit_price         DECIMAL(12,2) NOT NULL DEFAULT 0      COMMENT '商品单价',
                  payable            DECIMAL(12,2) NOT NULL DEFAULT 0      COMMENT '订单应付金额',
                  freight            DECIMAL(12,2) NOT NULL DEFAULT 0      COMMENT '运费',
                  refund_amount      DECIMAL(12,2) NOT NULL DEFAULT 0      COMMENT '退商品金额',
                  net_amount         DECIMAL(12,2) NOT NULL DEFAULT 0      COMMENT '净销售额',
                  order_status       VARCHAR(32)   NOT NULL DEFAULT ''     COMMENT '订单状态',
                  talent_id          VARCHAR(32)   NOT NULL DEFAULT ''     COMMENT '达人ID',
                  talent_name        VARCHAR(80)   NOT NULL DEFAULT ''     COMMENT '达人昵称',
                  after_sale_status  VARCHAR(64)   NOT NULL DEFAULT ''     COMMENT '售后状态',
                  traffic_type       VARCHAR(32)   NOT NULL DEFAULT '直播' COMMENT '流量体裁',
                  anchor_id          BIGINT        NOT NULL DEFAULT 0      COMMENT '归属主播，0未归属',
                  channel_code       VARCHAR(32)   NOT NULL DEFAULT ''     COMMENT '渠道',
                  shop_name          VARCHAR(80)   NOT NULL DEFAULT ''     COMMENT '店铺',
                  remark             VARCHAR(500)  NOT NULL DEFAULT ''     COMMENT '备注',
                  create_by          VARCHAR(50)   DEFAULT ''              COMMENT '创建者',
                  create_time        DATETIME      DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                  update_by          VARCHAR(50)   DEFAULT ''              COMMENT '更新者',
                  update_time        DATETIME      DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                  is_active          TINYINT       NOT NULL DEFAULT 1      COMMENT '1有效 0删除',
                  PRIMARY KEY (id),
                  KEY idx_anc_sale_sub (sub_order_no),
                  KEY idx_anc_sale_pay (pay_time),
                  KEY idx_anc_sale_anchor (anchor_id)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='主播销售明细'
                """);
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS anc_refund (
                  id                   BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
                  after_sale_no        VARCHAR(40)   NOT NULL DEFAULT ''     COMMENT '售后单号',
                  order_no             VARCHAR(40)   NOT NULL DEFAULT ''     COMMENT '订单号',
                  sub_order_no         VARCHAR(40)   NOT NULL                COMMENT '商品单号，对子订单',
                  product_name         VARCHAR(200)  NOT NULL DEFAULT ''     COMMENT '商品名称',
                  product_id           VARCHAR(40)   NOT NULL DEFAULT ''     COMMENT '商品ID',
                  payable_amount       DECIMAL(12,2) NOT NULL DEFAULT 0      COMMENT '应付金额（元）',
                  freight_amount       DECIMAL(12,2) NOT NULL DEFAULT 0      COMMENT '商品运费（元）',
                  pay_discount         VARCHAR(32)   NOT NULL DEFAULT ''     COMMENT '支付优惠（元）',
                  tax_amount           DECIMAL(12,2) NOT NULL DEFAULT 0      COMMENT '商品税费（元）',
                  ship_status          VARCHAR(32)   NOT NULL DEFAULT ''     COMMENT '商品发货状态',
                  after_sale_type      VARCHAR(32)   NOT NULL DEFAULT ''     COMMENT '售后类型',
                  refund_goods_amount  DECIMAL(12,2) NOT NULL DEFAULT 0      COMMENT '退商品金额（元）',
                  refund_freight_amount DECIMAL(12,2) NOT NULL DEFAULT 0     COMMENT '退运费金额（元）',
                  refund_pay_discount  VARCHAR(32)   NOT NULL DEFAULT ''     COMMENT '退支付优惠（元）',
                  refund_tax_amount    DECIMAL(12,2) NOT NULL DEFAULT 0      COMMENT '退税费金额（元）',
                  after_sale_status    VARCHAR(64)   NOT NULL DEFAULT ''     COMMENT '售后状态',
                  apply_time           DATETIME      NULL                    COMMENT '售后申请时间',
                  refund_method        VARCHAR(32)   NOT NULL DEFAULT ''     COMMENT '退款方式',
                  voucher_uploaded     VARCHAR(16)   NOT NULL DEFAULT ''     COMMENT '是否已上传退款凭证',
                  after_sale_reason    VARCHAR(200)  NOT NULL DEFAULT ''     COMMENT '售后原因',
                  reason_tag           VARCHAR(100)  NOT NULL DEFAULT ''     COMMENT '售后原因标签',
                  return_logistics_no  VARCHAR(64)   NOT NULL DEFAULT ''     COMMENT '退货物流单号',
                  return_exception     VARCHAR(64)   NOT NULL DEFAULT ''     COMMENT '退货异常',
                  return_ship_time     DATETIME      NULL                    COMMENT '退货发货时间',
                  return_logistics_company VARCHAR(64) NOT NULL DEFAULT ''   COMMENT '退货物流公司',
                  auto_deadline        DATETIME      NULL                    COMMENT '自动处理截止时间',
                  agree_time           DATETIME      NULL                    COMMENT '同意售后申请时间',
                  merchant_refund_time DATETIME      NULL                    COMMENT '商家退款时间',
                  arrival_time         DATETIME      NULL                    COMMENT '用户到账时间',
                  close_time           DATETIME      NULL                    COMMENT '售后关闭时间',
                  return_address       VARCHAR(255)  NOT NULL DEFAULT ''     COMMENT '商家退货地址',
                  return_contact       VARCHAR(50)   NOT NULL DEFAULT ''     COMMENT '商家退货联系人姓名',
                  return_phone         VARCHAR(32)   NOT NULL DEFAULT ''     COMMENT '商家退货联系人电话',
                  arbitration_status   VARCHAR(32)   NOT NULL DEFAULT ''     COMMENT '仲裁状态',
                  dispute_party        VARCHAR(64)   NOT NULL DEFAULT ''     COMMENT '纠纷责任方',
                  fast_refund          VARCHAR(8)    NOT NULL DEFAULT ''     COMMENT '是否极速退款',
                  reject_sign_refund   VARCHAR(8)    NOT NULL DEFAULT ''     COMMENT '是否拒签后退款',
                  ship_logistics_no    VARCHAR(64)   NOT NULL DEFAULT ''     COMMENT '发货物流单号',
                  ship_logistics_status VARCHAR(32)  NOT NULL DEFAULT ''     COMMENT '发货物流状态',
                  exchange_logistics_no VARCHAR(64)  NOT NULL DEFAULT ''     COMMENT '换货物流单号',
                  return_logistics_status VARCHAR(32) NOT NULL DEFAULT ''    COMMENT '退货物流状态',
                  finish_time          DATETIME      NULL                    COMMENT '售后完结时间',
                  order_remark         VARCHAR(500)  NOT NULL DEFAULT ''     COMMENT '订单备注',
                  buyer_remark         VARCHAR(500)  NOT NULL DEFAULT ''     COMMENT '用户售后说明',
                  remark               VARCHAR(500)  NOT NULL DEFAULT ''     COMMENT '售后备注',
                  operator_name        VARCHAR(200)  NOT NULL DEFAULT ''     COMMENT '操作人',
                  negotiate_log        VARCHAR(1000) NOT NULL DEFAULT ''     COMMENT '协商记录',
                  exchange_product     VARCHAR(200)  NOT NULL DEFAULT ''     COMMENT '换货商品信息',
                  merchant_code        VARCHAR(40)   NOT NULL DEFAULT ''     COMMENT '商家编码',
                  shop_name            VARCHAR(80)   NOT NULL DEFAULT ''     COMMENT '门店名称',
                  row_tag              VARCHAR(100)  NOT NULL DEFAULT ''     COMMENT '标签',
                  refund_time          DATETIME      NULL                    COMMENT '用户到账时间',
                  create_by            VARCHAR(50)   DEFAULT ''              COMMENT '创建者',
                  create_time          DATETIME      DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                  update_by            VARCHAR(50)   DEFAULT ''              COMMENT '更新者',
                  update_time          DATETIME      DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                  is_active            TINYINT       NOT NULL DEFAULT 1      COMMENT '1有效 0删除',
                  PRIMARY KEY (id),
                  KEY idx_anc_refund_sub (sub_order_no)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='主播售后退款'
                """);
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS anc_schedule (
                  id                   BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
                  anchor_id            BIGINT       NOT NULL                COMMENT '主播',
                  channel_code         VARCHAR(32)  NOT NULL                COMMENT 'hour/flagship',
                  live_start           DATETIME     NOT NULL                COMMENT '开播',
                  live_end             DATETIME     NOT NULL                COMMENT '下播',
                  summary_fan_count    INT          NULL                    COMMENT '新增粉丝汇总',
                  confirmed_fan_count  INT          NULL                    COMMENT '核对人数',
                  remark               VARCHAR(500) NOT NULL DEFAULT ''     COMMENT '备注',
                  create_by            VARCHAR(50)  DEFAULT ''              COMMENT '创建者',
                  create_time          DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                  update_by            VARCHAR(50)  DEFAULT ''              COMMENT '更新者',
                  update_time          DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                  is_active            TINYINT      NOT NULL DEFAULT 1      COMMENT '1有效 0删除',
                  PRIMARY KEY (id),
                  KEY idx_anc_schedule_live (live_start, live_end),
                  KEY idx_anc_schedule_anchor (anchor_id)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='主播直播排班'
                """);
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS anc_fan (
                  id               BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
                  douyin_no        VARCHAR(40)  NOT NULL                COMMENT '粉丝抖音号；来自直播详情时为主播抖音号',
                  nickname         VARCHAR(80)  NOT NULL DEFAULT ''     COMMENT '粉丝昵称；来自直播详情时为直播账号',
                  live_start       DATETIME     NOT NULL                COMMENT '直播开始时间',
                  fan_count        INT          NOT NULL DEFAULT 1      COMMENT '新增人数。粉丝明细为 1，直播详情为当场新增粉丝',
                  live_session_id  BIGINT       NULL                    COMMENT '来源直播详情，空表示手工或粉丝明细',
                  remark           VARCHAR(500) NOT NULL DEFAULT ''     COMMENT '备注',
                  create_by        VARCHAR(50)  DEFAULT ''              COMMENT '创建者',
                  create_time      DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                  update_by        VARCHAR(50)  DEFAULT ''              COMMENT '更新者',
                  update_time      DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                  is_active        TINYINT      NOT NULL DEFAULT 1      COMMENT '1有效 0删除',
                  PRIMARY KEY (id),
                  UNIQUE KEY uk_anc_fan_live_session (live_session_id),
                  KEY idx_anc_fan_live (live_start)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='主播新增粉丝'
                """);
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS anc_live_session (
                  id                 BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
                  account_name       VARCHAR(80)   NOT NULL DEFAULT ''     COMMENT '直播账号昵称',
                  douyin_no          VARCHAR(40)   NOT NULL DEFAULT ''     COMMENT '主播抖音号',
                  live_start         DATETIME      NOT NULL                COMMENT '直播开始时间',
                  live_end           DATETIME      NULL                    COMMENT '直播结束时间',
                  duration_minutes   INT           NULL                    COMMENT '直播时长，分钟',
                  exposure_users     INT           NULL                    COMMENT '直播间曝光人数',
                  exposure_count     INT           NULL                    COMMENT '直播间曝光次数',
                  watch_users        INT           NULL                    COMMENT '直播间观看人数',
                  watch_count        INT           NULL                    COMMENT '直播间观看次数',
                  peak_online        INT           NULL                    COMMENT '最高在线人数',
                  avg_online         INT           NULL                    COMMENT '平均在线人数',
                  avg_watch_minutes  DECIMAL(8,2)  NULL                    COMMENT '人均观看时长，分钟',
                  comment_count      INT           NULL                    COMMENT '评论次数',
                  new_group_count    INT           NULL                    COMMENT '新加直播团人数',
                  new_fan_count      INT           NOT NULL DEFAULT 0      COMMENT '新增粉丝数',
                  schedule_id        BIGINT        NOT NULL DEFAULT 0      COMMENT '关联排班，0未挂上',
                  anchor_id          BIGINT        NOT NULL DEFAULT 0      COMMENT '按开播时间对应的主播',
                  channel_code       VARCHAR(32)   NOT NULL DEFAULT ''     COMMENT '排班渠道',
                  remark             VARCHAR(500)  NOT NULL DEFAULT ''     COMMENT '备注',
                  create_by          VARCHAR(50)   DEFAULT ''              COMMENT '创建者',
                  create_time        DATETIME      DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                  update_by          VARCHAR(50)   DEFAULT ''              COMMENT '更新者',
                  update_time        DATETIME      DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                  is_active          TINYINT       NOT NULL DEFAULT 1      COMMENT '1有效 0删除',
                  PRIMARY KEY (id),
                  KEY idx_anc_live_start (live_start),
                  KEY idx_anc_live_schedule (schedule_id)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='直播详情，新增粉丝按场次统计'
                """);
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS anc_week_bill (
                  id                  BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
                  week_start          DATE          NOT NULL                COMMENT '周起始日',
                  week_end            DATE          NOT NULL                COMMENT '周结束日',
                  channel_code        VARCHAR(32)   NOT NULL                COMMENT '渠道',
                  anchor_id           BIGINT        NOT NULL                COMMENT '主播',
                  order_count         INT           NOT NULL DEFAULT 0      COMMENT '计入订单数',
                  product_commission  DECIMAL(12,2) NOT NULL DEFAULT 0      COMMENT '单品提成',
                  week_net_gmv        DECIMAL(14,2) NOT NULL DEFAULT 0      COMMENT '周净销售额',
                  extra_commission    DECIMAL(12,2) NOT NULL DEFAULT 0      COMMENT '额外提成',
                  fan_raw_count       INT           NOT NULL DEFAULT 0      COMMENT '粉丝明细人数',
                  fan_summary_count   INT           NULL                    COMMENT '粉丝汇总人数',
                  fan_count           INT           NOT NULL DEFAULT 0      COMMENT '计提粉丝人数',
                  fan_mismatch        TINYINT       NOT NULL DEFAULT 0      COMMENT '1汇总与明细不一致',
                  fan_commission      DECIMAL(12,2) NOT NULL DEFAULT 0      COMMENT '粉丝提成',
                  total_amount        DECIMAL(12,2) NOT NULL DEFAULT 0      COMMENT '合计',
                  remark              VARCHAR(500)  NOT NULL DEFAULT ''     COMMENT '说明',
                  create_by           VARCHAR(50)   DEFAULT ''              COMMENT '创建者',
                  create_time         DATETIME      DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                  update_by           VARCHAR(50)   DEFAULT ''              COMMENT '更新者',
                  update_time         DATETIME      DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                  is_active           TINYINT       NOT NULL DEFAULT 1      COMMENT '1有效 0删除',
                  PRIMARY KEY (id),
                  UNIQUE KEY uk_anc_week_bill (week_start, channel_code, anchor_id)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='主播周提成'
                """);
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS anc_week_close (
                  id           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
                  week_start   DATE         NOT NULL                COMMENT '周起始日',
                  week_end     DATE         NOT NULL                COMMENT '周结束日',
                  channel_code VARCHAR(32)  NOT NULL                COMMENT '渠道',
                  pay_status   TINYINT      NOT NULL DEFAULT 0      COMMENT '0已核算 1已发放',
                  paid_by      VARCHAR(50)  NOT NULL DEFAULT ''     COMMENT '发放人',
                  paid_time    DATETIME     NULL                    COMMENT '发放时间',
                  create_by    VARCHAR(50)  DEFAULT ''              COMMENT '创建者',
                  create_time  DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                  update_by    VARCHAR(50)  DEFAULT ''              COMMENT '更新者',
                  update_time  DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                  is_active    TINYINT      NOT NULL DEFAULT 1      COMMENT '1有效 0删除',
                  PRIMARY KEY (id),
                  UNIQUE KEY uk_anc_week_close (week_start, channel_code)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='主播周提成发放'
                """);
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS anc_week_line (
                  id                  BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
                  week_start          DATE          NOT NULL                COMMENT '周起始日',
                  channel_code        VARCHAR(32)   NOT NULL                COMMENT '渠道',
                  anchor_id           BIGINT        NOT NULL                COMMENT '归属主播',
                  sub_order_no        VARCHAR(40)   NOT NULL                COMMENT '子订单编号',
                  pay_time            DATETIME      NULL                    COMMENT '支付完成时间',
                  product_name        VARCHAR(200)  NOT NULL DEFAULT ''     COMMENT '选购商品',
                  spec                VARCHAR(200)  NOT NULL DEFAULT ''     COMMENT '规格',
                  standard_name       VARCHAR(200)  NOT NULL DEFAULT ''     COMMENT '标准品名',
                  category            VARCHAR(16)   NOT NULL DEFAULT ''     COMMENT '商品分类',
                  qty                 DECIMAL(12,2) NOT NULL DEFAULT 0      COMMENT '数量',
                  payable             DECIMAL(12,2) NOT NULL DEFAULT 0      COMMENT '应付',
                  freight             DECIMAL(12,2) NOT NULL DEFAULT 0      COMMENT '运费',
                  refund_amount       DECIMAL(12,2) NOT NULL DEFAULT 0      COMMENT '退商品金额',
                  net_amount          DECIMAL(12,2) NOT NULL DEFAULT 0      COMMENT '净销售额',
                  product_commission  DECIMAL(12,2) NOT NULL DEFAULT 0      COMMENT '单品提成',
                  create_time         DATETIME      DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                  PRIMARY KEY (id),
                  UNIQUE KEY uk_anc_week_line (week_start, channel_code, sub_order_no),
                  KEY idx_anc_week_line_anchor (week_start, channel_code, anchor_id)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='已核算的销售明细提成'
                """);
        ensureColumn("anc_product_rate", "gram_weight", """
                ALTER TABLE anc_product_rate
                ADD COLUMN gram_weight DECIMAL(12,2) NULL COMMENT '单件克重，克。空则从规格解析' AFTER unit
                """);
        jdbc.execute("""
                ALTER TABLE anc_product_rate
                MODIFY product_name VARCHAR(200) NOT NULL COMMENT '单品标准品名'
                """);
        ensureRefundColumns();
        restoreStandardProducts();
        ensureProductMap();
        seedProductMaps();
        ensureColumn("anc_sale_line", "standard_name", """
                ALTER TABLE anc_sale_line
                ADD COLUMN standard_name VARCHAR(200) NOT NULL DEFAULT '' COMMENT '映射后的标准品名，核算以此为准' AFTER spec
                """);
        ensureColumn("anc_sale_line", "category", """
                ALTER TABLE anc_sale_line
                ADD COLUMN category VARCHAR(16) NOT NULL DEFAULT '' COMMENT '商品分类' AFTER standard_name
                """);
        ensureColumn("anc_sale_line", "map_locked", """
                ALTER TABLE anc_sale_line
                ADD COLUMN map_locked TINYINT NOT NULL DEFAULT 0 COMMENT '1人工改过标准品名或分类，导入不覆盖' AFTER category
                """);
        ensureColumn("anc_sale_line", "accrue_unit", """
                ALTER TABLE anc_sale_line
                ADD COLUMN accrue_unit VARCHAR(8) NOT NULL DEFAULT '' COMMENT '核算维度 piece按件 kg按重量' AFTER map_locked
                """);
        ensureColumn("anc_sale_line", "accrue_basis", """
                ALTER TABLE anc_sale_line
                ADD COLUMN accrue_basis DECIMAL(14,6) NULL COMMENT '核算值，按件为件数，按重量为公斤' AFTER accrue_unit
                """);
        ensureColumn("anc_sale_line", "accrue_locked", """
                ALTER TABLE anc_sale_line
                ADD COLUMN accrue_locked TINYINT NOT NULL DEFAULT 0 COMMENT '1人工改过核算维度或核算值，导入不覆盖' AFTER accrue_basis
                """);
        fillSaleStandardNames();
        fillSaleAccrue();
        ensureColumn("anc_fan", "fan_count", """
                ALTER TABLE anc_fan
                ADD COLUMN fan_count INT NOT NULL DEFAULT 1 COMMENT '新增人数。粉丝明细为 1，直播详情为当场新增粉丝' AFTER live_start
                """);
        ensureColumn("anc_fan", "live_session_id", """
                ALTER TABLE anc_fan
                ADD COLUMN live_session_id BIGINT NULL COMMENT '来源直播详情，空表示手工或粉丝明细' AFTER fan_count
                """);
        ensureIndex("anc_fan", "uk_anc_fan_live_session", """
                ALTER TABLE anc_fan ADD UNIQUE KEY uk_anc_fan_live_session (live_session_id)
                """);
        anchorLiveService.syncLiveFans();
        anchorRosterService.syncSaleAnchors();
        seedAnchorChannel("hour", "抖音小时达", 6, "2026-04-11",
                "原表标题为 2026.4.11-2026.5.15。后续周核算仍沿用，截止日留空。周界按周六至周五补齐。",
                1,
                new String[][]{{"0", "6000", "0"}, {"6000", "15000", "0.02"}, {"15000", "", "0.03"}},
                new String[][]{{"0", "40", "0.5"}, {"40", "", "1"}});
        seedAnchorChannel("flagship", "抖音旗舰店", 6, null,
                "原表未写生效日期，按现行周标准。阶梯为累进。周界按周六至周五补齐。",
                2,
                new String[][]{{"0", "4000", "0"}, {"4000", "8000", "0.02"}, {"8000", "15000", "0.025"}, {"15000", "", "0.03"}},
                new String[][]{{"0", "", "1"}});
        jdbc.update("""
                INSERT INTO sys_menu (menu_id, menu_name, parent_id, sort_order, path, component, menu_type, perms, icon, visible, status, remark, is_active)
                VALUES
                (402, '主播周提成', 400, 2, 'exec/week', 'anchor/week/index', 'C', 'payroll:anchor:list', 'AccountBookOutlined', 0, 0, '查看已核算结果', 1),
                (305, '主播提成试算', 400, 3, 'anchor/preview', 'anchor/preview/index', 'C', 'payroll:anchor:list', 'AuditOutlined', 0, 0, '原表口径和补齐后的试算', 1),
                (301, '主播单品标准', 410, 13, 'anchor/rate', 'anchor/rate/index', 'C', 'payroll:anchor:list', 'TagsOutlined', 0, 0, '单品提成标准', 1),
                (302, '单品标准编辑', 301, 1, '', '', 'F', 'payroll:anchor:edit', '#', 0, 0, '', 1),
                (303, '主播渠道阶梯', 410, 14, 'anchor/channel', 'anchor/channel/index', 'C', 'payroll:anchor:list', 'FundOutlined', 0, 0, '小时达与旗舰店的周业绩、粉丝阶梯', 1),
                (304, '渠道阶梯编辑', 303, 1, '', '', 'F', 'payroll:anchor:edit', '#', 0, 0, '', 1),
                (316, '主播周核算', 410, 15, 'anchor/week', 'anchor/week/index', 'C', 'payroll:anchor:list', 'AccountBookOutlined', 0, 0, '一键按周六至周五核算', 1),
                (317, '周核算执行', 316, 1, '', '', 'F', 'payroll:anchor:edit', '#', 0, 0, '', 1),
                (306, '主播管理', 420, 1, 'anchor/host', 'anchor/host/index', 'C', 'payroll:anchor:list', 'TeamOutlined', 0, 0, '主播姓名，渠道在排班', 1),
                (307, '主播编辑', 306, 1, '', '', 'F', 'payroll:anchor:edit', '#', 0, 0, '', 1),
                (308, '销售明细', 420, 2, 'anchor/sale', 'anchor/sale/index', 'C', 'payroll:anchor:list', 'ShoppingCartOutlined', 0, 0, '抖店直播子订单', 1),
                (309, '销售明细编辑', 308, 1, '', '', 'F', 'payroll:anchor:edit', '#', 0, 0, '', 1),
                (310, '售后退款', 420, 3, 'anchor/refund', 'anchor/refund/index', 'C', 'payroll:anchor:list', 'MoneyCollectOutlined', 0, 0, '同意退款才进入净销售额', 1),
                (311, '售后退款编辑', 310, 1, '', '', 'F', 'payroll:anchor:edit', '#', 0, 0, '', 1),
                (312, '直播排班', 420, 4, 'anchor/schedule', 'anchor/schedule/index', 'C', 'payroll:anchor:list', 'ScheduleOutlined', 0, 0, '开播下播，空达人ID按时间归属', 1),
                (313, '直播排班编辑', 312, 1, '', '', 'F', 'payroll:anchor:edit', '#', 0, 0, '', 1),
                (314, '新增粉丝', 420, 5, 'anchor/fan', 'anchor/fan/index', 'C', 'payroll:anchor:list', 'UserAddOutlined', 0, 0, '剔除 49136593613', 1),
                (315, '新增粉丝编辑', 314, 1, '', '', 'F', 'payroll:anchor:edit', '#', 0, 0, '', 1),
                (318, '直播详情', 420, 6, 'anchor/live', 'anchor/live/index', 'C', 'payroll:anchor:list', 'VideoCameraOutlined', 0, 0, '每场直播的原始明细，按开播时间挂排班', 1),
                (319, '直播详情删除', 318, 1, '', '', 'F', 'payroll:anchor:edit', '#', 0, 0, '', 1),
                (320, '商品映射', 410, 16, 'anchor/map', 'anchor/map/index', 'C', 'payroll:anchor:list', 'ApartmentOutlined', 0, 0, '选购商品归到单品标准', 1),
                (321, '商品映射编辑', 320, 1, '', '', 'F', 'payroll:anchor:edit', '#', 0, 0, '', 1)
                ON DUPLICATE KEY UPDATE
                  component = VALUES(component),
                  menu_type = VALUES(menu_type),
                  perms = VALUES(perms),
                  is_active = 1
                """);
        jdbc.update("""
                INSERT IGNORE INTO sys_role_menu (role_id, menu_id, is_active)
                SELECT 1, menu_id, 1 FROM sys_menu WHERE menu_id BETWEEN 301 AND 321 OR menu_id = 402
                """);
        jdbc.update("""
                UPDATE sys_role_menu SET is_active = 1
                WHERE role_id = 1 AND (menu_id BETWEEN 301 AND 321 OR menu_id = 402)
                """);
        jdbc.update("UPDATE sys_menu SET is_active = 0 WHERE menu_id IN (200, 300)");
        jdbc.update("UPDATE sys_menu SET remark = '单品提成标准' WHERE menu_id = 301");
        jdbc.update("UPDATE sys_menu SET remark = '主播姓名，渠道在排班' WHERE menu_id = 306");
        jdbc.update("""
                UPDATE sys_menu
                SET path = 'payroll/wage', component = 'payroll/wage/index', perms = 'payroll:employee:list'
                WHERE menu_id = 401
                """);
        seedWorkRoles();
        log.info("主播提成标准、渠道阶梯与菜单已同步");
    }

    /** 高管、财务助理、运营助理各看自己的菜单。重启会把这三套授权补回。 */
    private void seedWorkRoles() {
        insertRoleIfAbsent("高管", "exec", 3, "看工资明细、主播周提成和提成口径");
        insertRoleIfAbsent("财务助理", "finance_assistant", 4, "维护算薪资料、提成标准，并执行周核算");
        insertRoleIfAbsent("运营助理", "ops_assistant", 5, "维护主播档案、订单、退款、排班和粉丝");
        grantRoleMenus("exec", "400,401,402,305");
        grantRoleMenus("finance_assistant",
                "410,201,202,207,208,209,210,219,220,203,204,205,206,211,212,221,222,213,214,215,216,223,224,217,218,301,302,303,304,316,317,318,320,321");
        grantRoleMenus("ops_assistant", "420,306,307,308,309,310,311,312,313,314,315,318,319,320,321");
    }

    private void insertRoleIfAbsent(String roleName, String roleKey, int sortOrder, String remark) {
        jdbc.update("""
                INSERT INTO sys_role (role_name, role_key, sort_order, status, remark, create_by, is_active)
                SELECT ?, ?, ?, 0, ?, 'system', 1
                WHERE NOT EXISTS (SELECT 1 FROM sys_role WHERE role_key = ?)
                """, roleName, roleKey, sortOrder, remark, roleKey);
    }

    private void grantRoleMenus(String roleKey, String menuIds) {
        jdbc.update("""
                INSERT IGNORE INTO sys_role_menu (role_id, menu_id, is_active)
                SELECT r.role_id, m.menu_id, 1
                FROM sys_role r
                JOIN sys_menu m ON FIND_IN_SET(m.menu_id, ?)
                WHERE r.role_key = ?
                """, menuIds, roleKey);
        jdbc.update("""
                UPDATE sys_role_menu rm
                JOIN sys_role r ON r.role_id = rm.role_id
                SET rm.is_active = 1
                WHERE r.role_key = ? AND FIND_IN_SET(rm.menu_id, ?)
                """, roleKey, menuIds);
    }

    private void seedAnchorChannel(String code, String name, int weekStart, String from, String remark, int sort,
                                   String[][] gmvTiers, String[][] fanTiers) {
        Integer exists = jdbc.queryForObject(
                "SELECT COUNT(1) FROM anc_channel_rule WHERE channel_code = ?", Integer.class, code);
        if (exists != null && exists > 0) {
            return;
        }
        jdbc.update("""
                INSERT INTO anc_channel_rule
                  (channel_code, channel_name, week_start, effective_from, remark, sort_order, status, create_by, is_active)
                VALUES (?, ?, ?, ?, ?, ?, 0, 'system', 1)
                """, code, name, weekStart, from == null ? null : java.sql.Date.valueOf(from), remark, sort);
        Long channelId = jdbc.queryForObject(
                "SELECT id FROM anc_channel_rule WHERE channel_code = ?", Long.class, code);
        insertAnchorTiers(channelId, "gmv", gmvTiers);
        insertAnchorTiers(channelId, "fan", fanTiers);
    }

    private void insertAnchorTiers(Long channelId, String type, String[][] tiers) {
        int seq = 1;
        for (String[] tier : tiers) {
            jdbc.update("""
                    INSERT INTO anc_tier (channel_id, tier_type, lower_exclusive, upper_inclusive, rate, sort_no, is_active)
                    VALUES (?, ?, ?, ?, ?, ?, 1)
                    """, channelId, type, new java.math.BigDecimal(tier[0]),
                    tier[1].isEmpty() ? null : new java.math.BigDecimal(tier[1]),
                    new java.math.BigDecimal(tier[2]), seq++);
        }
    }

    /** 单品标准按原表恢复。已经在用的行不改金额；被停用的系统行重新启用。 */
    private void restoreStandardProducts() {
        for (Object[] item : STANDARD_PRODUCTS) {
            String name = (String) item[1];
            Integer active = jdbc.queryForObject(
                    "SELECT COUNT(1) FROM anc_product_rate WHERE product_name = ? AND is_active = 1",
                    Integer.class, name);
            if (active != null && active > 0) {
                continue;
            }
            int revived = jdbc.update("""
                    UPDATE anc_product_rate
                    SET is_active = 1, status = 0, sort_no = ?, category = ?, amount = ?, unit = ?, accrue = ?,
                        remark = ?
                    WHERE product_name = ? AND is_active = 0 AND create_by = 'system'
                      AND (update_by IS NULL OR update_by = '' OR update_by = 'system')
                    """, item[0], item[2], new java.math.BigDecimal((String) item[3]), item[4], item[5], item[6], name);
            if (revived > 0) {
                continue;
            }
            Integer any = jdbc.queryForObject(
                    "SELECT COUNT(1) FROM anc_product_rate WHERE product_name = ?", Integer.class, name);
            if (any != null && any > 0) {
                continue;
            }
            jdbc.update("""
                    INSERT INTO anc_product_rate
                      (sort_no, product_name, category, amount, unit, accrue, status, remark, create_by, is_active)
                    VALUES (?, ?, ?, ?, ?, ?, 0, ?, 'system', 1)
                    """, item[0], name, item[2], new java.math.BigDecimal((String) item[3]), item[4], item[5], item[6]);
        }
    }

    private void ensureRefundColumns() {
        ensureColumn("anc_refund", "order_no",
                "ALTER TABLE anc_refund ADD COLUMN order_no VARCHAR(40) NOT NULL DEFAULT '' COMMENT '订单号' AFTER after_sale_no");
        ensureColumn("anc_refund", "product_id",
                "ALTER TABLE anc_refund ADD COLUMN product_id VARCHAR(40) NOT NULL DEFAULT '' COMMENT '商品ID' AFTER product_name");
        ensureColumn("anc_refund", "payable_amount",
                "ALTER TABLE anc_refund ADD COLUMN payable_amount DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '应付金额（元）' AFTER product_id");
        ensureColumn("anc_refund", "freight_amount",
                "ALTER TABLE anc_refund ADD COLUMN freight_amount DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '商品运费（元）' AFTER payable_amount");
        ensureColumn("anc_refund", "ship_status",
                "ALTER TABLE anc_refund ADD COLUMN ship_status VARCHAR(32) NOT NULL DEFAULT '' COMMENT '商品发货状态' AFTER freight_amount");
        ensureColumn("anc_refund", "after_sale_type",
                "ALTER TABLE anc_refund ADD COLUMN after_sale_type VARCHAR(32) NOT NULL DEFAULT '' COMMENT '售后类型' AFTER ship_status");
        ensureColumn("anc_refund", "refund_freight_amount",
                "ALTER TABLE anc_refund ADD COLUMN refund_freight_amount DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '退运费金额（元）' AFTER refund_goods_amount");
        ensureColumn("anc_refund", "apply_time",
                "ALTER TABLE anc_refund ADD COLUMN apply_time DATETIME NULL COMMENT '售后申请时间' AFTER after_sale_status");
        ensureColumn("anc_refund", "refund_method",
                "ALTER TABLE anc_refund ADD COLUMN refund_method VARCHAR(32) NOT NULL DEFAULT '' COMMENT '退款方式' AFTER apply_time");
        ensureColumn("anc_refund", "after_sale_reason",
                "ALTER TABLE anc_refund ADD COLUMN after_sale_reason VARCHAR(200) NOT NULL DEFAULT '' COMMENT '售后原因' AFTER refund_method");
        ensureColumn("anc_refund", "agree_time",
                "ALTER TABLE anc_refund ADD COLUMN agree_time DATETIME NULL COMMENT '同意售后申请时间' AFTER after_sale_reason");
        ensureColumn("anc_refund", "merchant_refund_time",
                "ALTER TABLE anc_refund ADD COLUMN merchant_refund_time DATETIME NULL COMMENT '商家退款时间' AFTER agree_time");
        ensureColumn("anc_refund", "arrival_time",
                "ALTER TABLE anc_refund ADD COLUMN arrival_time DATETIME NULL COMMENT '用户到账时间' AFTER merchant_refund_time");
        ensureColumn("anc_refund", "finish_time",
                "ALTER TABLE anc_refund ADD COLUMN finish_time DATETIME NULL COMMENT '售后完结时间' AFTER arrival_time");
        ensureColumn("anc_refund", "merchant_code",
                "ALTER TABLE anc_refund ADD COLUMN merchant_code VARCHAR(40) NOT NULL DEFAULT '' COMMENT '商家编码' AFTER finish_time");
        ensureColumn("anc_refund", "shop_name",
                "ALTER TABLE anc_refund ADD COLUMN shop_name VARCHAR(80) NOT NULL DEFAULT '' COMMENT '门店名称' AFTER merchant_code");
        ensureRefundExportColumns();
    }

    /** 抖店售后单导出里原来没落库的列。已有值不改，只补列。 */
    private void ensureRefundExportColumns() {
        ensureColumn("anc_refund", "pay_discount",
                "ALTER TABLE anc_refund ADD COLUMN pay_discount VARCHAR(32) NOT NULL DEFAULT '' COMMENT '支付优惠（元）' AFTER freight_amount");
        ensureColumn("anc_refund", "tax_amount",
                "ALTER TABLE anc_refund ADD COLUMN tax_amount DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '商品税费（元）' AFTER pay_discount");
        ensureColumn("anc_refund", "refund_pay_discount",
                "ALTER TABLE anc_refund ADD COLUMN refund_pay_discount VARCHAR(32) NOT NULL DEFAULT '' COMMENT '退支付优惠（元）' AFTER refund_freight_amount");
        ensureColumn("anc_refund", "refund_tax_amount",
                "ALTER TABLE anc_refund ADD COLUMN refund_tax_amount DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '退税费金额（元）' AFTER refund_pay_discount");
        ensureColumn("anc_refund", "voucher_uploaded",
                "ALTER TABLE anc_refund ADD COLUMN voucher_uploaded VARCHAR(16) NOT NULL DEFAULT '' COMMENT '是否已上传退款凭证' AFTER refund_method");
        ensureColumn("anc_refund", "reason_tag",
                "ALTER TABLE anc_refund ADD COLUMN reason_tag VARCHAR(100) NOT NULL DEFAULT '' COMMENT '售后原因标签' AFTER after_sale_reason");
        ensureColumn("anc_refund", "return_logistics_no",
                "ALTER TABLE anc_refund ADD COLUMN return_logistics_no VARCHAR(64) NOT NULL DEFAULT '' COMMENT '退货物流单号' AFTER reason_tag");
        ensureColumn("anc_refund", "return_exception",
                "ALTER TABLE anc_refund ADD COLUMN return_exception VARCHAR(64) NOT NULL DEFAULT '' COMMENT '退货异常' AFTER return_logistics_no");
        ensureColumn("anc_refund", "return_ship_time",
                "ALTER TABLE anc_refund ADD COLUMN return_ship_time DATETIME NULL COMMENT '退货发货时间' AFTER return_exception");
        ensureColumn("anc_refund", "return_logistics_company",
                "ALTER TABLE anc_refund ADD COLUMN return_logistics_company VARCHAR(64) NOT NULL DEFAULT '' COMMENT '退货物流公司' AFTER return_ship_time");
        ensureColumn("anc_refund", "auto_deadline",
                "ALTER TABLE anc_refund ADD COLUMN auto_deadline DATETIME NULL COMMENT '自动处理截止时间' AFTER return_logistics_company");
        ensureColumn("anc_refund", "close_time",
                "ALTER TABLE anc_refund ADD COLUMN close_time DATETIME NULL COMMENT '售后关闭时间' AFTER arrival_time");
        ensureColumn("anc_refund", "return_address",
                "ALTER TABLE anc_refund ADD COLUMN return_address VARCHAR(255) NOT NULL DEFAULT '' COMMENT '商家退货地址' AFTER close_time");
        ensureColumn("anc_refund", "return_contact",
                "ALTER TABLE anc_refund ADD COLUMN return_contact VARCHAR(50) NOT NULL DEFAULT '' COMMENT '商家退货联系人姓名' AFTER return_address");
        ensureColumn("anc_refund", "return_phone",
                "ALTER TABLE anc_refund ADD COLUMN return_phone VARCHAR(32) NOT NULL DEFAULT '' COMMENT '商家退货联系人电话' AFTER return_contact");
        ensureColumn("anc_refund", "arbitration_status",
                "ALTER TABLE anc_refund ADD COLUMN arbitration_status VARCHAR(32) NOT NULL DEFAULT '' COMMENT '仲裁状态' AFTER return_phone");
        ensureColumn("anc_refund", "dispute_party",
                "ALTER TABLE anc_refund ADD COLUMN dispute_party VARCHAR(64) NOT NULL DEFAULT '' COMMENT '纠纷责任方' AFTER arbitration_status");
        ensureColumn("anc_refund", "fast_refund",
                "ALTER TABLE anc_refund ADD COLUMN fast_refund VARCHAR(8) NOT NULL DEFAULT '' COMMENT '是否极速退款' AFTER dispute_party");
        ensureColumn("anc_refund", "reject_sign_refund",
                "ALTER TABLE anc_refund ADD COLUMN reject_sign_refund VARCHAR(8) NOT NULL DEFAULT '' COMMENT '是否拒签后退款' AFTER fast_refund");
        ensureColumn("anc_refund", "ship_logistics_no",
                "ALTER TABLE anc_refund ADD COLUMN ship_logistics_no VARCHAR(64) NOT NULL DEFAULT '' COMMENT '发货物流单号' AFTER reject_sign_refund");
        ensureColumn("anc_refund", "ship_logistics_status",
                "ALTER TABLE anc_refund ADD COLUMN ship_logistics_status VARCHAR(32) NOT NULL DEFAULT '' COMMENT '发货物流状态' AFTER ship_logistics_no");
        ensureColumn("anc_refund", "exchange_logistics_no",
                "ALTER TABLE anc_refund ADD COLUMN exchange_logistics_no VARCHAR(64) NOT NULL DEFAULT '' COMMENT '换货物流单号' AFTER ship_logistics_status");
        ensureColumn("anc_refund", "return_logistics_status",
                "ALTER TABLE anc_refund ADD COLUMN return_logistics_status VARCHAR(32) NOT NULL DEFAULT '' COMMENT '退货物流状态' AFTER exchange_logistics_no");
        ensureColumn("anc_refund", "order_remark",
                "ALTER TABLE anc_refund ADD COLUMN order_remark VARCHAR(500) NOT NULL DEFAULT '' COMMENT '订单备注' AFTER finish_time");
        ensureColumn("anc_refund", "buyer_remark",
                "ALTER TABLE anc_refund ADD COLUMN buyer_remark VARCHAR(500) NOT NULL DEFAULT '' COMMENT '用户售后说明' AFTER order_remark");
        ensureColumn("anc_refund", "operator_name",
                "ALTER TABLE anc_refund ADD COLUMN operator_name VARCHAR(200) NOT NULL DEFAULT '' COMMENT '操作人' AFTER remark");
        ensureColumn("anc_refund", "negotiate_log",
                "ALTER TABLE anc_refund ADD COLUMN negotiate_log VARCHAR(1000) NOT NULL DEFAULT '' COMMENT '协商记录' AFTER operator_name");
        ensureColumn("anc_refund", "exchange_product",
                "ALTER TABLE anc_refund ADD COLUMN exchange_product VARCHAR(200) NOT NULL DEFAULT '' COMMENT '换货商品信息' AFTER negotiate_log");
        ensureColumn("anc_refund", "row_tag",
                "ALTER TABLE anc_refund ADD COLUMN row_tag VARCHAR(100) NOT NULL DEFAULT '' COMMENT '标签' AFTER shop_name");
    }

    private static final Object[][] STANDARD_PRODUCTS = {
            {1, "金羯羊全羊", "premium", "80", "piece", 1, ""},
            {2, "金羯羊精选", "premium", "80", "piece", 1, ""},
            {3, "追风羯羊全羊", "premium", "50", "piece", 1, ""},
            {4, "冰碴驹俐全羊", "premium", "15", "piece", 1, ""},
            {5, "冰碴驹俐精选", "premium", "10", "piece", 1, ""},
            {6, "冰碴驹俐精品", "premium", "2", "piece", 1, ""},
            {7, "小羯羊全羊", "premium", "10", "piece", 1, ""},
            {8, "小羯羊精选羊排", "premium", "2", "piece", 1, ""},
            {9, "小羯羊精选", "premium", "1", "piece", 1, ""},
            {10, "小羯羊精品腿肉", "premium", "5", "piece", 1, ""},
            {11, "小羯羊精品羊腿", "premium", "2", "piece", 1, ""},
            {12, "南疆-乳羔羊全羊", "premium", "20", "piece", 1, ""},
            {13, "乳羔羊全羊", "premium", "5", "piece", 1, ""},
            {14, "乳羔羊肉品羊排", "premium", "2", "piece", 1, ""},
            {15, "乳羔羊精品", "premium", "1", "piece", 1, ""},
            {16, "草膘牛精选", "premium", "2", "piece", 1, ""},
            {17, "草膘牛精选腿肉", "premium", "1", "piece", 1, ""},
            {18, "草膘牛精品", "premium", "2", "piece", 1, ""},
            {19, "草膘牛精品牛肋排", "premium", "2", "piece", 1, ""},
            {20, "草膘牛精品牛腩", "premium", "2", "piece", 1, ""},
            {21, "草膘牛精品牛腿肉", "premium", "1", "piece", 1, ""},
            {22, "生马肠礼盒", "premium", "2", "piece", 1, ""},
            {23, "2岁土鸡", "premium", "10", "piece", 1, ""},
            {24, "北疆羊肉", "cold", "0.3", "kg", 1, "原表与冷鲜羊肉写在同一格"},
            {25, "冷鲜羊肉", "cold", "0.3", "kg", 1, "原表与北疆羊肉写在同一格，按更长品名优先"},
            {26, "南疆牧场冷鲜羊肉", "cold", "2", "kg", 1, ""},
            {27, "胡杨鸽", "premium", "1", "piece", 1, ""},
            {28, "羊鲜鲜", "premium", "0.5", "piece", 1, ""},
            {29, "冰碴驹俐尝鲜款", "premium", "2", "piece", 1, ""},
            {30, "南疆羊肉", "cold", "2", "kg", 1, "映射表品名，2元/公斤"},
            {31, "乳羔羊精品羊排", "premium", "2", "piece", 1, "标题写乳羔羊羊排时也用这条"},
            {32, "6月龄土鸡", "premium", "0", "piece", 0, "映射表只有已退款行，补上单价并把计提打开"},
            {90, "熟食", "cooked", "0", "piece", 0, "原表规定熟食不核算提成"},
            {91, "果蔬", "produce", "0", "piece", 0, ""},
            {92, "蔬菜", "produce", "0", "piece", 0, "补齐：与果蔬同一口径"},
            {93, "水果", "produce", "0", "piece", 0, ""},
            {94, "组合", "combo", "0", "kg", 1, "原表没有组合商品和单价。未命中更长单品时按公斤公式，标准为 0"}
    };

    private void ensureProductMap() {
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS anc_product_map (
                  id              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
                  sort_no         INT          NOT NULL DEFAULT 0      COMMENT '排序，小的先命中',
                  rule_kind       VARCHAR(16)  NOT NULL                COMMENT 'keyword关键字 alias别名 piece品名 meat现切',
                  keyword         VARCHAR(100) NOT NULL DEFAULT ''     COMMENT '选购商品或规格里要出现的词',
                  unless_keyword  VARCHAR(100) NOT NULL DEFAULT ''     COMMENT '出现这个词则跳过本条',
                  standard_name   VARCHAR(200) NOT NULL DEFAULT ''     COMMENT '单品标准品名',
                  category        VARCHAR(16)  NOT NULL DEFAULT ''     COMMENT 'premium/cold/combo/cooked/produce/other',
                  gram_mode       VARCHAR(8)   NOT NULL DEFAULT 'none' COMMENT 'meat肉重 piece按件 none不取克重',
                  status          TINYINT      NOT NULL DEFAULT 0      COMMENT '0正常 1停用',
                  remark          VARCHAR(500) NOT NULL DEFAULT ''     COMMENT '备注',
                  create_by       VARCHAR(50)  DEFAULT ''              COMMENT '创建者',
                  create_time     DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                  update_by       VARCHAR(50)  DEFAULT ''              COMMENT '更新者',
                  update_time     DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                  is_active       TINYINT      NOT NULL DEFAULT 1      COMMENT '1有效 0删除',
                  PRIMARY KEY (id),
                  KEY idx_anc_product_map_sort (sort_no, status)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='选购商品到单品标准的映射'
                """);
    }

    /** 还没记下标准品名的销售明细，按当前映射补一次。已经人工改过的不覆盖。 */
    private void fillSaleStandardNames() {
        List<ProductRule> rules = AnchorCatalog.rules(jdbc);
        List<MapRule> maps = AnchorCatalog.maps(jdbc);
        List<Object[]> rows = jdbc.query("""
                SELECT id, product_name, spec, remark
                FROM anc_sale_line
                WHERE is_active = 1 AND map_locked = 0 AND standard_name = '' AND category = ''
                """, (rs, row) -> new Object[]{rs.getLong("id"), rs.getString("product_name"),
                rs.getString("spec"), rs.getString("remark")});
        int filled = 0;
        for (Object[] row : rows) {
            Hit hit = AnchorProductMaps.resolve((String) row[1], (String) row[2], (String) row[3], maps, rules);
            if (hit.rule() == null) {
                continue;
            }
            String name = hit.rule().keyword() == null ? "" : hit.rule().keyword();
            String category = hit.rule().category() == null ? "" : hit.rule().category();
            if (name.isEmpty() && category.isEmpty()) {
                continue;
            }
            if (name.length() > 200) {
                name = name.substring(0, 200);
            }
            jdbc.update("""
                    UPDATE anc_sale_line
                    SET standard_name = ?, category = ?, update_by = 'system'
                    WHERE id = ? AND map_locked = 0 AND standard_name = '' AND category = ''
                    """, name, category, row[0]);
            filled++;
        }
        if (filled > 0) {
            log.info("销售明细补上标准品名和分类 {} 行", filled);
        }
    }

    /** 还没绑定核算维度的销售明细，按当前标准和规格补一次。已经人工改过的不覆盖。 */
    private void fillSaleAccrue() {
        List<ProductRule> rules = AnchorCatalog.rules(jdbc);
        List<MapRule> maps = AnchorCatalog.maps(jdbc);
        List<Object[]> rows = jdbc.query("""
                SELECT id, product_name, spec, remark, standard_name, category, map_locked, qty
                FROM anc_sale_line
                WHERE is_active = 1 AND accrue_locked = 0 AND accrue_unit = ''
                """, (rs, row) -> new Object[]{
                rs.getLong("id"), rs.getString("product_name"), rs.getString("spec"), rs.getString("remark"),
                rs.getString("standard_name"), rs.getString("category"), rs.getInt("map_locked"),
                rs.getBigDecimal("qty")});
        int filled = 0;
        for (Object[] row : rows) {
            String name = row[4] == null ? "" : (String) row[4];
            String category = row[5] == null ? "" : (String) row[5];
            boolean maintained = ((Number) row[6]).intValue() == 1 || !name.isBlank() || !category.isBlank();
            Hit hit = maintained
                    ? AnchorProductMaps.fromMaintained(name, category, (String) row[1], (String) row[2], rules)
                    : AnchorProductMaps.resolve((String) row[1], (String) row[2], (String) row[3], maps, rules);
            var basis = AnchorCommissionCalculator.accrueBasis(hit.rule(), hit.grams(), (BigDecimal) row[7]);
            if (basis.unit().isEmpty()) {
                continue;
            }
            jdbc.update("""
                    UPDATE anc_sale_line
                    SET accrue_unit = ?, accrue_basis = ?, update_by = 'system'
                    WHERE id = ? AND accrue_locked = 0 AND accrue_unit = ''
                    """, basis.unit(), basis.basis(), row[0]);
            filled++;
        }
        if (filled > 0) {
            log.info("销售明细补上核算维度 {} 行", filled);
        }
    }

    /** 映射表为空时写入规律。已经有人改过的行不覆盖。 */
    private void seedProductMaps() {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(1) FROM anc_product_map WHERE is_active = 1", Integer.class);
        if (count != null && count > 0) {
            return;
        }
        for (AnchorProductMaps.MapRule rule : AnchorProductMaps.defaults()) {
            jdbc.update("""
                    INSERT INTO anc_product_map
                      (sort_no, rule_kind, keyword, unless_keyword, standard_name, category, gram_mode, status, remark, create_by, is_active)
                    VALUES (?, ?, ?, ?, ?, ?, ?, 0, ?, 'system', 1)
                    """, rule.sortNo(), rule.kind(), rule.keyword(), rule.unlessKeyword(), rule.standardName(),
                    rule.category(), rule.gramMode(), rule.remark());
        }
    }

    private void ensureColumn(String table, String column, String ddl) {
        Integer exists = jdbc.queryForObject("""
                SELECT COUNT(1) FROM information_schema.COLUMNS
                WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? AND COLUMN_NAME = ?
                """, Integer.class, table, column);
        if (exists != null && exists > 0) {
            return;
        }
        jdbc.execute(ddl);
    }

    private void ensureIndex(String table, String indexName, String ddl) {
        Integer exists = jdbc.queryForObject("""
                SELECT COUNT(1) FROM information_schema.STATISTICS
                WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? AND INDEX_NAME = ?
                """, Integer.class, table, indexName);
        if (exists != null && exists > 0) {
            return;
        }
        jdbc.execute(ddl);
    }
}
