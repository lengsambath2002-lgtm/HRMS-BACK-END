package com.kosign.bizweb_lms.common.tenant;

import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/**
 * One-time move of the old shared settings into companies, run at startup and safe to repeat:
 * work hours, work schedules, public holidays, working days per month and contracts each get
 * the company they belong to; companies that shared a row get their own copy.
 * Also seeds the standard leave types when there are none.
 */
@Component
@Order(100)
@RequiredArgsConstructor
public class TenantSettingsBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(TenantSettingsBootstrap.class);

    private final JdbcTemplate jdbc;
    private final CompanySettings companySettings;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        try {
            dropSharedUniqueConstraints();
            seedLeaveTypes();
            List<String> orgs = jdbc.queryForList("SELECT id FROM organization ORDER BY id", String.class);
            if (orgs.isEmpty()) return;
            String fallback = jdbc.queryForList(
                    "SELECT organization_id FROM users WHERE organization_id IS NOT NULL "
                            + "GROUP BY organization_id ORDER BY count(*) DESC, organization_id LIMIT 1", String.class)
                    .stream().findFirst().orElse(orgs.get(0));

            moveWorkSchedules(fallback);
            moveHourSets(fallback);
            giveUsersTheirCompanysHours();
            for (String org : orgs) {
                Integer n = jdbc.queryForObject("SELECT count(*) FROM seting_hours WHERE org_id = ?", Integer.class, org);
                if (n == null || n == 0) companySettings.createDefaultSchedule(org);
            }
            copySharedRowsToEveryCompany(orgs);
            moveContracts(fallback);
        } catch (Exception e) {
            log.error("Moving settings into companies failed: {}", e.getMessage(), e);
        }
    }

    /** Old constraints made a work type / month unique across all companies. */
    private void dropSharedUniqueConstraints() {
        Map<String, String> old = Map.of(
                "work_hour_set", "UNIQUE (work_type)",
                "month_working_days", "UNIQUE (year, month)",
                "public_holidays", "UNIQUE (date)");
        old.forEach((table, def) -> jdbc.queryForList(
                "SELECT conname FROM pg_constraint WHERE contype = 'u' AND conrelid = to_regclass(?) "
                        + "AND pg_get_constraintdef(oid) = ?", String.class, table, def)
                .forEach(name -> {
                    jdbc.execute("ALTER TABLE " + table + " DROP CONSTRAINT IF EXISTS \"" + name + "\"");
                    log.info("Dropped shared unique constraint {} on {}", name, table);
                }));
    }

    private void seedLeaveTypes() {
        Integer n = jdbc.queryForObject("SELECT count(*) FROM leave_type", Integer.class);
        if (n != null && n > 0) return;
        Object[][] types = {
                {"ANNUAL_LEAVE", "Annual Leave", 18.0, "Annual leave"},
                {"SICK_LEAVE", "Sick Leave", 7.0, "Sick leave (Sick 3 days up with a certificate from the hospital)"},
                {"SPECIAL_LEAVE", "Special Leave", 7.0, "Special leave: deduct from AL first (Married, wife gives birth, immediate family passed away)"},
                {"MATERNITY_LEAVE", "Maternity Leave", 0.0, "90 days, given when needed (not a yearly balance)"},
                {"WORK_RELATED_LEAVE", "Work Related Leave", 0.0, "Work related leave"}};
        for (Object[] t : types) {
            jdbc.update("INSERT INTO leave_type (id, name, default_balance_day, description) VALUES (?, ?, ?, ?) "
                    + "ON CONFLICT (id) DO NOTHING", t);
        }
        log.info("Seeded {} standard leave types", types.length);
    }

    /** A schedule without a company goes to the company whose hours use it most. */
    private void moveWorkSchedules(String fallback) {
        for (Long id : jdbc.queryForList("SELECT id FROM work_hour_set WHERE org_id IS NULL", Long.class)) {
            String owner = jdbc.queryForList(
                    "SELECT u.organization_id FROM users u JOIN seting_hours h ON u.default_work_hour_set_id = h.id "
                            + "WHERE h.work_hour_set_id = ? AND u.organization_id IS NOT NULL "
                            + "GROUP BY 1 ORDER BY count(*) DESC LIMIT 1", String.class, id)
                    .stream().findFirst().orElse(fallback);
            jdbc.update("UPDATE work_hour_set SET org_id = ? WHERE id = ?", owner, id);
        }
    }

    /** Work hours without a company go to the company whose employees use them most. */
    private void moveHourSets(String fallback) {
        for (Long id : jdbc.queryForList("SELECT id FROM seting_hours WHERE org_id IS NULL", Long.class)) {
            String owner = jdbc.queryForList(
                    "SELECT organization_id FROM users WHERE default_work_hour_set_id = ? AND organization_id IS NOT NULL "
                            + "GROUP BY 1 ORDER BY count(*) DESC LIMIT 1", String.class, id)
                    .stream().findFirst()
                    .orElseGet(() -> jdbc.queryForList(
                            "SELECT w.org_id FROM seting_hours h JOIN work_hour_set w ON w.id = h.work_hour_set_id WHERE h.id = ?",
                            String.class, id).stream().filter(o -> o != null).findFirst().orElse(fallback));
            jdbc.update("UPDATE seting_hours SET org_id = ? WHERE id = ?", owner, id);
        }
        // Hours must sit in a schedule of their own company.
        jdbc.update("UPDATE seting_hours h SET work_hour_set_id = NULL FROM work_hour_set w "
                + "WHERE w.id = h.work_hour_set_id AND w.org_id <> h.org_id");
    }

    /** Employees using another company's hours get the same hours copied into their own company. */
    private void giveUsersTheirCompanysHours() {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT DISTINCT u.organization_id AS org, h.id AS hid, h.start_work_time AS s, h.end_work_time AS e "
                        + "FROM users u JOIN seting_hours h ON u.default_work_hour_set_id = h.id "
                        + "WHERE u.organization_id IS NOT NULL AND h.org_id <> u.organization_id");
        for (Map<String, Object> r : rows) {
            String org = (String) r.get("org");
            Long target = jdbc.queryForList(
                    "SELECT id FROM seting_hours WHERE org_id = ? AND start_work_time = ? AND end_work_time = ? ORDER BY id LIMIT 1",
                    Long.class, org, r.get("s"), r.get("e")).stream().findFirst().orElse(null);
            if (target == null) {
                var created = companySettings.createDefaultSchedule(org);
                jdbc.update("UPDATE seting_hours SET start_work_time = ?, end_work_time = ? WHERE id = ?",
                        r.get("s"), r.get("e"), created.getId());
                target = created.getId();
            }
            int moved = jdbc.update("UPDATE users SET default_work_hour_set_id = ? "
                    + "WHERE organization_id = ? AND default_work_hour_set_id = ?", target, org, r.get("hid"));
            log.info("Company {}: {} employee(s) moved to its own work hours {}", org, moved, target);
        }
    }

    /** Holidays and working days without a company are copied into every company. */
    private void copySharedRowsToEveryCompany(List<String> orgs) {
        Integer holidays = jdbc.queryForObject("SELECT count(*) FROM public_holidays WHERE org_id IS NULL", Integer.class);
        if (holidays != null && holidays > 0) {
            for (String org : orgs) {
                jdbc.update("INSERT INTO public_holidays (name, day, date, org_id) "
                        + "SELECT name, day, date, ? FROM public_holidays p WHERE p.org_id IS NULL "
                        + "AND NOT EXISTS (SELECT 1 FROM public_holidays q WHERE q.org_id = ? AND q.date = p.date)", org, org);
            }
            jdbc.update("DELETE FROM public_holidays WHERE org_id IS NULL");
            log.info("Copied {} shared public holiday(s) to {} companies", holidays, orgs.size());
        }
        Integer months = jdbc.queryForObject("SELECT count(*) FROM month_working_days WHERE org_id IS NULL", Integer.class);
        if (months != null && months > 0) {
            for (String org : orgs) {
                jdbc.update("INSERT INTO month_working_days (year, month, working_days, org_id) "
                        + "SELECT year, month, working_days, ? FROM month_working_days m WHERE m.org_id IS NULL "
                        + "AND NOT EXISTS (SELECT 1 FROM month_working_days n WHERE n.org_id = ? AND n.year = m.year AND n.month = m.month)",
                        org, org);
            }
            jdbc.update("DELETE FROM month_working_days WHERE org_id IS NULL");
            log.info("Copied {} shared working-day month(s) to {} companies", months, orgs.size());
        }
    }

    /** A contract without a company goes to the company that uses it most; other users get a copy. */
    private void moveContracts(String fallback) {
        for (Long id : jdbc.queryForList("SELECT id FROM contract WHERE org_id IS NULL", Long.class)) {
            List<String> users = jdbc.queryForList(
                    "SELECT organization_id FROM users WHERE contract_id = ? AND organization_id IS NOT NULL "
                            + "GROUP BY 1 ORDER BY count(*) DESC", String.class, id);
            String owner = users.isEmpty() ? fallback : users.get(0);
            jdbc.update("UPDATE contract SET org_id = ? WHERE id = ?", owner, id);
            for (String other : users.subList(Math.min(1, users.size()), users.size())) {
                Long copy = jdbc.queryForObject("INSERT INTO contract (name, start_date, end_date, org_id) "
                        + "SELECT name, start_date, end_date, ? FROM contract WHERE id = ? RETURNING id", Long.class, other, id);
                jdbc.update("UPDATE users SET contract_id = ? WHERE contract_id = ? AND organization_id = ?", copy, id, other);
            }
        }
    }
}
