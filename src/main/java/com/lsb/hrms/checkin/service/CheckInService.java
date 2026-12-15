package com.lsb.hrms.checkin.service;

import com.lsb.hrms.common.exception.AuthException;
import com.lsb.hrms.attendance.model.Attendance;
import com.lsb.hrms.attendance.model.AttendanceScan;
import com.lsb.hrms.org.model.Organization;
import com.lsb.hrms.employee.model.User;
import com.lsb.hrms.checkin.model.AttendanceMachine;
import com.lsb.hrms.checkin.model.WorkLocation;
import com.lsb.hrms.attendance.model.ScanStatus;
import com.lsb.hrms.attendance.repository.AttendanceRepository;
import com.lsb.hrms.org.repository.OrganizationRepository;
import com.lsb.hrms.employee.repository.UserRepository;
import com.lsb.hrms.checkin.repository.AttendanceMachineRepository;
import com.lsb.hrms.checkin.repository.WorkLocationRepository;
import com.lsb.hrms.employee.service.RoleService;
import com.lsb.hrms.common.tenant.CurrentCompany;
import com.lsb.hrms.common.util.GeoUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.*;
import java.util.*;

/**
 * Check-in locations, the methods a company allows (MOBILE, QR, MACHINE), machines, and the punches
 * they produce. Every punch lands in the same attendances / attendance_scans tables as before.
 */
@Service
@RequiredArgsConstructor
public class CheckInService {

    public static final String PERM = "attendance.policy";
    /** ZKTeco terminals listen on 4370. */
    public static final int DEFAULT_MACHINE_PORT = 4370;
    private static final int MACHINE_TEST_TIMEOUT_MS = 3000;
    private static final List<String> WEEK_DAYS = List.of("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN");
    public static final List<String> METHODS = List.of("MOBILE", "QR", "MACHINE");
    private static final String DEFAULT_METHODS = "MOBILE,QR";
    /** A QR code is valid for one 30-second window plus the one before (a slow scan still works). */
    private static final long QR_WINDOW_SECONDS = 30;
    /** Phone GPS is never exact; accept this much of the reported accuracy on top of the radius. */
    private static final double MAX_ACCURACY_ALLOWANCE = 50;
    /** Two punches from the same person closer than this are treated as one. */
    private static final long DUPLICATE_SECONDS = 60;

    private final CurrentCompany currentCompany;
    private final RoleService roleService;
    private final org.springframework.beans.factory.ObjectProvider<com.lsb.hrms.policy.service.CompanyRuleService> rules;
    private final WorkLocationRepository locationRepository;
    private final AttendanceMachineRepository machineRepository;
    private final OrganizationRepository organizationRepository;
    private final AttendanceRepository attendanceRepository;
    private final UserRepository userRepository;
    private final SecureRandom random = new SecureRandom();

    // ------------------------------------------------------------ overview / settings

    @Transactional
    public Map<String, Object> overview() {
        roleService.requirePermission(PERM);
        Organization org = currentCompany.organization();
        migrateLegacyOffice(org);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("methods", methodsOf(org));
        m.put("locations", locationRepository.findByOrgIdOrderByIdAsc(org.getId()).stream().map(this::locationView).toList());
        m.put("machines", machineRepository.findByOrgIdOrderByIdAsc(org.getId()).stream().map(this::machineView).toList());
        m.put("machineSync", syncView(org));
        return m;
    }

    @Transactional
    public Map<String, Object> setMethods(List<String> methods) {
        roleService.requirePermission(PERM);
        if (methods == null) methods = List.of();
        List<String> clean = METHODS.stream().filter(methods::contains).toList();
        if (clean.isEmpty()) throw bad("Keep at least one way to check in.");
        Organization org = currentCompany.organization();
        org.setCheckInMethods(String.join(",", clean));
        organizationRepository.save(org);
        return Map.of("methods", clean);
    }

    // ------------------------------------------------------------ locations

