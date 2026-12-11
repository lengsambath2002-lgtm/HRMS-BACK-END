package com.kosign.bizweb_lms.service.leave;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static com.kosign.bizweb_lms.service.leave.LeaveBalanceCheck.requestable;
import static org.assertj.core.api.Assertions.assertThat;

class LeaveBalanceCheckTest {

    private static final Map<String, Double> NONE = Map.of();

    @Test
    void annualLeaveIsWhatIsAvailable() {
        assertThat(requestable("annual_leave", Map.of("annual_leave", 18.0), NONE, 0)).isEqualTo(18.0);
    }

    @Test
    void requestsWaitingForApprovalHoldTheirDays() {
        // 18 available, 15 already requested and not approved yet: 3 left
        assertThat(requestable("annual_leave", Map.of("annual_leave", 18.0), Map.of("annual_leave", 15.0), 0)).isEqualTo(3.0);
    }

    @Test
    void waitingSpecialLeaveUsesAnnualDaysFirst() {
        Map<String, Double> available = Map.of("annual_leave", 10.0, "special_leave", 6.0);
        // 4 days of special leave waiting come out of annual leave first
        assertThat(requestable("annual_leave", available, Map.of("special_leave", 4.0), 0)).isEqualTo(6.0);
        // special leave can use what is left of annual leave plus its own balance
        assertThat(requestable("special_leave", available, Map.of("special_leave", 4.0), 0)).isEqualTo(12.0);
    }

    @Test
    void specialLeaveStillHasItsOwnBalanceWhenAnnualIsUsedUp() {
        Map<String, Double> available = Map.of("annual_leave", 0.0, "special_leave", 6.0);
        assertThat(requestable("special_leave", available, Map.of("annual_leave", 2.0), 0)).isEqualTo(6.0);
    }

    @Test
    void otherTypesUseTheirOwnBalance() {
        Map<String, Double> available = Map.of("annual_leave", 18.0, "sick_leave", 7.0);
        assertThat(requestable("sick_leave", available, Map.of("sick_leave", 2.0), 0)).isEqualTo(5.0);
    }

    @Test
    void theCompanyMayAllowDaysInAdvance() {
        assertThat(requestable("annual_leave", Map.of("annual_leave", 1.0), NONE, 3)).isEqualTo(4.0);
    }

    @Test
    void dayAmountsInMessages() {
        assertThat(LeaveBalanceCheck.days(2.0)).isEqualTo("2");
        assertThat(LeaveBalanceCheck.days(1.5)).isEqualTo("1.5");
        assertThat(LeaveBalanceCheck.days(0.25)).isEqualTo("0.25");
    }
}
