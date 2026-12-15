package com.lsb.hrms.common.response;

import com.lsb.hrms.common.exception.AuthException;
import com.lsb.hrms.common.exception.BadRequestExceptionClass;
import com.lsb.hrms.common.exception.ForbiddenException;
import com.lsb.hrms.common.exception.NotFoundExceptionClass;
import com.lsb.hrms.common.exception.RequestIncorrectException;
import org.springframework.web.server.ResponseStatusException;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Runs a batch action item by item and reports each one: {@code {id, ok, error, result}}. One item
 * failing does not stop the others; each item uses the single-item service method, so it runs in its
 * own transaction with the same checks.
 */
@Slf4j
public final class BatchResults {

    /** Most items one batch call may carry. */
    public static final int MAX_ITEMS = 200;

    private BatchResults() {
    }

    @FunctionalInterface
    public interface Action<T> {
        Object apply(T item) throws Exception;
    }

    /** Fails (400) when the list is missing, empty or longer than {@link #MAX_ITEMS}. */
    public static void requireSize(List<?> items) {
        if (items == null || items.isEmpty()) throw new IllegalArgumentException("Send at least one item.");
        if (items.size() > MAX_ITEMS) throw new IllegalArgumentException("Send at most " + MAX_ITEMS + " items at a time.");
    }

    public static <T> List<Map<String, Object>> run(List<T> items, Function<T, String> idOf, Action<T> action) {
        requireSize(items);
        List<Map<String, Object>> out = new ArrayList<>(items.size());
        for (T item : items) {
            Map<String, Object> r = new LinkedHashMap<>();
            String id = item == null ? null : idOf.apply(item);
            r.put("id", id);
            try {
                if (item == null) throw new IllegalArgumentException("Empty item.");
                Object result = action.apply(item);
                r.put("ok", true);
                r.put("error", null);
                if (result != null) r.put("result", result);
            } catch (Exception e) {
                r.put("ok", false);
                r.put("error", message(e));
                log.info("Batch item {} failed: {}", id, e.getClass().getSimpleName());
            }
            out.add(r);
        }
        return out;
    }

    public static long okCount(List<Map<String, Object>> results) {
        return results.stream().filter(r -> Boolean.TRUE.equals(r.get("ok"))).count();
    }

    /**
     * The error shown for a failed item. Only the project's expected (business) exceptions carry a
     * message meant for the caller; anything else may hold internal details (SQL, class names), so it
     * is logged and reported as "Failed.".
     */
    static String message(Exception e) {
        String m = null;
        if (e instanceof ResponseStatusException rse) {
            m = rse.getReason();
        } else if (e instanceof AuthException
                || e instanceof IllegalArgumentException
                || e instanceof BadRequestExceptionClass
                || e instanceof NotFoundExceptionClass
                || e instanceof ForbiddenException
                || e instanceof RequestIncorrectException
                || e instanceof org.apache.coyote.BadRequestException) {
            m = e.getMessage();
        } else {
            log.warn("Batch item failed with an unexpected error", e);
        }
        return m == null || m.isBlank() ? "Failed." : m;
    }
}
