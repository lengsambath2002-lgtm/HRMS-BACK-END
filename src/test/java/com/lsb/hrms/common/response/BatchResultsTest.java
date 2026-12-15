package com.lsb.hrms.common.response;

import com.lsb.hrms.common.exception.AuthException;
import com.lsb.hrms.common.exception.BadRequestExceptionClass;
import com.lsb.hrms.common.exception.NotFoundExceptionClass;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BatchResultsTest {

    @Test
    void reportsEachItemAndKeepsGoingAfterAFailure() {
        List<Map<String, Object>> out = BatchResults.run(List.of("a", "ghost", "c"), s -> s, s -> {
            if (s.equals("ghost")) throw new AuthException(HttpStatus.NOT_FOUND, "Account not found.");
            return s.equals("c") ? Map.of("userId", "c") : null;
        });

        assertThat(out).hasSize(3);
        assertThat(out.get(0)).containsEntry("id", "a").containsEntry("ok", true).containsEntry("error", null).doesNotContainKey("result");
        assertThat(out.get(1)).containsEntry("id", "ghost").containsEntry("ok", false).containsEntry("error", "Account not found.");
        assertThat(out.get(2)).containsEntry("ok", true).containsEntry("result", Map.of("userId", "c"));
        assertThat(BatchResults.okCount(out)).isEqualTo(2);
    }

    @Test
    void unexpectedErrorsDoNotLeakTheirMessage() {
        List<Map<String, Object>> out = BatchResults.run(List.of("db", "npe"), s -> s, s -> {
            if (s.equals("db")) throw new IllegalStateException("could not execute statement; SQL [insert into users ...]");
            throw new NullPointerException("Cannot invoke \"User.getId()\"");
        });

        assertThat(out.get(0)).containsEntry("ok", false).containsEntry("error", "Failed.");
        assertThat(out.get(1)).containsEntry("ok", false).containsEntry("error", "Failed.");
    }

    @Test
    void businessErrorsKeepTheirMessage() {
        assertThat(BatchResults.message(new IllegalArgumentException("Duplicate."))).isEqualTo("Duplicate.");
        assertThat(BatchResults.message(new AuthException(HttpStatus.CONFLICT, "No longer pending."))).isEqualTo("No longer pending.");
        assertThat(BatchResults.message(new BadRequestExceptionClass("Bad date."))).isEqualTo("Bad date.");
        assertThat(BatchResults.message(new NotFoundExceptionClass("Leave not found."))).isEqualTo("Leave not found.");
        assertThat(BatchResults.message(new ResponseStatusException(HttpStatus.CONFLICT, "Already approved."))).isEqualTo("Already approved.");
        assertThat(BatchResults.message(new ResponseStatusException(HttpStatus.CONFLICT))).isEqualTo("Failed.");
        assertThat(BatchResults.message(new AuthException(HttpStatus.BAD_REQUEST, " "))).isEqualTo("Failed.");
    }

    @Test
    void refusesEmptyAndOversizedBatches() {
        assertThatThrownBy(() -> BatchResults.requireSize(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> BatchResults.requireSize(List.of())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> BatchResults.requireSize(Collections.nCopies(BatchResults.MAX_ITEMS + 1, "x")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void partGivesNullWhenItFails() {
        assertThat(Parts.<String>part("x", () -> { throw new IllegalStateException("boom"); })).isNull();
        assertThat(Parts.part("y", () -> 7)).isEqualTo(7);
    }
}
