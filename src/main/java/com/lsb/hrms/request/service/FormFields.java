package com.lsb.hrms.request.service;

import com.lsb.hrms.common.exception.AuthException;
import com.lsb.hrms.request.model.RequestForm;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.regex.Pattern;

/**
 * The fields of a request form and the answers to them: checks a form HR designs, and the values an
 * employee sends. Pure functions (no database), so they are easy to test.
 *
 * A field: {key, label, type, required, options (SELECT), currency (AMOUNT: USD | KHR), help}.
 */
public final class FormFields {

    private FormFields() {
    }

    public static final List<String> TYPES = List.of(
            "TEXT", "TEXTAREA", "NUMBER", "AMOUNT", "DATE", "DATE_RANGE", "TIME", "SELECT", "YES_NO", "FILE");
    public static final int MAX_FIELDS = 30;
    /** How far back an attendance correction may go. */
    public static final int CORRECTION_DAYS_BACK = 60;

    private static final Pattern KEY = Pattern.compile("^[A-Za-z][A-Za-z0-9_]{0,39}$");
    private static final Pattern TIME = Pattern.compile("^([01]\\d|2[0-3]):[0-5]\\d$");

    /** The fields an attendance correction always has (HR may add more after them). */
    public static List<Map<String, Object>> correctionFields() {
        List<Map<String, Object>> f = new ArrayList<>();
        f.add(field("date", "Date", "DATE", true));
        f.add(field("checkIn", "Check-in time", "TIME", false));
        f.add(field("checkOut", "Check-out time", "TIME", false));
        return f;
    }