    @Transactional
    public Map<String, Object> saveLocation(Long id, Map<String, Object> body) {
        roleService.requirePermission(PERM);
        String orgId = currentCompany.id();
        WorkLocation loc = id == null ? new WorkLocation()
                : locationRepository.findByIdAndOrgId(id, orgId).orElseThrow(() -> notFound("Location not found."));
        String name = str(body.get("name"));
        if (name == null) throw bad("Give the location a name.");
        if (name.length() > 120) throw bad("The name is too long.");
        Double lat = num(body.get("lat")), lng = num(body.get("lng"));
        if (lat == null || lng == null) throw bad("Set the location on the map or use your current location.");
        try {
            GeoUtils.validateCoordinate(lat, lng);
        } catch (IllegalArgumentException e) {
            throw bad("Those coordinates are not valid.");
        }
        Double radius = num(body.get("radius"));
        if (radius == null || radius < 20 || radius > 5000) throw bad("The range must be between 20 and 5000 meters.");
        String address = str(body.get("address"));
        if (address != null && address.length() > 300) address = address.substring(0, 300);

        loc.setOrgId(orgId);
        loc.setName(name);
        loc.setAddress(address);
        loc.setLat(lat);
        loc.setLng(lng);
        loc.setRadiusMeters((int) Math.round(radius));
        if (body.containsKey("active")) loc.setActive(Boolean.TRUE.equals(body.get("active")));
        if (loc.getQrSecret() == null) loc.setQrSecret(hex(32));
        return locationView(locationRepository.save(loc));
    }

    @Transactional
    public void deleteLocation(Long id) {
        roleService.requirePermission(PERM);
        String orgId = currentCompany.id();
        WorkLocation loc = locationRepository.findByIdAndOrgId(id, orgId).orElseThrow(() -> notFound("Location not found."));
        machineRepository.findByOrgIdOrderByIdAsc(orgId).stream()
                .filter(m -> id.equals(m.getLocationId()))
                .forEach(m -> { m.setLocationId(null); machineRepository.save(m); });
        locationRepository.delete(loc);
    }

    /** A fresh QR payload for the location's door screen. Changing the secret makes old printouts useless. */
    public Map<String, Object> qr(Long id) {
        roleService.requirePermission(PERM);
        WorkLocation loc = locationRepository.findByIdAndOrgId(id, currentCompany.id())
                .orElseThrow(() -> notFound("Location not found."));
        if (!loc.isActive()) throw bad("This location is switched off.");
        long window = Instant.now().getEpochSecond() / QR_WINDOW_SECONDS;
        long next = (window + 1) * QR_WINDOW_SECONDS;
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("token", loc.getId() + "." + window + "." + sign(loc, window));
        m.put("location", loc.getName());
        m.put("expiresInSeconds", next - Instant.now().getEpochSecond());
        return m;
    }

    // ------------------------------------------------------------ machines

    @Transactional
    public Map<String, Object> saveMachine(Long id, Map<String, Object> body) {
        roleService.requirePermission(PERM);
        String orgId = currentCompany.id();
        boolean create = id == null;
        AttendanceMachine m = create ? new AttendanceMachine()
                : machineRepository.findByIdAndOrgId(id, orgId).orElseThrow(() -> notFound("Machine not found."));
        String name = str(body.get("name"));
        if (name == null) throw bad("Give the machine a name.");
        m.setOrgId(orgId);
        m.setName(name.length() > 120 ? name.substring(0, 120) : name);
        String serial = str(body.get("serialNo"));
        m.setSerialNo(serial == null ? null : serial.length() > 120 ? serial.substring(0, 120) : serial);
        Long locationId = body.get("locationId") == null || "".equals(body.get("locationId")) ? null
                : Long.valueOf(String.valueOf(body.get("locationId")));
        if (locationId != null) locationRepository.findByIdAndOrgId(locationId, orgId).orElseThrow(() -> notFound("Location not found."));
        m.setLocationId(locationId);
        if (body.containsKey("address")) m.setAddress(address(str(body.get("address"))));
        if (body.containsKey("port") || create) m.setPort(port(body.get("port")));
        if (body.containsKey("active")) m.setActive(Boolean.TRUE.equals(body.get("active")));
        String key = null;
        if (create) key = issueKey(m);
        Map<String, Object> view = machineView(machineRepository.save(m));
        if (key != null) view.put("key", key);
        return view;
    }

