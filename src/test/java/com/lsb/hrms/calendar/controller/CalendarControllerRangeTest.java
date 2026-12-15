package com.lsb.hrms.calendar.controller;

import com.lsb.hrms.calendar.service.CalendarOverviewService;
import com.lsb.hrms.calendar.service.CalendarService;
import com.lsb.hrms.common.exception.GlobalException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class CalendarControllerRangeTest {

    @Mock CalendarService calendar;
    @Mock CalendarOverviewService overview;
    @InjectMocks CalendarController controller;
    MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new GlobalException()).build();
    }

    @Test
    void aRangeOverOneYearIs400() throws Exception {
        mvc.perform(get("/v1/calendar").param("from", "2026-01-01").param("to", "2027-01-02"))
                .andExpect(status().isBadRequest());
        verify(overview, never()).overview(any(), any(), any());
    }

    @Test
    void theSixWeeksOfAMonthGridAreFine() throws Exception {
        mvc.perform(get("/v1/calendar").param("from", "2026-11-30").param("to", "2027-01-10"))
                .andExpect(status().isOk());
    }
}