    private static Map<String, Object> field(String key, String label, String type, boolean required) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("key", key);
        m.put("label", label);
        m.put("type", type);
        m.put("required", required);
        return m;
    }

    // ---------------------------------------------------------------- form design (HR)

    /** Checks and tidies a form's fields; an attendance correction keeps its three fixed fields first. */
    public static List<Map<String, Object>> cleanFields(Object raw, String kind) {
        List<Map<String, Object>> out = new ArrayList<>();
        Set<String> keys = new HashSet<>();
        if (RequestForm.ATTENDANCE_CORRECTION.equals(kind)) {
            Map<String, Map<String, Object>> given = new HashMap<>();
            if (raw instanceof List<?> l) for (Object o : l) if (o instanceof Map<?, ?> m && m.get("key") != null) given.put(String.valueOf(m.get("key")), cast(m));
            for (Map<String, Object> fixed : correctionFields()) {
                // HR may rename the label of a fixed field, nothing else
                Map<String, Object> g = given.get(String.valueOf(fixed.get("key")));
                String label = g == null ? null : str(g.get("label"));
                if (label != null && !label.isBlank() && label.length() <= 120) fixed.put("label", label.trim());
                fixed.put("fixed", true);
                out.add(fixed);
                keys.add(String.valueOf(fixed.get("key")));
            }
        }
        if (raw != null && !(raw instanceof List<?>)) throw bad("Fields must be a list.");
        List<?> list = raw == null ? List.of() : (List<?>) raw;
        int n = 0;
        for (Object o : list) {
            if (!(o instanceof Map<?, ?> m0)) throw bad("Each field must be an object.");
            Map<String, Object> m = cast(m0);
            String given = str(m.get("key"));
            if (RequestForm.ATTENDANCE_CORRECTION.equals(kind) && given != null
                    && correctionFields().stream().anyMatch(f -> given.equals(f.get("key")))) continue;
            String key = given;
            n++;
            if (key == null || key.isBlank()) {
                int i = n;
                String k;
                do k = "f" + i++; while (keys.contains(k));
                key = k;
            }
            if (!KEY.matcher(key).matches()) throw bad("Field key \"" + key + "\" may use letters, digits and _ only.");
            if (!keys.add(key)) throw bad("Two fields have the key \"" + key + "\".");
            String label = str(m.get("label"));
            if (label == null || label.isBlank()) throw bad("Every field needs a label.");
            if (label.length() > 120) throw bad("A field label may be at most 120 characters.");
            String type = str(m.get("type"));
            if (type == null || !TYPES.contains(type)) throw bad("Field \"" + label + "\": unknown type.");
            Map<String, Object> f = new LinkedHashMap<>();
            f.put("key", key);
            f.put("label", label.trim());
            f.put("type", type);
            f.put("required", Boolean.TRUE.equals(m.get("required")));
            String help = str(m.get("help"));
            if (help != null && !help.isBlank()) {
                if (help.length() > 300) throw bad("Field \"" + label + "\": the hint may be at most 300 characters.");
                f.put("help", help.trim());
            }
            if ("SELECT".equals(type)) {
                if (!(m.get("options") instanceof List<?> opts) || opts.isEmpty())
                    throw bad("Field \"" + label + "\": add at least one choice.");
                List<String> clean = new ArrayList<>();
                for (Object op : opts) {
                    String s = str(op);
                    if (s == null || s.isBlank()) continue;
                    if (s.length() > 80) throw bad("Field \"" + label + "\": a choice may be at most 80 characters.");
                    if (!clean.contains(s.trim())) clean.add(s.trim());
                }
                if (clean.isEmpty()) throw bad("Field \"" + label + "\": add at least one choice.");
                if (clean.size() > 30) throw bad("Field \"" + label + "\": at most 30 choices.");
                f.put("options", clean);
            }
            if ("AMOUNT".equals(type)) {
                String cur = str(m.get("currency"));
                f.put("currency", "KHR".equals(cur) ? "KHR" : "USD");
            }
            out.add(f);
        }
        if (out.size() > MAX_FIELDS) throw bad("A form may have at most " + MAX_FIELDS + " fields.");
        if (out.isEmpty()) throw bad("Add at least one field.");
        return out;
    }

    // ---------------------------------------------------------------- answers (employee)

    /**
     * Checks the values against the fields; returns only known fields, tidied (unknown keys are dropped).
     * An attendance correction also needs a date in the last {@link #CORRECTION_DAYS_BACK} days (not in the
     * future) and a check-in or check-out time, the check-in before the check-out.
     */
    public static Map<String, Object> cleanValues(List<Map<String, Object>> fields, Map<String, Object> values, String kind, LocalDate today) {
        Map<String, Object> in = values == null ? Map.of() : values;
        Map<String, Object> out = new LinkedHashMap<>();
        for (Map<String, Object> f : fields) {
            String key = String.valueOf(f.get("key"));
            String label = String.valueOf(f.get("label"));
            String type = String.valueOf(f.get("type"));
            Object v = in.get(key);
            if (empty(v)) {
                if (Boolean.TRUE.equals(f.get("required"))) throw bad(label + ": required.");
                continue;
            }
            out.put(key, value(f, type, label, v));
        }
        if (RequestForm.ATTENDANCE_CORRECTION.equals(kind)) {
            LocalDate day = LocalDate.parse(String.valueOf(out.get("date")));
            if (day.isAfter(today)) throw bad("The date cannot be in the future.");
            if (ChronoUnit.DAYS.between(day, today) > CORRECTION_DAYS_BACK)
                throw bad("Corrections can go back at most " + CORRECTION_DAYS_BACK + " days.");
            Object in1 = out.get("checkIn"), out1 = out.get("checkOut");
            if (in1 == null && out1 == null) throw bad("Give the check-in time, the check-out time, or both.");
            if (in1 != null && out1 != null && !LocalTime.parse((String) in1).isBefore(LocalTime.parse((String) out1)))
                throw bad("The check-in time must be before the check-out time.");
        }
        return out;
    }

    private static Object value(Map<String, Object> f, String type, String label, Object v) {
        switch (type) {
            case "TEXT", "TEXTAREA" -> {
                String s = String.valueOf(v).trim();
                int max = "TEXT".equals(type) ? 500 : 4000;
                if (s.length() > max) throw bad(label + ": at most " + max + " characters.");
                return s;
            }
            case "NUMBER", "AMOUNT" -> {
                BigDecimal d;
                try {
                    d = new BigDecimal(String.valueOf(v).trim());
                } catch (NumberFormatException e) {
                    throw bad(label + ": enter a number.");
                }
                if ("AMOUNT".equals(type) && d.signum() < 0) throw bad(label + ": cannot be negative.");
                if (d.abs().compareTo(new BigDecimal("1000000000000")) > 0) throw bad(label + ": too large.");
                if (d.scale() > 2) throw bad(label + ": at most 2 decimals.");
                return d.stripTrailingZeros().toPlainString();
            }
            case "DATE" -> {
                return date(v, label).toString();
            }
            case "DATE_RANGE" -> {
                if (!(v instanceof Map<?, ?> m)) throw bad(label + ": choose the first and last day.");
                LocalDate from = date(m.get("from"), label), to = date(m.get("to"), label);
                if (to.isBefore(from)) throw bad(label + ": the last day is before the first.");
                if (ChronoUnit.DAYS.between(from, to) > 366) throw bad(label + ": at most one year.");
                Map<String, Object> r = new LinkedHashMap<>();
                r.put("from", from.toString());
                r.put("to", to.toString());
                return r;
            }
            case "TIME" -> {
                String s = String.valueOf(v).trim();
                if (s.length() == 8 && s.endsWith(":00")) s = s.substring(0, 5);
                if (!TIME.matcher(s).matches()) throw bad(label + ": enter a time as HH:MM.");
                return s;
            }
            case "SELECT" -> {
                String s = String.valueOf(v).trim();
                Object opts = f.get("options");
                if (!(opts instanceof List<?> l) || !l.contains(s)) throw bad(label + ": choose one of the choices.");
                return s;
            }
            case "YES_NO" -> {
                if (v instanceof Boolean b) return b;
                String s = String.valueOf(v).trim().toLowerCase(Locale.ROOT);
                if (s.equals("true") || s.equals("yes")) return true;
                if (s.equals("false") || s.equals("no")) return false;
                throw bad(label + ": answer yes or no.");
            }
            case "FILE" -> {
                // the address of a file uploaded first (POST /files/upload); never a script link
                String s = String.valueOf(v).trim();
                if (s.length() > 500 || !(s.startsWith("https://") || s.startsWith("http://") || s.startsWith("/")) || s.startsWith("//"))
                    throw bad(label + ": upload the file again.");
                return s;
            }
            default -> throw bad(label + ": unknown type.");
        }
    }

    private static LocalDate date(Object v, String label) {
        try {
            return LocalDate.parse(String.valueOf(v).trim().substring(0, Math.min(10, String.valueOf(v).trim().length())));
        } catch (DateTimeParseException | NullPointerException e) {
            throw bad(label + ": enter a date.");
        }
    }

    private static boolean empty(Object v) {
        if (v == null) return true;
        if (v instanceof String s) return s.isBlank();
        if (v instanceof Map<?, ?> m) return m.isEmpty() || (empty(m.get("from")) && empty(m.get("to")));
        return false;
    }

    static String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> cast(Map<?, ?> m) {
        return (Map<String, Object>) m;
    }

    static AuthException bad(String msg) {
        return new AuthException(HttpStatus.BAD_REQUEST, msg);
    }
}