    @Transactional
    public Map<String, Object> rotateMachineKey(Long id) {
        roleService.requirePermission(PERM);
        AttendanceMachine m = machineRepository.findByIdAndOrgId(id, currentCompany.id())
                .orElseThrow(() -> notFound("Machine not found."));
        String key = issueKey(m);
        Map<String, Object> view = machineView(machineRepository.save(m));
        view.put("key", key);
        return view;
    }

    /**
     * Checks that the terminal answers on its address and port (a TCP connection, nothing is read or
     * changed on it). Only office-network addresses, so this cannot be used to probe other hosts.
     * When it answers, its "last seen" time is updated.
     */
    @Transactional
    public Map<String, Object> testMachine(Long id) {
        roleService.requirePermission(PERM);
        AttendanceMachine m = machineRepository.findByIdAndOrgId(id, currentCompany.id())
                .orElseThrow(() -> notFound("Machine not found."));
        if (m.getAddress() == null) throw bad("Enter the machine's address first.");
        int port = m.getPort() == null ? DEFAULT_MACHINE_PORT : m.getPort();
        java.net.InetAddress ip;
        try {
            ip = java.net.InetAddress.getByName(m.getAddress());
        } catch (java.net.UnknownHostException e) {
            throw bad("The address " + m.getAddress() + " was not found.");
        }
        if (!(ip.isSiteLocalAddress() || ip.isLinkLocalAddress())) {
            throw bad("Only office-network addresses (such as 192.168.x.x or 10.x.x.x) can be tested.");
        }
        Map<String, Object> r = new LinkedHashMap<>();
        long start = System.nanoTime();
        try (java.net.Socket s = new java.net.Socket()) {
            s.connect(new java.net.InetSocketAddress(ip, port), MACHINE_TEST_TIMEOUT_MS);
            r.put("reachable", true);
            r.put("ms", (System.nanoTime() - start) / 1_000_000);
            m.setLastSeenAt(LocalDateTime.now());
            machineRepository.save(m);
        } catch (java.io.IOException e) {
            r.put("reachable", false);
            r.put("message", e instanceof java.net.SocketTimeoutException
                    ? "No answer within " + MACHINE_TEST_TIMEOUT_MS / 1000 + " seconds."
                    : "Connection refused or unreachable.");
        }
        r.put("machine", machineView(m));
        return r;
    }

    /** When terminals are read: { mode: AUTO | CUSTOM, times: ["HH:mm"], days: ["MON", ...] }. */
    @Transactional
    public Map<String, Object> setMachineSync(Map<String, Object> body) {
        roleService.requirePermission(PERM);
        Organization org = currentCompany.organization();
        String mode = str(body.get("mode"));
        mode = mode == null ? "AUTO" : mode.toUpperCase(Locale.ROOT);
        if (!mode.equals("AUTO") && !mode.equals("CUSTOM")) throw bad("mode must be AUTO or CUSTOM.");
        TreeSet<String> times = new TreeSet<>();
        if (body.get("times") instanceof Collection<?> c) {
            for (Object o : c) {
                String t = str(o);
                if (t == null || !t.matches("([01]\\d|2[0-3]):[0-5]\\d")) throw bad("Times must look like 08:30.");
                times.add(t);
            }
        }
        if (times.size() > 24) throw bad("Choose at most 24 times.");
        List<String> days = new ArrayList<>();
        if (body.get("days") instanceof Collection<?> c) {
            for (String d : WEEK_DAYS) {
                if (c.stream().anyMatch(o -> d.equalsIgnoreCase(String.valueOf(o)))) days.add(d);
            }
        }
        if (mode.equals("CUSTOM") && times.isEmpty()) throw bad("Choose at least one time.");
        if (mode.equals("CUSTOM") && days.isEmpty()) throw bad("Choose at least one day.");
        org.setMachineSyncMode(mode);
        org.setMachineSyncTimes(times.isEmpty() ? null : String.join(",", times));
        org.setMachineSyncDays(days.isEmpty() ? null : String.join(",", days));
        organizationRepository.save(org);
        return syncView(org);
    }

