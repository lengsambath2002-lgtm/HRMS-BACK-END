package com.lsb.hrms.common.response;

import lombok.extern.slf4j.Slf4j;

import java.util.concurrent.Callable;

/**
 * Builds merged responses ("one call instead of many"): runs one part and gives null when it fails or
 * the caller may not see it, so the other parts still come back. The failure is logged by name and
 * exception message only (never the request data).
 */
@Slf4j
public final class Parts {

    private Parts() {
    }

    public static <T> T part(String name, Callable<T> f) {
        try {
            return f.call();
        } catch (Exception e) {
            log.warn("Merged endpoint part '{}' left out: {}: {}", name, e.getClass().getSimpleName(), e.getMessage());
            return null;
        }
    }
}
