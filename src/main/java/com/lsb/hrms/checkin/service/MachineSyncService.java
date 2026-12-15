package com.lsb.hrms.checkin.service;

import com.lsb.hrms.checkin.model.AttendanceMachine;
import com.lsb.hrms.checkin.repository.AttendanceMachineRepository;
import com.lsb.hrms.checkin.repository.WorkLocationRepository;
import com.lsb.hrms.checkin.zk.ZkClient;
import com.lsb.hrms.common.exception.AuthException;
import com.lsb.hrms.common.tenant.CurrentCompany;
import com.lsb.hrms.employee.model.User;
import com.lsb.hrms.employee.repository.UserRepository;
import com.lsb.hrms.employee.service.RoleService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.net.InetAddress;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Reads the punches of a company's terminals (ZKTeco, over the office network) and adds them to
 * attendance. Read-only on the terminals. A sync looks back a week, a month or to 1 January and skips
 * punches already recorded, so it can run any number of times; a person whose employee number is filled
 * in later gets their punches of that period on the next sync.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MachineSyncService {

    /** How far back a sync looks: WEEK (7 days), MONTH (since the same day last month), YEAR (since 1 January). */
    public static LocalDate since(String period, LocalDate today) {
        String p = period == null ? "WEEK" : period.trim().toUpperCase(Locale.ROOT);
        return switch (p) {
            case "WEEK" -> today.minusDays(6);
            case "MONTH" -> today.minusMonths(1);
            case "YEAR" -> today.withDayOfYear(1);
            default -> throw bad("period must be WEEK, MONTH or YEAR.");
        };
    }
    private static final int TIMEOUT_MS = 15_000;
    private static final int MAX_UNKNOWN_SHOWN = 100;

    private final AttendanceMachineRepository machines;
    private final WorkLocationRepository locations;
    private final UserRepository users;
    private final CheckInService checkIn;
    private final CurrentCompany currentCompany;
    private final RoleService roleService;

    /** One sync at a time per company, so two clicks cannot add the same punch twice. */
    private final ConcurrentMap<String, ReentrantLock> running = new ConcurrentHashMap<>();

    /** Sync now, for the signed-in user's company (team attendance managers and attendance set-up). */
    public Map<String, Object> syncMine(String period) {
        roleService.requireAnyPermission("attendance.manage", CheckInService.PERM);
        return sync(currentCompany.id(), since(period, LocalDate.now()));
    }

    public Map<String, Object> sync(String orgId, LocalDate since) {
        ReentrantLock lock = running.computeIfAbsent(orgId, k -> new ReentrantLock());
        if (!lock.tryLock()) throw bad("A sync is already running. Try again in a moment.");
        try {
            return doSync(orgId, since);
        } finally {
            lock.unlock();
        }
    }

    private Map<String, Object> doSync(String orgId, LocalDate since) {
        List<AttendanceMachine> list = machines.findByOrgIdOrderByIdAsc(orgId).stream()
                .filter(m -> m.isActive() && m.getAddress() != null)
                .toList();
        if (list.isEmpty()) throw bad("No active machine has an address yet. Add one under Check-in methods.");

        // 1. read every terminal at the same time (network only, no database)
        ExecutorService pool = Executors.newFixedThreadPool(Math.min(list.size(), 8));
        Map<Long, Future<List<ZkClient.Punch>>> reads = new LinkedHashMap<>();
        try {
            for (AttendanceMachine m : list) reads.put(m.getId(), pool.submit(() -> read(m)));
        } finally {
            pool.shutdown();
        }

        // 2. match people and add their punches
        List<User> active = users.findByOrganizationIdAndActiveStatus(orgId);
        Map<String, User> byId = index(active);
        Map<Long, User> people = new HashMap<>();
        active.forEach(u -> people.put(u.getId(), u));
        Map<Long, String> siteNames = new HashMap<>();
        locations.findByOrgIdOrderByIdAsc(orgId).forEach(l -> siteNames.put(l.getId(), l.getName()));
        LocalDateTime from = since.atStartOfDay();
        LocalDateTime until = LocalDateTime.now().plusMinutes(5);

        List<Map<String, Object>> rows = new ArrayList<>();
        Set<String> unknown = new TreeSet<>();
        int imported = 0;
        for (AttendanceMachine m : list) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", m.getId());
            row.put("name", m.getName());
            row.put("site", m.getLocationId() == null ? null : siteNames.get(m.getLocationId()));
            row.put("address", m.getAddress());
            try {
                List<ZkClient.Punch> punches = reads.get(m.getId()).get(TIMEOUT_MS * 2L, TimeUnit.MILLISECONDS);
                // person -> day -> times
                Map<Long, SortedMap<LocalDate, List<LocalTime>>> byPerson = new LinkedHashMap<>();
                int inWindow = 0;
                Set<String> unknownHere = new TreeSet<>();
                for (ZkClient.Punch p : punches) {
                    if (p.time().isBefore(from) || p.time().isAfter(until)) continue;
                    inWindow++;
                    User u = byId.get(key(p.userId()));
                    if (u == null) {
                        unknownHere.add(p.userId());
                        continue;
                    }
                    byPerson.computeIfAbsent(u.getId(), k -> new TreeMap<>())
                            .computeIfAbsent(p.time().toLocalDate(), k -> new ArrayList<>())
                            .add(p.time().toLocalTime());
                }
                int added = 0;
                for (var person : byPerson.entrySet()) {
                    added += checkIn.importMachineScans(people.get(person.getKey()), person.getValue(), m.getName());
                }
                m.setLastSeenAt(LocalDateTime.now());
                m.setPunchCount((m.getPunchCount() == null ? 0 : m.getPunchCount()) + added);
                machines.save(m);
                imported += added;
                unknown.addAll(unknownHere);
                row.put("ok", true);
                row.put("read", inWindow);
                row.put("added", added);
                row.put("unknown", unknownHere.size());
            } catch (ExecutionException e) {
                row.put("ok", false);
                row.put("message", message(e.getCause()));
            } catch (TimeoutException e) {
                row.put("ok", false);
                row.put("message", "No answer in time.");
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                row.put("ok", false);
                row.put("message", "Stopped.");
            }
            rows.add(row);
        }
        log.info("Machine sync for {}: {} punches added from {} machines", orgId, imported, list.size());

        Map<String, Object> r = new LinkedHashMap<>();
        r.put("from", from.toLocalDate().toString());
        r.put("added", imported);
        r.put("machines", rows);
        r.put("unknownIds", unknown.stream().limit(MAX_UNKNOWN_SHOWN).toList());
        r.put("unknownCount", unknown.size());
        return r;
    }

    private static List<ZkClient.Punch> read(AttendanceMachine m) throws Exception {
        InetAddress ip = InetAddress.getByName(m.getAddress());
        // the same rule as "Test": only terminals on the office network
        if (!(ip.isSiteLocalAddress() || ip.isLinkLocalAddress())) {
            throw new IllegalArgumentException("Only office-network addresses can be read.");
        }
        int port = m.getPort() == null ? CheckInService.DEFAULT_MACHINE_PORT : m.getPort();
        try (ZkClient c = ZkClient.connect(ip.getHostAddress(), port, 0, TIMEOUT_MS)) {
            return c.attendance();
        }
    }

    /** Terminal IDs are matched to sign-in ID or employee number, ignoring case and leading zeros. */
    private static Map<String, User> index(List<User> list) {
        Map<String, User> m = new HashMap<>();
        for (User u : list) {
            if (u.getInternalId() != null && !u.getInternalId().isBlank()) m.putIfAbsent(key(u.getInternalId()), u);
        }
        for (User u : list) {
            if (u.getLoginId() != null) m.putIfAbsent(key(u.getLoginId()), u);
        }
        return m;
    }

    private static String key(String id) {
        String k = id.trim().toLowerCase(Locale.ROOT);
        if (k.matches("\\d+")) k = k.replaceFirst("^0+(?=\\d)", "");
        return k;
    }

    private static String message(Throwable e) {
        if (e instanceof java.net.SocketTimeoutException) return "No answer in time.";
        if (e instanceof java.net.ConnectException) return "Connection refused or unreachable.";
        if (e instanceof java.net.NoRouteToHostException) return "Unreachable from the server.";
        if (e instanceof java.net.UnknownHostException) return "Address not found.";
        String msg = e == null ? null : e.getMessage();
        return msg == null || msg.isBlank() ? "Could not read the machine." : msg;
    }

    private static AuthException bad(String m) {
        return new AuthException(HttpStatus.BAD_REQUEST, m);
    }
}