    @Transactional
    public void deleteMachine(Long id) {
        roleService.requirePermission(PERM);
        machineRepository.delete(machineRepository.findByIdAndOrgId(id, currentCompany.id())
                .orElseThrow(() -> notFound("Machine not found.")));
    }

    // ------------------------------------------------------------ punches

    /** What the signed-in person's check-in screen needs: allowed methods, locations, today's punches. */
    @Transactional(readOnly = true)
    public Map<String, Object> myStatus() {
        User me = currentCompany.user();
        Organization org = me.getOrganization();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("methods", methodsOf(org));
        m.put("locations", locationRepository.findByOrgIdOrderByIdAsc(org.getId()).stream()
                .filter(WorkLocation::isActive)
                .map(l -> {
                    Map<String, Object> v = new LinkedHashMap<>();
                    v.put("id", l.getId());
                    v.put("name", l.getName());
                    v.put("lat", l.getLat());
                    v.put("lng", l.getLng());
                    v.put("radius", l.getRadiusMeters());
                    return v;
                }).toList());
        m.put("today", todayScans(me));
        m.put("next", nextStatus(me).name());
        m.put("checkedOut", checkedOutToday(me));
        return m;
    }

    /** Phone or browser check-in: the person must be inside one of the company's locations. */
    @Transactional
    public Map<String, Object> punchMobile(Double lat, Double lng, Double accuracy) {
        return punchMobile(lat, lng, accuracy, null);
    }

    /** Location check-in from a phone or (device "computer") a desktop browser, recorded as MOBILE or WEB. */
    @Transactional
    public Map<String, Object> punchMobile(Double lat, Double lng, Double accuracy, String device) {
        User me = currentCompany.user();
        Organization org = me.getOrganization();
        requireMethod(org, "MOBILE", "Checking in from your phone is switched off for your company.");
        if (lat == null || lng == null) throw bad("Allow location access so we can see you are at work.");
        try {
            GeoUtils.validateCoordinate(lat, lng);
        } catch (IllegalArgumentException e) {
            throw bad("Your location could not be read.");
        }
        double maxAllowance = rules.getObject().num(org.getId(), "attendance", "gpsAllowanceMeters");
        // A reading less precise than the allowed GPS margin cannot prove the person is inside the range.
        if (accuracy != null && accuracy > maxAllowance) {
            throw bad(String.format("Your location is only accurate to about %s. Check-in needs %s or better: "
                    + "turn on precise location, or use your phone near a window.", distance(accuracy), distance(maxAllowance)));
        }
        double allowance = accuracy == null || accuracy < 0 ? 0 : accuracy;
        WorkLocation best = locationAt(org, lat, lng, allowance);
        return punch(me, "computer".equalsIgnoreCase(device) ? "WEB" : "MOBILE", best.getName());
    }

    /**
     * The active company location the point is inside (radius plus {@code allowance} meters), or a
     * clear error. Also used by the old scan check-in endpoints (AttendanceService), so every check-in
     * uses the company's locations list instead of the old single office on the organization.
     */
    @Transactional
    public WorkLocation locationAt(Organization org, double lat, double lng, double allowance) {
        migrateLegacyOffice(org);
        WorkLocation best = null;
        double bestOver = Double.MAX_VALUE, nearest = Double.MAX_VALUE;
        String nearestName = null;
        for (WorkLocation l : locationRepository.findByOrgIdOrderByIdAsc(org.getId())) {
            if (!l.isActive()) continue;
            double d = GeoUtils.calculateDistanceInMeters(l.getLat(), l.getLng(), lat, lng);
            double over = d - (l.getRadiusMeters() + allowance);
            if (over <= 0 && over < bestOver) { best = l; bestOver = over; }
            if (d < nearest) { nearest = d; nearestName = l.getName(); }
        }
        if (nearestName == null) throw bad("Your company has not set up a check-in location yet.");
        if (best == null) throw bad(String.format("You are %s from %s. Move closer to check in.", distance(nearest), nearestName));
        return best;
    }

