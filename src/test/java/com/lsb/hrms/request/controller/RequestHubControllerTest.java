package com.lsb.hrms.request.controller;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RequestHubControllerTest {

    @Test
    void docIdsAreCheckedAndNormalised() {
        assertEquals("leave", RequestHubController.docId(" Leave "));
        assertEquals("overtime", RequestHubController.docId("OVERTIME"));
        assertEquals("forms", RequestHubController.docId("forms"));
        assertEquals("form:12", RequestHubController.docId("form:12"));
        for (Object bad : new Object[]{null, "", "form:", "form:x", "form:-1", "leaves", "../leave"})
            assertThrows(IllegalArgumentException.class, () -> RequestHubController.docId(bad), String.valueOf(bad));
    }

    @Test
    void formsShareOneKindAndNeedAnIdToBeOne() {
        assertEquals("forms", RequestHubController.kindOf("form:3"));
        assertEquals("leave", RequestHubController.kindOf("leave"));
        assertEquals(3L, RequestHubController.formId("form:3"));
        assertThrows(IllegalArgumentException.class, () -> RequestHubController.formId("forms"));
    }

    @Test
    void decisionWords() {
        assertTrue(RequestHubController.approve("APPROVED"));
        assertTrue(RequestHubController.approve("accepted"));
        assertFalse(RequestHubController.approve("REJECTED"));
        assertThrows(IllegalArgumentException.class, () -> RequestHubController.approve("PENDING"));
        assertThrows(IllegalArgumentException.class, () -> RequestHubController.approve(null));
    }
}
