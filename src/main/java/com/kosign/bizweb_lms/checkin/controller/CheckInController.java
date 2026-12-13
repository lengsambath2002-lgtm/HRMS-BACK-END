package com.kosign.bizweb_lms.checkin.controller;

import com.kosign.bizweb_lms.common.response.ApiResponse;
import com.kosign.bizweb_lms.checkin.service.CheckInService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/** Check-in locations, methods and machines (attendance operations), and the punch endpoints. */
@RestController
@RequestMapping("/v1/checkin")
@RequiredArgsConstructor
@Tag(name = "Check-in")
public class CheckInController {

    private final CheckInService checkIn;

    // ---- setup (attendance.policy)

    @GetMapping("/setup")
    @Operation(summary = "Allowed methods, locations and machines")
    public ResponseEntity<ApiResponse<Map<String, Object>>> setup() {
        return ok(checkIn.overview(), "OK");
    }

    @PutMapping("/methods")
    @Operation(summary = "Choose the allowed methods: { methods: [MOBILE, QR, MACHINE] }")
    public ResponseEntity<ApiResponse<Map<String, Object>>> methods(@RequestBody Map<String, Object> body) {
        Object m = body.get("methods");
        List<String> list = m instanceof Collection<?> c ? c.stream().map(String::valueOf).toList() : List.of();
        return ok(checkIn.setMethods(list), "Saved.");
    }

    @PostMapping("/locations")
    public ResponseEntity<ApiResponse<Map<String, Object>>> addLocation(@RequestBody Map<String, Object> body) {
        return ok(checkIn.saveLocation(null, body), "Location added.");
    }

    @PutMapping("/locations/{id}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateLocation(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        return ok(checkIn.saveLocation(id, body), "Location saved.");
    }

    @DeleteMapping("/locations/{id}")
    public ResponseEntity<ApiResponse<Object>> deleteLocation(@PathVariable Long id) {
        checkIn.deleteLocation(id);
        return ok(null, "Location deleted.");
    }

    @GetMapping("/locations/{id}/qr")
    @Operation(summary = "Current QR code for the location's door screen (changes every 30 seconds)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> qr(@PathVariable Long id) {
        return ok(checkIn.qr(id), "OK");
    }

    @PostMapping("/machines")
    @Operation(summary = "Add a machine; the reply carries its key once")
    public ResponseEntity<ApiResponse<Map<String, Object>>> addMachine(@RequestBody Map<String, Object> body) {
        return ok(checkIn.saveMachine(null, body), "Machine added.");
    }

    @PutMapping("/machines/{id}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateMachine(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        return ok(checkIn.saveMachine(id, body), "Machine saved.");
    }

    @PostMapping("/machines/{id}/key")
    @Operation(summary = "Issue a new key; the old one stops working")
    public ResponseEntity<ApiResponse<Map<String, Object>>> rotate(@PathVariable Long id) {
        return ok(checkIn.rotateMachineKey(id), "New key issued.");
    }

    @DeleteMapping("/machines/{id}")
    public ResponseEntity<ApiResponse<Object>> deleteMachine(@PathVariable Long id) {
        checkIn.deleteMachine(id);
        return ok(null, "Machine deleted.");
    }

    // ---- punches

    @GetMapping("/me")
    @Operation(summary = "My check-in screen: methods, locations, today's punches")
    public ResponseEntity<ApiResponse<Map<String, Object>>> me() {
        return ok(checkIn.myStatus(), "OK");
    }

    @PostMapping("/mobile")
    @Operation(summary = "Check in or out from a phone: { lat, lng, accuracy }")
    public ResponseEntity<ApiResponse<Map<String, Object>>> mobile(@RequestBody Map<String, Object> body) {
        return ok(checkIn.punchMobile(d(body.get("lat")), d(body.get("lng")), d(body.get("accuracy")),
                body.get("device") == null ? null : body.get("device").toString()), "Recorded.");
    }

    @PostMapping("/qr")
    @Operation(summary = "Check in or out with the code from a location's QR screen: { token }")
    public ResponseEntity<ApiResponse<Map<String, Object>>> qrPunch(@RequestBody Map<String, Object> body) {
        Object t = body.get("token");
        return ok(checkIn.punchQr(t == null ? null : t.toString()), "Recorded.");
    }

    /** Called by scanning machines, not by people: authenticated by the X-Machine-Key header. */
    @PostMapping("/machine/punch")
    @Operation(summary = "Machine punch: header X-Machine-Key, body { employeeId, time?, type? IN|OUT|AUTO }")
    public ResponseEntity<ApiResponse<Map<String, Object>>> machinePunch(
            @RequestHeader(value = "X-Machine-Key", required = false) String key,
            @RequestBody Map<String, Object> body) {
        return ok(checkIn.punchMachine(key, body), "Recorded.");
    }

    private static Double d(Object o) {
        if (o == null || "".equals(o)) return null;
        if (o instanceof Number n) return n.doubleValue();
        try { return Double.valueOf(o.toString()); } catch (NumberFormatException e) { return null; }
    }

    private static <T> ResponseEntity<ApiResponse<T>> ok(T payload, String msg) {
        return ResponseEntity.ok(new ApiResponse<>(true, HttpStatus.OK.value(), msg, payload, LocalDateTime.now()));
    }
}