    /** QR check-in: the code on the door screen proves the person is standing there. */
    @Transactional
    public Map<String, Object> punchQr(String token) {
        User me = currentCompany.user();
        Organization org = me.getOrganization();
        requireMethod(org, "QR", "Checking in with a QR code is switched off for your company.");
        String[] parts = token == null ? new String[0] : token.trim().split("\\.");
        if (parts.length != 3) throw bad("This QR code is not a check-in code.");
        long id, window;
        try {
            id = Long.parseLong(parts[0]);
            window = Long.parseLong(parts[1]);
        } catch (NumberFormatException e) {
            throw bad("This QR code is not a check-in code.");
        }
        WorkLocation loc = locationRepository.findByIdAndOrgId(id, org.getId())
                .orElseThrow(() -> bad("This QR code belongs to another company."));
        if (!loc.isActive()) throw bad("Check-in at " + loc.getName() + " is switched off.");
        long now = Instant.now().getEpochSecond() / QR_WINDOW_SECONDS;
        if (window != now && window != now - 1) throw bad("This QR code has expired. Scan the screen again.");
        if (!MessageDigest.isEqual(sign(loc, window).getBytes(StandardCharsets.UTF_8), parts[2].getBytes(StandardCharsets.UTF_8)))
            throw bad("This QR code is not a check-in code.");
        return punch(me, "QR", loc.getName());
    }

