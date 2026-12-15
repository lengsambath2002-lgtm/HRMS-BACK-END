package com.lsb.hrms.request.service;

import com.lsb.hrms.common.exception.AuthException;
import com.lsb.hrms.request.model.RequestForm;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FormFieldsTest {

    private static Map<String, Object> f(String key, String label, String type, boolean required, Object... extra) {
        Map<String, Object> m = new LinkedHashMap<>();
        if (key != null) m.put("key", key);
        m.put("label", label);
        m.put("type", type);
        m.put("required", required);
        for (int i = 0; i + 1 < extra.length; i += 2) m.put((String) extra[i], extra[i + 1]);
        return m;
    }

    @Test
    void formFieldsAreCheckedAndGivenKeys() {
        List<Map<String, Object>> out = FormFields.cleanFields(List.of(
                f(null, "Amount", "AMOUNT", true, "currency", "KHR"),
                f("sport", "Sport", "SELECT", true, "options", List.of("Football", " Football ", "Gym", ""))), RequestForm.CUSTOM);
        assertThat(out).hasSize(2);
        assertThat(out.get(0)).containsEntry("key", "f1").containsEntry("currency", "KHR");
        assertThat(out.get(1).get("options")).isEqualTo(List.of("Football", "Gym"));

        assertThatThrownBy(() -> FormFields.cleanFields(List.of(f("a", "A", "SELECT", false)), RequestForm.CUSTOM))
                .isInstanceOf(AuthException.class).hasMessageContaining("choice");
        assertThatThrownBy(() -> FormFields.cleanFields(List.of(f("a", "A", "SCRIPT", false)), RequestForm.CUSTOM))
                .hasMessageContaining("unknown type");
        assertThatThrownBy(() -> FormFields.cleanFields(List.of(f("a", "A", "TEXT", false), f("a", "B", "TEXT", false)), RequestForm.CUSTOM))
                .hasMessageContaining("Two fields");
        assertThatThrownBy(() -> FormFields.cleanFields(List.of(), RequestForm.CUSTOM)).hasMessageContaining("at least one field");
    }

    @Test
    void attendanceCorrectionKeepsItsFixedFieldsFirst() {
        List<Map<String, Object>> out = FormFields.cleanFields(List.of(
                f("reason", "Reason", "TEXTAREA", true),
                f("date", "Day", "TEXT", false)), RequestForm.ATTENDANCE_CORRECTION);
        assertThat(out).extracting(m -> m.get("key")).containsExactly("date", "checkIn", "checkOut", "reason");
        // HR may rename a fixed field but not change its type or make it optional
        assertThat(out.get(0)).containsEntry("label", "Day").containsEntry("type", "DATE").containsEntry("required", true);
    }

    @Test
    void valuesAreCheckedAgainstTheFields() {
        List<Map<String, Object>> fields = FormFields.cleanFields(List.of(
                f("amount", "Amount", "AMOUNT", true),
                f("trip", "Trip", "DATE_RANGE", false),
                f("file", "Receipt", "FILE", false),
                f("ok", "Agree", "YES_NO", false)), RequestForm.CUSTOM);
        LocalDate today = LocalDate.of(2026, 12, 15);

        Map<String, Object> out = FormFields.cleanValues(fields, Map.of(
                "amount", "12.50", "trip", Map.of("from", "2026-12-20", "to", "2026-12-22"),
                "ok", "yes", "unknown", "dropped"), RequestForm.CUSTOM, today);
        assertThat(out).containsEntry("amount", "12.5").containsEntry("ok", true).doesNotContainKey("unknown");

        assertThatThrownBy(() -> FormFields.cleanValues(fields, Map.of(), RequestForm.CUSTOM, today)).hasMessageContaining("Amount: required");
        assertThatThrownBy(() -> FormFields.cleanValues(fields, Map.of("amount", "-1"), RequestForm.CUSTOM, today)).hasMessageContaining("negative");
        assertThatThrownBy(() -> FormFields.cleanValues(fields, Map.of("amount", "1", "trip", Map.of("from", "2026-12-22", "to", "2026-12-20")),
                RequestForm.CUSTOM, today)).hasMessageContaining("before the first");
        // a file is an uploaded address, never a script link
        assertThatThrownBy(() -> FormFields.cleanValues(fields, Map.of("amount", "1", "file", "javascript:alert(1)"),
                RequestForm.CUSTOM, today)).hasMessageContaining("upload");
    }

    @Test
    void attendanceCorrectionNeedsAPastDayAndATime() {
        List<Map<String, Object>> fields = FormFields.cleanFields(List.of(), RequestForm.ATTENDANCE_CORRECTION);
        LocalDate today = LocalDate.of(2026, 12, 15);
        String k = RequestForm.ATTENDANCE_CORRECTION;

        assertThat(FormFields.cleanValues(fields, Map.of("date", "2026-12-14", "checkIn", "08:00:00"), k, today))
                .containsEntry("checkIn", "08:00");
        assertThatThrownBy(() -> FormFields.cleanValues(fields, Map.of("date", "2026-12-16", "checkIn", "08:00"), k, today))
                .hasMessageContaining("future");
        assertThatThrownBy(() -> FormFields.cleanValues(fields, Map.of("date", "2026-12-14"), k, today))
                .hasMessageContaining("check-in time, the check-out time");
        assertThatThrownBy(() -> FormFields.cleanValues(fields, Map.of("date", "2026-12-14", "checkIn", "18:00", "checkOut", "08:00"), k, today))
                .hasMessageContaining("before the check-out");
        assertThatThrownBy(() -> FormFields.cleanValues(fields, Map.of("date", "2026-09-01", "checkIn", "08:00"), k, today))
                .hasMessageContaining("at most 60 days");
    }
}
