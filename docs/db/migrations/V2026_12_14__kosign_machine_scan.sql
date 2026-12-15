-- KOSIGN (ORG_KOSIGN): the four biometric terminals from the Machine Scan list, each at its site.
-- Safe to re-run: sites and machines that already exist are left alone.
--
-- Sites are check-in locations. Their real map points are not known yet, so they are created
-- switched OFF at the KOSIGN office point: they group the machines but cannot be used for phone
-- or QR check-in until HR sets the right point and switches them on.
-- Machines get a random key nobody knows; HR issues a real one with "New key" if a terminal pushes punches.

WITH office AS (
    SELECT lat, lng FROM public.work_location
    WHERE org_id = 'ORG_KOSIGN' ORDER BY id LIMIT 1
), sites(name) AS (
    VALUES ('2nd office'), ('4th-Office'), ('Wabooks'), ('We-Cafe')
)
INSERT INTO public.work_location (org_id, name, address, lat, lng, radius_m, active, qr_secret, created_at)
SELECT 'ORG_KOSIGN', s.name, NULL,
       COALESCE((SELECT lat FROM office), 11.5634),
       COALESCE((SELECT lng FROM office), 104.8819),
       100, false, md5(random()::text || clock_timestamp()::text), now()
FROM sites s
WHERE NOT EXISTS (
    SELECT 1 FROM public.work_location w WHERE w.org_id = 'ORG_KOSIGN' AND w.name = s.name
);

WITH machines(site, name, address, port, last_seen) AS (
    VALUES ('2nd office', 'F09/ID', '192.168.178.8',   4370, TIMESTAMP '2026-12-14 09:40'),
           ('4th-Office', 'F18/ID', '192.168.178.201', 4370, TIMESTAMP '2026-12-14 09:40'),
           ('Wabooks',    'F09/ID', '192.168.178.250', 4370, TIMESTAMP '2026-12-14 09:40'),
           ('We-Cafe',    'F18/ID', '192.168.178.243', 4370, TIMESTAMP '2026-12-14 09:40')
), k AS (
    SELECT m.*, w.id AS location_id,
           encode(sha256(convert_to(gen_random_uuid()::text || m.address, 'UTF8')), 'hex') AS key_hash
    FROM machines m
    JOIN public.work_location w ON w.org_id = 'ORG_KOSIGN' AND w.name = m.site
)
INSERT INTO public.attendance_machine
    (org_id, name, location_id, address, port, key_hash, key_prefix, active, last_seen_at, punch_count, created_at)
SELECT 'ORG_KOSIGN', k.name, k.location_id, k.address, k.port, k.key_hash, left(k.key_hash, 8), true,
       k.last_seen, 0, now()
FROM k
WHERE NOT EXISTS (
    SELECT 1 FROM public.attendance_machine a
    WHERE a.org_id = 'ORG_KOSIGN' AND a.address = k.address
);