    /**
     * A scanning machine sends a punch with its own key. The person is found by sign-in ID or employee
     * number in the machine's company. The time may be given (machines upload in batches after being
     * offline) but not in the future and not more than 7 days back.
     */
    @Transactional
    public Map<String, Object> punchMachine(String key, Map<String, Object> body) {
        if (key == null || key.isBlank()) throw new AuthException(HttpStatus.UNAUTHORIZED, "Machine key missing.");
        AttendanceMachine machine = machineRepository.findByKeyHash(sha256(key.trim()))
                .orElseThrow(() -> new AuthException(HttpStatus.UNAUTHORIZED, "Unknown machine key."));
        if (!machine.isActive()) throw new AuthException(HttpStatus.FORBIDDEN, "This machine is switched off.");
        Organization org = organizationRepository.findById(machine.getOrgId())
                .orElseThrow(() -> new AuthException(HttpStatus.FORBIDDEN, "Company not found."));
        requireMethod(org, "MACHINE", "Machine check-in is switched off for this company.");

        String employee = str(body.get("employeeId"));
        if (employee == null) throw bad("employeeId is required.");
        User user = userRepository.findByLoginIdAndOrganization_Id(employee, org.getId())
                .or(() -> userRepository.findByOrganization_Id(org.getId()).stream()
                        .filter(u -> employee.equalsIgnoreCase(u.getInternalId())).findFirst())
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "No employee " + employee + " in this company."));
        if ("N".equals(user.getActiveStatus())) throw bad("Employee " + employee + " is not active.");

        LocalDateTime at = LocalDateTime.now().withNano(0);
        String time = str(body.get("time"));
        if (time != null) {
            try {
                at = LocalDateTime.parse(time.length() > 19 ? time.substring(0, 19) : time).withNano(0);
            } catch (Exception e) {
                throw bad("time must look like 2026-12-10T08:01:30.");
            }
            if (at.isAfter(LocalDateTime.now().plusMinutes(5))) throw bad("time is in the future.");
            if (at.isBefore(LocalDateTime.now().minusDays(7))) throw bad("time is more than 7 days ago.");
        }
        ScanStatus status = parseStatus(str(body.get("type")));
        machine.setLastSeenAt(LocalDateTime.now());
        machine.setPunchCount((machine.getPunchCount() == null ? 0 : machine.getPunchCount()) + 1);
        machineRepository.save(machine);
        Map<String, Object> r = punchAt(user, at, status, "MACHINE", machine.getName());
        r.put("employee", Optional.ofNullable(user.getFullName()).orElse(user.getLoginId()));
        return r;
    }

    // ------------------------------------------------------------ internals

    private Map<String, Object> punch(User user, String source, String ref) {
        return punchAt(user, LocalDateTime.now().withNano(0), null, source, ref);
    }

    private Map<String, Object> punchAt(User user, LocalDateTime at, ScanStatus forced, String source, String ref) {
        LocalDate date = at.toLocalDate();
        LocalTime time = at.toLocalTime();
        Attendance att = attendanceRepository.findByUserAndDate(user, date).orElseGet(() -> {
            Attendance a = new Attendance();
            a.setUser(user);
            a.setDate(date);
            return a;
        });
        var last = att.getScans().isEmpty() ? null : att.getScans().get(att.getScans().size() - 1);
        Map<String, Object> r = new LinkedHashMap<>();
        // The repeat window stops a QR code or a machine counting one scan twice. The app's check-in button
        // needs a press and hold, so a punch from it is always meant: check out right after checking in.
        boolean fromAppButton = "WEB".equals(source) || "MOBILE".equals(source);
        long repeatWindow = fromAppButton ? 0
                : Math.round(rules.getObject().num(user.getOrganization() == null ? null : user.getOrganization().getId(), "attendance", "duplicateSeconds"));
        if (last != null && Math.abs(Duration.between(last.getScanTime(), time).getSeconds()) < repeatWindow) {
            r.put("status", last.getScanStatus().name());
            r.put("time", last.getScanTime().toString());
            r.put("place", ref);
            r.put("duplicate", true);
            // a repeat inside the window is taken as a double tap; tell the app when the next punch counts
            r.put("retryAt", last.getScanTime().plusSeconds(repeatWindow).toString());
            return r;
        }
        // One check-in a day: the first punch checks in, every later one checks out (the last check-out counts).
        // The next day starts with a check-in again.
        ScanStatus status = forced != null ? forced
                : last == null ? ScanStatus.CHECK_IN : ScanStatus.CHECK_OUT;
        att.addScan(time, status, source, ref);
        attendanceRepository.save(att);
        // tell the person straight away when their first check-in counts as late or as a missed check-in
        if (status == ScanStatus.CHECK_IN && last == null) lateness(user, time, r);
        r.put("status", status.name());
        r.put("time", time.toString());
        r.put("place", ref);
        r.put("duplicate", false);
        return r;
    }

    /**
     * Adds punches read from a terminal for one person and day. A punch within the repeat window of any
     * scan already recorded that day is skipped, so reading the same terminal again never adds it twice.
     * Scans stay in time order and the first of the day is the check-in, as for every other punch.
     *
     * @return how many punches were added
     */
    @Transactional
    public int importMachineScans(User user, SortedMap<LocalDate, List<LocalTime>> days, String ref) {
        if (days.isEmpty()) return 0;
        // one query for the whole range instead of one per day
        Map<LocalDate, Attendance> existing = new HashMap<>();
        for (Attendance a : attendanceRepository.findByUserAndDateBetween(user, days.firstKey(), days.lastKey())) {
            existing.putIfAbsent(a.getDate(), a);
        }
        String orgId = user.getOrganization() == null ? null : user.getOrganization().getId();
        long window = Math.max(1, Math.round(rules.getObject().num(orgId, "attendance", "duplicateSeconds")));
        int added = 0;
        for (var day : days.entrySet()) {
            Attendance att = existing.get(day.getKey());
            if (att == null) {
                att = new Attendance();
                att.setUser(user);
                att.setDate(day.getKey());
            }
            int n = addMachineScans(att, day.getValue(), ref, window);
            if (n > 0) attendanceRepository.save(att);
            added += n;
        }
        return added;
    }

    static int addMachineScans(Attendance att, List<LocalTime> times, String ref, long window) {
        List<AttendanceScan> scans = att.getScans();
        int added = 0;
        for (LocalTime raw : times.stream().sorted().toList()) {
            LocalTime t = raw.withNano(0);
            boolean known = scans.stream()
                    .anyMatch(x -> Math.abs(Duration.between(x.getScanTime(), t).getSeconds()) < window);
            if (known) continue;
            int at = 0;
            while (at < scans.size() && !scans.get(at).getScanTime().isAfter(t)) at++;
            if (at == 0 && !scans.isEmpty()) scans.get(0).setScanStatus(ScanStatus.CHECK_OUT); // no longer the first
            scans.add(at, new AttendanceScan(t, at == 0 ? ScanStatus.CHECK_IN : ScanStatus.CHECK_OUT, "MACHINE", ref));
            added++;
        }
        return added;
    }

    /** Same rule as the attendance reports: after the start (plus a flexible window) is late; after 12:00 or the window's end, missed. */
    private void lateness(User user, LocalTime time, Map<String, Object> r) {
        var hs = user.getDefault_work_hour();
        if (hs == null || hs.getStartWorkTime() == null) return;
        try {
            LocalTime start = LocalTime.parse(hs.getStartWorkTime().length() == 5 ? hs.getStartWorkTime() + ":00" : hs.getStartWorkTime());
            if (hs.getFlexMinutes() != null) start = start.plusMinutes(hs.getFlexMinutes());
            LocalTime missedAfter = start.isAfter(LocalTime.NOON) ? start : LocalTime.NOON;
            if (time.isAfter(missedAfter)) {
                r.put("lateness", "MISSED");
                r.put("limit", missedAfter.toString());
            } else if (time.isAfter(start)) {
                r.put("lateness", "LATE");
                r.put("limit", start.toString());
            }
        } catch (Exception ignored) {
            // a schedule time we cannot read: no hint
        }
    }

    /** Check in until the first punch of the day, then check out (again) for the rest of the day. */
    private ScanStatus nextStatus(User user) {
        return attendanceRepository.findByUserAndDate(user, LocalDate.now())
                .filter(a -> !a.getScans().isEmpty())
                .map(a -> ScanStatus.CHECK_OUT)
                .orElse(ScanStatus.CHECK_IN);
    }

    /** True once today's last punch is a check-out: the person has left, but may check out again later. */
    private boolean checkedOutToday(User user) {
        return attendanceRepository.findByUserAndDate(user, LocalDate.now())
                .filter(a -> !a.getScans().isEmpty())
                .map(a -> a.getScans().get(a.getScans().size() - 1).getScanStatus() == ScanStatus.CHECK_OUT)
                .orElse(false);
    }

    private List<Map<String, Object>> todayScans(User user) {
        return attendanceRepository.findByUserAndDate(user, LocalDate.now())
                .map(a -> a.getScans().stream().map(s -> {
                    Map<String, Object> v = new LinkedHashMap<>();
                    v.put("time", s.getScanTime().toString());
                    v.put("status", s.getScanStatus() == null ? null : s.getScanStatus().name());
                    v.put("source", s.getSource());
                    v.put("place", s.getSourceRef());
                    return v;
                }).toList())
                .orElse(List.of());
    }

    /** Companies set up before locations existed keep their single office as the first location. */
    private void migrateLegacyOffice(Organization org) {
        if (org.getLat() == null || org.getLng() == null) return;
        if (!locationRepository.findByOrgIdOrderByIdAsc(org.getId()).isEmpty()) return;
        WorkLocation l = new WorkLocation();
        l.setOrgId(org.getId());
        l.setName("Main office");
        l.setLat(org.getLat());
        l.setLng(org.getLng());
        l.setRadiusMeters(org.getRange() == null ? 100 : (int) Math.max(20, Math.round(org.getRange())));
        l.setQrSecret(hex(32));
        locationRepository.save(l);
    }

    private List<String> methodsOf(Organization org) {
        String raw = org.getCheckInMethods() == null ? DEFAULT_METHODS : org.getCheckInMethods();
        List<String> on = Arrays.stream(raw.split(",")).map(String::trim).toList();
        return METHODS.stream().filter(on::contains).toList();
    }

    private void requireMethod(Organization org, String method, String message) {
        if (!methodsOf(org).contains(method)) throw new AuthException(HttpStatus.FORBIDDEN, message);
    }

    private String issueKey(AttendanceMachine m) {
        String key = "cohr_m_" + hex(24);
        m.setKeyHash(sha256(key));
        m.setKeyPrefix(key.substring(0, 12));
        return key;
    }

    private String sign(WorkLocation loc, long window) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(loc.getQrSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] h = mac.doFinal((loc.getId() + ":" + window).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(h, 0, 12);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private Map<String, Object> locationView(WorkLocation l) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("id", l.getId());
        v.put("name", l.getName());
        v.put("address", l.getAddress());
        v.put("lat", l.getLat());
        v.put("lng", l.getLng());
        v.put("radius", l.getRadiusMeters());
        v.put("active", l.isActive());
        return v;
    }

    private static Map<String, Object> syncView(Organization org) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("mode", org.getMachineSyncMode() == null ? "AUTO" : org.getMachineSyncMode());
        v.put("times", org.getMachineSyncTimes() == null ? List.of() : List.of(org.getMachineSyncTimes().split(",")));
        v.put("days", org.getMachineSyncDays() == null ? List.of() : List.of(org.getMachineSyncDays().split(",")));
        return v;
    }

    /** An IPv4 address or host name; blank clears it. */
    private static String address(String s) {
        if (s == null) return null;
        if (s.length() > 64 || !s.matches("[A-Za-z0-9.\\-]+")) throw bad("Enter an address such as 192.168.1.20.");
        return s;
    }

    private static Integer port(Object o) {
        if (o == null || "".equals(o)) return DEFAULT_MACHINE_PORT;
        try {
            int p = Integer.parseInt(String.valueOf(o).trim());
            if (p < 1 || p > 65535) throw bad("The port must be between 1 and 65535.");
            return p;
        } catch (NumberFormatException e) {
            throw bad("The port must be a number.");
        }
    }

    private Map<String, Object> machineView(AttendanceMachine m) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("id", m.getId());
        v.put("name", m.getName());
        v.put("serialNo", m.getSerialNo());
        v.put("locationId", m.getLocationId());
        v.put("address", m.getAddress());
        v.put("port", m.getPort() == null ? DEFAULT_MACHINE_PORT : m.getPort());
        v.put("keyPrefix", m.getKeyPrefix());
        v.put("active", m.isActive());
        v.put("lastSeenAt", m.getLastSeenAt() == null ? null : m.getLastSeenAt().toString());
        v.put("punchCount", m.getPunchCount() == null ? 0 : m.getPunchCount());
        return v;
    }

    private static ScanStatus parseStatus(String s) {
        if (s == null || s.equalsIgnoreCase("AUTO")) return null;
        if (s.equalsIgnoreCase("IN") || s.equalsIgnoreCase("CHECK_IN")) return ScanStatus.CHECK_IN;
        if (s.equalsIgnoreCase("OUT") || s.equalsIgnoreCase("CHECK_OUT")) return ScanStatus.CHECK_OUT;
        throw new AuthException(HttpStatus.BAD_REQUEST, "type must be IN, OUT or AUTO.");
    }

    private static String distance(double m) {
        return m >= 1000 ? String.format("%.1f km", m / 1000) : String.format("%.0f m", m);
    }

    private String hex(int bytes) {
        byte[] b = new byte[bytes];
        random.nextBytes(b);
        return HexFormat.of().formatHex(b);
    }

    private static String sha256(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String str(Object o) {
        if (o == null) return null;
        String s = String.valueOf(o).trim();
        return s.isEmpty() ? null : s;
    }

    private static Double num(Object o) {
        if (o == null || "".equals(o)) return null;
        if (o instanceof Number n) return n.doubleValue();
        try {
            return Double.valueOf(String.valueOf(o));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static AuthException bad(String m) {
        return new AuthException(HttpStatus.BAD_REQUEST, m);
    }

    private static AuthException notFound(String m) {
        return new AuthException(HttpStatus.NOT_FOUND, m);
    }
}
