package com.lsb.hrms.common.util;

import java.time.Year;

public class DateUtils {
    public static int getCurrentYear() {
        return Year.now().getValue();
    }
}
