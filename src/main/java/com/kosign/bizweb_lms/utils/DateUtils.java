package com.kosign.bizweb_lms.utils;

import java.time.Year;

public class DateUtils {
    public static int getCurrentYear() {
        return Year.now().getValue();
    }
}
