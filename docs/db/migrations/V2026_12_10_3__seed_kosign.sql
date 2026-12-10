-- Seed: the KOSIGN company with its organization structure and employees as of November 2026 (PostgreSQL).
-- Source: "2026 KOSIGN Employees Organization Structure, November" (V1, 02.11.26).
--
-- Run with psql AFTER the application has started once on this database (so Hibernate has created the
-- tables), then restart the application. The startup jobs then add the company's built-in roles, job
-- levels, career grades and every employee's starting assignment.
--
--   psql -h <host> -U <user> -d <db> \
--        -v hr_email='hr@company.com' [-v hr_password='...'] \
--        -f docs/db/migrations/V2026_12_10_3__seed_kosign.sql
--
-- What it creates
-- * Company KOSIGN (code KOSIGN-1001) with a Mon-Fri 08:00-17:00 schedule and five overtime job types
--   taken from the chart's CATEGORY column (Software engineer, Non-software staff, Business,
--   Support clerk, Executive). The overtime limits of the last three start like Non-software staff:
--   change them in Settings > Overtime.
-- * Units: the company, 8 centers (DIVISION) and their teams (TEAM), with each unit's head.
-- * 128 employee records with position, unit, job type, 1st and 2nd manager. Nickname, duty,
--   category, employment status and remarks go into the employee's remark. Hire dates, emails and
--   phone numbers are not in the chart: add them in Employees.
-- * Business trips in the REMARK column become attendance exceptions for those dates.
-- * DY SOVANNVOLEAK and CHUM SAVRY get HR admin rights; everyone else is a regular employee.
-- * Only DY SOVANNVOLEAK gets a login now (with hr_email). HR creates the others' logins from
--   Employees > Create login once their emails are known. Login IDs are the name in lower case with
--   dots (leng.sambath); ".ks" is added when another company already uses that ID.
--
-- * Without hr_password a random temporary password is generated and printed once. Either way it must
--   be changed at first sign-in. No password is ever stored in this file.
-- * Safe to re-run: people are matched by full name within KOSIGN, and nothing that already exists is
--   changed or duplicated.
-- * JEONG IN SUNG is named only as the Webcash lead, with no position or managers, so he is recorded in
--   that team's description and not created as an employee.

\set ON_ERROR_STOP on
\set QUIET on
SET client_min_messages = warning;

\if :{?hr_email}
\else
  \echo 'hr_email is required (the HR admin''s sign-in email), e.g. -v hr_email=hr@company.com'
  \quit
\endif

CREATE EXTENSION IF NOT EXISTS pgcrypto;

\if :{?hr_password}
  \set generated_password false
\else
  -- 16 characters, with upper, lower, digit and symbol so it passes the password rules
  SELECT 'Ks' || substr(translate(encode(gen_random_bytes(12), 'base64'), '+/=', 'xyz'), 1, 11) || '7!a' AS hr_password \gset
  \set generated_password true
\endif

BEGIN;

-- 1. Company --------------------------------------------------------------------------------------
INSERT INTO organization (id, name, code, status, address, contact_email, created_at, approved_at)
SELECT 'ORG_KOSIGN', 'KOSIGN', 'KOSIGN-1001', 'ACTIVE', 'Phnom Penh, Cambodia', :'hr_email', now(), now()
 WHERE NOT EXISTS (SELECT 1 FROM organization WHERE id = 'ORG_KOSIGN');

-- 2. Default work schedule (Mon-Fri 08:00-17:00, as the app creates it) ------------------------------
INSERT INTO work_hour_set (org_id, work_type)
SELECT 'ORG_KOSIGN', 'FULL_TIME'
 WHERE NOT EXISTS (SELECT 1 FROM work_hour_set WHERE org_id = 'ORG_KOSIGN' AND work_type = 'FULL_TIME');
INSERT INTO seting_hours (start_work_time, end_work_time, org_id, work_hour_set_id)
SELECT '08:00', '17:00', 'ORG_KOSIGN', w.id
  FROM work_hour_set w
 WHERE w.org_id = 'ORG_KOSIGN' AND w.work_type = 'FULL_TIME'
   AND NOT EXISTS (SELECT 1 FROM seting_hours WHERE org_id = 'ORG_KOSIGN');
UPDATE organization o SET default_hour_set_id = (SELECT min(id) FROM seting_hours WHERE org_id = o.id)
 WHERE o.id = 'ORG_KOSIGN' AND o.default_hour_set_id IS NULL;

-- 3. Overtime job types (the chart's CATEGORY column) ------------------------------------------------
INSERT INTO company_job_type (org_id, code, name, monthly_limit_hours, weekend_max_hours, is_default, sort_order)
VALUES ('ORG_KOSIGN', 'SW',            'Software engineer',  40, 6, true,  1),
       ('ORG_KOSIGN', 'NON_SW',        'Non-software staff', 12, 5, false, 2),
       ('ORG_KOSIGN', 'BUSINESS',      'Business',           12, 5, false, 3),
       ('ORG_KOSIGN', 'SUPPORT_CLERK', 'Support clerk',      12, 5, false, 4),
       ('ORG_KOSIGN', 'EXECUTIVE',     'Executive',          12, 5, false, 5)
    ON CONFLICT (org_id, code) DO NOTHING;

-- 4. Organization units -------------------------------------------------------------------------------
CREATE TEMP TABLE seed_unit (code text, parent text, unit_type text, name text, description text, sort int,
                             head text) ON COMMIT DROP;
INSERT INTO seed_unit VALUES
  ('KS', NULL, 'COMPANY', 'KOSIGN', 'Organization structure as of November 2026.', 0, 'SEOL WOOKHWAN'),
  ('KS-MOB', 'KS', 'DIVISION', 'Mobile Center', NULL, 0, 'SEOL WOOKHWAN'),
  ('KS-OS1', 'KS', 'DIVISION', 'Outsourcing 1 Center', NULL, 1, 'CHOI KI JONG'),
  ('KS-OS2', 'KS', 'DIVISION', 'Outsourcing 2 Center', NULL, 2, 'CHOI KI JONG'),
  ('KS-DSP', 'KS', 'DIVISION', 'Dispatch Center', NULL, 3, 'CHOI KI JONG'),
  ('KS-RND', 'KS', 'DIVISION', 'R&D Center', NULL, 4, 'SEOL WOOKHWAN'),
  ('KS-LBZ', 'KS', 'DIVISION', 'Local Biz Center', NULL, 5, 'SEOL WOOKHWAN'),
  ('KS-SPO', 'KS', 'DIVISION', 'Strategy & Planning Office', NULL, 6, 'SEOL WOOKHWAN'),
  ('KS-GM', 'KS', 'DIVISION', 'General Management', NULL, 7, 'SEOL WOOKHWAN'),
  ('KS-MOB-MOBILE', 'KS-MOB', 'TEAM', 'Mobile', NULL, 0, 'BO SREYNIN'),
  ('KS-OS1-BIZPLAY', 'KS-OS1', 'TEAM', 'Bizplay', NULL, 0, 'CHHEANG RATHA'),
  ('KS-OS1-COOCON-DATA', 'KS-OS1', 'TEAM', 'Coocon Data', NULL, 1, 'LY SOCHEA'),
  ('KS-OS1-COOCON-WEB', 'KS-OS1', 'TEAM', 'Coocon Web', NULL, 2, 'LONG BUNNA'),
  ('KS-OS1-WEBCASH', 'KS-OS1', 'TEAM', 'Webcash', 'Lead: JEONG IN SUNG (named in the chart, not listed as an employee).', 3, NULL),
  ('KS-OS2-TURNKEY', 'KS-OS2', 'TEAM', 'TurnKey Projects', NULL, 0, NULL),
  ('KS-DSP-DISPATCH', 'KS-DSP', 'TEAM', 'Other Outsourcing / Dispatch', 'Engineers on business trips to client sites.', 0, NULL),
  ('KS-RND-PRODUCTS', 'KS-RND', 'TEAM', 'Products R&D Support', NULL, 0, 'NENG CHANNA'),
  ('KS-RND-INFRA', 'KS-RND', 'TEAM', 'IT Infra', NULL, 1, 'CHHAEUY CHHON'),
  ('KS-LBZ-PLANNING', 'KS-LBZ', 'TEAM', 'Local Business Planning', NULL, 0, 'LAY BUNNAVITOU'),
  ('KS-LBZ-PROJECTS', 'KS-LBZ', 'TEAM', 'Local Projects', NULL, 1, NULL),
  ('KS-LBZ-PRODUCTS', 'KS-LBZ', 'TEAM', 'Local Products', NULL, 2, NULL),
  ('KS-SPO-STRATEGY', 'KS-SPO', 'TEAM', 'Strategy & Planning', NULL, 0, 'YEN SAKARY'),
  ('KS-GM-ACCOUNTING', 'KS-GM', 'TEAM', 'Accounting', NULL, 0, 'PUM RANY'),
  ('KS-GM-HRGA', 'KS-GM', 'TEAM', 'Human Resources & General Affairs', NULL, 1, 'DY SOVANNVOLEAK');

INSERT INTO department (organization_id, department_code, parent_department_code, unit_type, name, description,
                        sort_order, active, created_at, updated_at)
SELECT 'ORG_KOSIGN', s.code, s.parent, s.unit_type, s.name, s.description, s.sort, true, now(), now()
  FROM seed_unit s
 WHERE NOT EXISTS (SELECT 1 FROM department d WHERE d.organization_id = 'ORG_KOSIGN' AND d.department_code = s.code);

UPDATE department c SET parent_id = p.id
  FROM department p
 WHERE c.organization_id = 'ORG_KOSIGN' AND p.organization_id = 'ORG_KOSIGN'
   AND c.parent_id IS NULL AND c.parent_department_code = p.department_code AND p.id <> c.id;

-- 5. Employees ----------------------------------------------------------------------------------------
-- seq, full name (as in the chart), login ID, position, unit, job type, 1st manager, 2nd manager,
-- remark, business trip start and end
CREATE TEMP TABLE seed_person (seq int, full_name text, login text, position text, unit text, job text,
                               manager1 text, manager2 text, remark text, trip_start date, trip_end date)
    ON COMMIT DROP;
INSERT INTO seed_person VALUES
  (0, 'SEOL WOOKHWAN', 'seol.wookhwan', 'CEO', 'KS', 'EXECUTIVE', NULL, NULL, 'Category: EXECUTIVE · Employment status: EXECUTIVE', NULL::date, NULL::date),
  (1, 'BO SREYNIN', 'bo.sreynin', 'AX Senior Software Engineer I', 'KS-MOB-MOBILE', 'SW', 'SEOL WOOKHWAN', 'SEOL WOOKHWAN', 'Nickname: DAON · Duty: Mobile Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (2, 'LY CHAOVERUN', 'ly.chaoverun', 'AX Senior Software Engineer I', 'KS-MOB-MOBILE', 'SW', 'BO SREYNIN', 'SEOL WOOKHWAN', 'Nickname: VIRUN · Duty: Mobile Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (3, 'SEN NAVY', 'sen.navy', 'AX Senior Software Engineer I', 'KS-MOB-MOBILE', 'SW', 'BO SREYNIN', 'SEOL WOOKHWAN', 'Nickname: NAVY · Duty: Mobile Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (4, 'MATH RORPHEEYAH', 'math.rorpheeyah', 'AX Senior Software Engineer I', 'KS-MOB-MOBILE', 'SW', 'BO SREYNIN', 'SEOL WOOKHWAN', 'Nickname: PHEEYAH · Duty: Mobile Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (5, 'THORN VEASNA', 'thorn.veasna', 'AX Software Engineer II', 'KS-MOB-MOBILE', 'SW', 'BO SREYNIN', 'SEOL WOOKHWAN', 'Nickname: SNA · Duty: Mobile Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (6, 'EATH CHANRY', 'eath.chanry', 'AX Software Engineer II', 'KS-MOB-MOBILE', 'SW', 'BO SREYNIN', 'SEOL WOOKHWAN', 'Nickname: G-RANN · Duty: Mobile Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (7, 'NIN SREY NUTH', 'nin.srey.nuth', 'AX Software Engineer I', 'KS-MOB-MOBILE', 'SW', 'BO SREYNIN', 'SEOL WOOKHWAN', 'Nickname: MORRE · Duty: Mobile Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (8, 'KONG THARY', 'kong.thary', 'AX Software Engineer I', 'KS-MOB-MOBILE', 'SW', 'BO SREYNIN', 'SEOL WOOKHWAN', 'Nickname: NIRANG · Duty: Mobile Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (9, 'SOKUN SONAMHENG', 'sokun.sonamheng', 'AX Software Engineer I', 'KS-MOB-MOBILE', 'SW', 'BO SREYNIN', 'SEOL WOOKHWAN', 'Nickname: LEGO · Duty: Mobile Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (10, 'NEM SOTHEA', 'nem.sothea', 'AX Senior Software Engineer I', 'KS-MOB-MOBILE', 'SW', 'BO SREYNIN', 'SEOL WOOKHWAN', 'Nickname: THIAGO · Duty: Mobile Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (11, 'SAM SOPHANNA', 'sam.sophanna', 'AX Software Engineer I', 'KS-MOB-MOBILE', 'SW', 'BO SREYNIN', 'SEOL WOOKHWAN', 'Nickname: JOSEPH · Duty: Mobile Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (12, 'THACH PARINHNHA', 'thach.parinhnha', 'AX Software Engineer II', 'KS-MOB-MOBILE', 'SW', 'BO SREYNIN', 'SEOL WOOKHWAN', 'Nickname: PETER · Duty: Mobile Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (13, 'THOU VANEAT', 'thou.vaneat', 'AX Software Engineer I', 'KS-MOB-MOBILE', 'SW', 'BO SREYNIN', 'SEOL WOOKHWAN', 'Nickname: NIAH · Duty: Mobile Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (14, 'THEA OUDOM', 'thea.oudom', 'AX Software Engineer I', 'KS-MOB-MOBILE', 'SW', 'BO SREYNIN', 'SEOL WOOKHWAN', 'Nickname: ELVIS · Duty: Mobile Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (15, 'CHOI KI JONG', 'choi.ki.jong', 'DEPUTY CEO', 'KS-OS1', 'EXECUTIVE', 'SEOL WOOKHWAN', 'SEOL WOOKHWAN', 'Category: EXECUTIVE · Employment status: EXECUTIVE', NULL::date, NULL::date),
  (16, 'CHHEANG RATHA', 'chheang.ratha', 'AX Senior Software Engineer II', 'KS-OS1-BIZPLAY', 'SW', 'CHOI KI JONG', 'SEOL WOOKHWAN', 'Nickname: RATHA · Duty: WEB Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (17, 'MEAS MARINA', 'meas.marina', 'AX Senior Software Engineer I', 'KS-OS1-BIZPLAY', 'SW', 'CHHEANG RATHA', 'CHOI KI JONG', 'Nickname: MARINA · Duty: WEB Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (18, 'LY NITA', 'ly.nita', 'AX Software Engineer I', 'KS-OS1-BIZPLAY', 'SW', 'CHHEANG RATHA', 'CHOI KI JONG', 'Nickname: NITA · Duty: WEB Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (19, 'LAY CHANVIMEAN', 'lay.chanvimean', 'AX Software Engineer II', 'KS-OS1-BIZPLAY', 'SW', 'CHHEANG RATHA', 'CHOI KI JONG', 'Nickname: VIMEAN · Duty: WEB Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (20, 'PHAT VANDA', 'phat.vanda', 'AX Software Engineer I', 'KS-OS1-BIZPLAY', 'SW', 'CHHEANG RATHA', 'CHOI KI JONG', 'Nickname: VANDA · Duty: WEB Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (21, 'LENG PANHA', 'leng.panha', 'AX Software Engineer I', 'KS-OS1-BIZPLAY', 'SW', 'CHHEANG RATHA', 'CHOI KI JONG', 'Nickname: PANHA · Duty: WEB Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (22, 'DARA SOVITA', 'dara.sovita', 'AX Software Engineer II', 'KS-OS1-BIZPLAY', 'SW', 'CHHEANG RATHA', 'CHOI KI JONG', 'Nickname: MORRE · Duty: WEB Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (23, 'MEAN KHAW', 'mean.khaw', 'AX Software Engineer II', 'KS-OS1-BIZPLAY', 'SW', 'CHHEANG RATHA', 'CHOI KI JONG', 'Nickname: KHAWOR · Duty: WEB Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (24, 'LY SOCHEA', 'ly.sochea', 'AX Principal Software Engineer', 'KS-OS1-COOCON-DATA', 'SW', 'CHOI KI JONG', 'SEOL WOOKHWAN', 'Nickname: SOCHEA · Duty: Scraping · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (25, 'KEN VANTHA', 'ken.vantha', 'AX Senior Software Engineer I', 'KS-OS1-COOCON-DATA', 'SW', 'LY SOCHEA', 'CHOI KI JONG', 'Nickname: VANTHA · Duty: Scraping · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (26, 'YEAN BONA', 'yean.bona', 'AX Senior Software Engineer I', 'KS-OS1-COOCON-DATA', 'SW', 'LY SOCHEA', 'CHOI KI JONG', 'Nickname: BONA · Duty: Scraping · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (27, 'DIEN SEREYRITH', 'dien.sereyrith', 'AX Software Engineer II', 'KS-OS1-COOCON-DATA', 'SW', 'LY SOCHEA', 'CHOI KI JONG', 'Nickname: RITH · Duty: Scraping · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (28, 'YOB SOKKRY', 'yob.sokkry', 'AX Software Engineer II', 'KS-OS1-COOCON-DATA', 'SW', 'LY SOCHEA', 'CHOI KI JONG', 'Nickname: SOKKRY · Duty: Scraping · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (29, 'PORK CHANTHA', 'pork.chantha', 'AX Software Engineer II', 'KS-OS1-COOCON-DATA', 'SW', 'LY SOCHEA', 'CHOI KI JONG', 'Nickname: CHANTHA · Duty: Scraping · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (30, 'SANG SOLIMA', 'sang.solima', 'AX Software Engineer II', 'KS-OS1-COOCON-DATA', 'SW', 'LY SOCHEA', 'CHOI KI JONG', 'Nickname: LIMA · Duty: Scraping · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (31, 'TAING SODARAVANN', 'taing.sodaravann', 'AX Software Engineer I', 'KS-OS1-COOCON-DATA', 'SW', 'LY SOCHEA', 'CHOI KI JONG', 'Nickname: SODARAVANN · Duty: Scraping · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (32, 'AN SOVATHNA', 'an.sovathna', 'AX Software Engineer I', 'KS-OS1-COOCON-DATA', 'SW', 'LY SOCHEA', 'CHOI KI JONG', 'Nickname: THANA · Duty: Scraping · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (33, 'SORN PISEY', 'sorn.pisey', 'AX Software Engineer I', 'KS-OS1-COOCON-DATA', 'SW', 'LY SOCHEA', 'CHOI KI JONG', 'Nickname: PISEY · Duty: Scraping · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (34, 'BIT SOPHEAP', 'bit.sopheap', 'AX Software Engineer II', 'KS-OS1-COOCON-DATA', 'SW', 'LY SOCHEA', 'CHOI KI JONG', 'Nickname: PHEAP · Duty: Scraping · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (35, 'SAM RATHANAK', 'sam.rathanak', 'AX Software Engineer I', 'KS-OS1-COOCON-DATA', 'SW', 'LY SOCHEA', 'CHOI KI JONG', 'Nickname: NICK · Duty: Scraping · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (36, 'MORN SREYNICH', 'morn.sreynich', 'AX Software Engineer II', 'KS-OS1-COOCON-DATA', 'SW', 'LY SOCHEA', 'CHOI KI JONG', 'Nickname: SREYNICH · Duty: Scraping · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (37, 'SVAY KONG', 'svay.kong', 'AX Senior Software Engineer I', 'KS-OS1-COOCON-DATA', 'SW', 'LY SOCHEA', 'CHOI KI JONG', 'Nickname: KONG · Duty: Scraping · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (38, 'IN THYTHAVARAK', 'in.thythavarak', 'AX Software Engineer II', 'KS-OS1-COOCON-DATA', 'SW', 'LY SOCHEA', 'CHOI KI JONG', 'Nickname: VARAK · Duty: Scraping · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (39, 'LONG BUNNA', 'long.bunna', 'AX Senior Software Engineer II', 'KS-OS1-COOCON-WEB', 'SW', 'CHOI KI JONG', 'SEOL WOOKHWAN', 'Nickname: LOGAN · Duty: VAN(Billing) · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (40, 'VETH SAM OEUN', 'veth.sam.oeun', 'AX Senior Software Engineer I', 'KS-OS1-COOCON-WEB', 'SW', 'LONG BUNNA', 'CHOI KI JONG', 'Nickname: JUPITER · Duty: WEB Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (41, 'UN SOPHEAK', 'un.sopheak', 'AX Software Engineer II', 'KS-OS1-COOCON-WEB', 'SW', 'LONG BUNNA', 'CHOI KI JONG', 'Nickname: MIRA · Duty: WEB Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (42, 'PANN VOLEAK', 'pann.voleak', 'AX Software Engineer II', 'KS-OS1-COOCON-WEB', 'SW', 'LONG BUNNA', 'CHOI KI JONG', 'Nickname: A-NA · Duty: WEB Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (43, 'HENG CHOUMY', 'heng.choumy', 'AX Software Engineer II', 'KS-OS1-COOCON-WEB', 'SW', 'LONG BUNNA', 'CHOI KI JONG', 'Nickname: CHOUMY · Duty: WEB Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (44, 'LONG SREYLY', 'long.sreyly', 'AX Software Engineer I', 'KS-OS1-COOCON-WEB', 'SW', 'LONG BUNNA', 'CHOI KI JONG', 'Nickname: E-AN · Duty: WEB Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (45, 'NUON VAKHIM', 'nuon.vakhim', 'AX Software Engineer I', 'KS-OS1-COOCON-WEB', 'SW', 'LONG BUNNA', 'CHOI KI JONG', 'Nickname: NEO · Duty: WEB Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (46, 'CHAMREUN ODOMPANHA', 'chamreun.odompanha', 'AX Software Engineer I', 'KS-OS1-COOCON-WEB', 'SW', 'LONG BUNNA', 'CHOI KI JONG', 'Nickname: PANHA · Duty: WEB Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (47, 'E KOSAL', 'e.kosal', 'AX Senior Software Engineer I', 'KS-OS1-COOCON-WEB', 'SW', 'LONG BUNNA', 'CHOI KI JONG', 'Nickname: KOSAL · Duty: WEB Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (48, 'LON DARA', 'lon.dara', 'AX Software Engineer II', 'KS-OS1-COOCON-WEB', 'SW', 'LONG BUNNA', 'CHOI KI JONG', 'Nickname: DARA · Duty: WEB Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (49, 'HOEURN SOMANY', 'hoeurn.somany', 'AX Software Engineer I', 'KS-OS1-COOCON-WEB', 'SW', 'LONG BUNNA', 'CHOI KI JONG', 'Nickname: ZUUKIE · Duty: WEB Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (50, 'MORN MONIROIT', 'morn.moniroit', 'AX Software Engineer I', 'KS-OS1-COOCON-WEB', 'SW', 'LONG BUNNA', 'CHOI KI JONG', 'Nickname: MONIROIT · Duty: WEB Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (51, 'EK SARAYUTH', 'ek.sarayuth', 'AX Software Engineer I', 'KS-OS1-COOCON-WEB', 'SW', 'LONG BUNNA', 'CHOI KI JONG', 'Nickname: PARKER · Duty: WEB Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (52, 'NEO CHANTHY', 'neo.chanthy', 'AX Senior Software Engineer I', 'KS-OS1-COOCON-WEB', 'SW', 'LONG BUNNA', 'CHOI KI JONG', 'Nickname: CHANTHY · Duty: WEB Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (53, 'HUN SOCHEAT', 'hun.socheat', 'AX Software Engineer II', 'KS-OS1-COOCON-WEB', 'SW', 'LONG BUNNA', 'CHOI KI JONG', 'Nickname: SOCHEAT · Duty: VAN(Billing) · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (54, 'THOL KEOLAKENA', 'thol.keolakena', 'AX Software Engineer I', 'KS-OS1-COOCON-WEB', 'SW', 'LONG BUNNA', 'CHOI KI JONG', 'Nickname: KENA · Duty: Local Project Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (55, 'HONG HUN SEOK', 'hong.hun.seok', 'DIRECTOR', 'KS-OS1', 'EXECUTIVE', 'SEOL WOOKHWAN', 'SEOL WOOKHWAN', 'Category: EXECUTIVE · Employment status: EXECUTIVE', NULL::date, NULL::date),
  (56, 'SEUNG PHEARUN', 'seung.phearun', 'AX Software Engineer I', 'KS-OS1-WEBCASH', 'SW', 'CHOI KI JONG', 'CHOI KI JONG', 'Nickname: RONNIE · Duty: WEB Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (57, 'SOENG CHANNACH', 'soeng.channach', 'AX Software Engineer I', 'KS-OS1-WEBCASH', 'SW', 'CHOI KI JONG', 'CHOI KI JONG', 'Nickname: LUKEY · Duty: WEB Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (58, 'SEAT SOKHY', 'seat.sokhy', 'AX Senior Software Engineer I', 'KS-OS1-WEBCASH', 'SW', 'CHOI KI JONG', 'CHOI KI JONG', 'Nickname: LEON · Duty: WEB Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (59, 'MOUL NARY', 'moul.nary', 'AX Software Engineer II', 'KS-OS1-WEBCASH', 'SW', 'CHOI KI JONG', 'CHOI KI JONG', 'Nickname: NARY · Duty: WEB Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (60, 'VUN SOPHANN', 'vun.sophann', 'AX Software Engineer I', 'KS-OS1-WEBCASH', 'SW', 'CHOI KI JONG', 'CHOI KI JONG', 'Nickname: ANDY · Duty: WEB Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (61, 'NHIM CHANBOREY', 'nhim.chanborey', 'AX Senior Software Engineer II', 'KS-OS2-TURNKEY', 'SW', 'CHOI KI JONG', 'SEOL WOOKHWAN', 'Nickname: BOREY · Duty: Projects Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (62, 'SUM TAIMO', 'sum.taimo', 'AX Software Engineer I', 'KS-OS2-TURNKEY', 'SW', 'NHIM CHANBOREY', 'CHOI KI JONG', 'Nickname: DYMO · Duty: Projects Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (63, 'SONG CHAN MONI', 'song.chan.moni', 'AX Senior Software Engineer I', 'KS-OS2-TURNKEY', 'SW', 'NHIM CHANBOREY', 'CHOI KI JONG', 'Nickname: RYAN · Duty: Projects Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (64, 'KEO KIMLEANG', 'keo.kimleang', 'AX Software Engineer I', 'KS-OS2-TURNKEY', 'SW', 'NHIM CHANBOREY', 'CHOI KI JONG', 'Nickname: LEANG · Duty: Projects Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (65, 'Y MENGSEA', 'y.mengsea', 'AX Software Engineer I', 'KS-OS2-TURNKEY', 'SW', 'NHIM CHANBOREY', 'CHOI KI JONG', 'Nickname: SEA · Duty: Projects Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (66, 'CHHENG UDAM', 'chheng.udam', 'AX Senior Software Engineer II', 'KS-OS2-TURNKEY', 'SW', 'CHOI KI JONG', 'SEOL WOOKHWAN', 'Nickname: DOM · Duty: Projects Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (67, 'PENH SOKRA', 'penh.sokra', 'AX Senior Network Engineer I', 'KS-OS2-TURNKEY', 'SW', 'CHHENG UDAM', 'CHOI KI JONG', 'Nickname: SOKRA · Duty: Projects Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (68, 'LENG SAMBATH', 'leng.sambath', 'AX Software Engineer I', 'KS-OS2-TURNKEY', 'SW', 'CHHENG UDAM', 'CHOI KI JONG', 'Nickname: SAMBATH · Duty: Projects Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (69, 'RAN SOKNY', 'ran.sokny', 'AX Software Engineer II', 'KS-OS2-TURNKEY', 'SW', 'CHHENG UDAM', 'CHOI KI JONG', 'Nickname: SONNY · Duty: Projects Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (70, 'TITH OUDDOM', 'tith.ouddom', 'AX Software Engineer I', 'KS-OS2-TURNKEY', 'SW', 'CHHENG UDAM', 'CHOI KI JONG', 'Nickname: ARTHUR · Duty: Projects Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (71, 'ORL TOKATA', 'orl.tokata', 'AX Software Engineer II', 'KS-OS2-TURNKEY', 'SW', 'CHHENG UDAM', 'CHOI KI JONG', 'Nickname: TOMAS · Duty: Projects Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (72, 'KHY SEANGORN', 'khy.seangorn', 'AX Software Engineer I', 'KS-OS2-TURNKEY', 'SW', 'CHHENG UDAM', 'CHOI KI JONG', 'Nickname: RIO · Duty: Projects Developing · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (73, 'VONG PICHDARABOTH', 'vong.pichdaraboth', 'AX Software Engineer I', 'KS-DSP-DISPATCH', 'SW', 'CHHEANG RATHA', 'CHOI KI JONG', 'Nickname: REX · Duty: WEB Developing · Category: Software Engineer · Employment status: FEC · Business Trip (26.10.25~30.09.26)', '2025-10-26'::date, '2026-09-30'::date),
  (74, 'KONG RADY', 'kong.rady', 'AX Software Engineer I', 'KS-DSP-DISPATCH', 'SW', 'CHHEANG RATHA', 'CHOI KI JONG', 'Nickname: MIKAZA · Duty: WEB Developing · Category: Software Engineer · Employment status: FEC · Business Trip (26.10.25~30.09.26)', '2025-10-26'::date, '2026-09-30'::date),
  (75, 'THOEUN THIRA VUTHIN', 'thoeun.thira.vuthin', 'AX Software Engineer I', 'KS-DSP-DISPATCH', 'SW', 'CHHEANG RATHA', 'CHOI KI JONG', 'Nickname: TERRY · Duty: WEB Developing · Category: Software Engineer · Employment status: FEC · Business Trip (26.10.25~30.09.26)', '2025-10-26'::date, '2026-09-30'::date),
  (76, 'HEN HEANG', 'hen.heang', 'AX Software Engineer I', 'KS-DSP-DISPATCH', 'SW', 'CHHEANG RATHA', 'CHOI KI JONG', 'Nickname: HENRY · Duty: WEB Developing · Category: Software Engineer · Employment status: FEC · Business Trip (26.10.25~30.09.26)', '2025-10-26'::date, '2026-09-30'::date),
  (77, 'SEM SINA', 'sem.sina', 'AX Software Engineer I', 'KS-DSP-DISPATCH', 'SW', 'LY SOCHEA', 'CHOI KI JONG', 'Nickname: SINA · Duty: Scraping · Category: Software Engineer · Employment status: FEC · Business Trip (23.08.25~31.07.26)', '2025-08-23'::date, '2026-07-31'::date),
  (78, 'CHANG TECHKUANG', 'chang.techkuang', 'AX Senior Software Engineer I', 'KS-DSP-DISPATCH', 'SW', 'LY SOCHEA', 'CHOI KI JONG', 'Nickname: TAEKUANG · Duty: Scraping · Category: Software Engineer · Employment status: FEC · Business Trip (13.10.26~15.09.27)', '2026-10-13'::date, '2027-09-15'::date),
  (79, 'HAK SREYNEAT', 'hak.sreyneat', 'AX Software Engineer I', 'KS-DSP-DISPATCH', 'SW', 'LONG BUNNA', 'CHOI KI JONG', 'Nickname: NEAT · Duty: WEB Developing · Category: Software Engineer · Employment status: FEC · Business Trip (31.08.24~30.05.26)', '2024-08-31'::date, '2026-05-30'::date),
  (80, 'YIM METRA', 'yim.metra', 'AX Senior Software Engineer I', 'KS-DSP-DISPATCH', 'SW', 'LONG BUNNA', 'CHOI KI JONG', 'Nickname: METRA · Duty: WEB Developing · Category: Software Engineer · Employment status: FEC · Business Trip (28.10.26~10.10.27)', '2026-10-28'::date, '2027-10-10'::date),
  (81, 'NENG CHANNA', 'neng.channa', 'AX Principal Software Engineer', 'KS-RND-PRODUCTS', 'SW', 'CHOI KI JONG', 'SEOL WOOKHWAN', 'Nickname: CHANNA · Duty: Product R&D Supporting · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (82, 'PHAN SEYHA', 'phan.seyha', 'AX Senior Software Engineer I', 'KS-RND-PRODUCTS', 'SW', 'NENG CHANNA', 'NENG CHANNA', 'Nickname: SEYHA · Duty: Product R&D Supporting · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (83, 'HEN TY', 'hen.ty', 'AX Software Engineer I', 'KS-RND-PRODUCTS', 'SW', 'NENG CHANNA', 'NENG CHANNA', 'Nickname: JOTTI · Duty: Product R&D Supporting · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (84, 'NORN SOCHETRA', 'norn.sochetra', 'AX Software Engineer I', 'KS-RND-PRODUCTS', 'SW', 'NENG CHANNA', 'NENG CHANNA', 'Nickname: TRAA · Duty: Product R&D Supporting · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (85, 'VIN AN GIE', 'vin.an.gie', 'AX Software Engineer I', 'KS-RND-PRODUCTS', 'SW', 'NENG CHANNA', 'NENG CHANNA', 'Nickname: ANGIE · Duty: Product R&D Supporting · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (86, 'PHEAK SEANGSEAK', 'pheak.seangseak', 'AX Software Engineer I', 'KS-RND-PRODUCTS', 'SW', 'NENG CHANNA', 'NENG CHANNA', 'Nickname: SEAK · Duty: Product R&D Supporting · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (87, 'SAO NANG', 'sao.nang', 'AX Software Engineer I', 'KS-RND-PRODUCTS', 'SW', 'NENG CHANNA', 'NENG CHANNA', 'Nickname: SAO · Duty: Product R&D Supporting · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (88, 'SIM KIMHEANG', 'sim.kimheang', 'AX Software Engineer II', 'KS-RND-PRODUCTS', 'SW', 'NENG CHANNA', 'NENG CHANNA', 'Nickname: KIMHEANG · Duty: Product R&D Supporting · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (89, 'SUON YANCHHUONG', 'suon.yanchhuong', 'AX Senior Software Engineer II', 'KS-RND-PRODUCTS', 'SW', 'NENG CHANNA', 'NENG CHANNA', 'Nickname: YAN · Duty: Product R&D Supporting · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (90, 'CHHORM CHHORVY', 'chhorm.chhorvy', 'AX Senior Software Engineer I', 'KS-RND-PRODUCTS', 'SW', 'NENG CHANNA', 'NENG CHANNA', 'Nickname: CHHORVY · Duty: Product R&D Supporting · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (91, 'SOUSH MONIKA', 'soush.monika', 'AX Software Engineer II', 'KS-RND-PRODUCTS', 'SW', 'NENG CHANNA', 'NENG CHANNA', 'Nickname: NIKA · Duty: Product R&D Supporting · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (92, 'CHHAEUY CHHON', 'chhaeuy.chhon', 'AX Senior Software Engineer II', 'KS-RND-INFRA', 'SW', 'NENG CHANNA', 'NENG CHANNA', 'Nickname: CHHON · Duty: System and Network · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (93, 'KORNG LYDETH', 'korng.lydeth', 'AX Senior Network Engineer I', 'KS-RND-INFRA', 'SW', 'CHHAEUY CHHON', 'NENG CHANNA', 'Nickname: DETH · Duty: Network Maintenance · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (94, 'THAM SANFANN', 'tham.sanfann', 'AX Network Engineer II', 'KS-RND-INFRA', 'SW', 'CHHAEUY CHHON', 'NENG CHANNA', 'Nickname: KARL · Duty: Network Maintenance · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (95, 'TRY PUOYY', 'try.puoyy', 'AX DevOps Engineer II', 'KS-RND-INFRA', 'SW', 'CHHAEUY CHHON', 'NENG CHANNA', 'Nickname: PUOYY · Duty: DevOps · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (96, 'MORM SOPHEN', 'morm.sophen', 'AX DevOps Engineer II', 'KS-RND-INFRA', 'SW', 'CHHAEUY CHHON', 'NENG CHANNA', 'Nickname: KAJI · Duty: DevOps · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (97, 'PORET RITHYNEA', 'poret.rithynea', 'AX DevOps Engineer II', 'KS-RND-INFRA', 'SW', 'CHHAEUY CHHON', 'NENG CHANNA', 'Nickname: JULIAN · Duty: DevOps · Category: Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (98, 'LAY BUNNAVITOU', 'lay.bunnavitou', 'AX Principal Business Consultant', 'KS-LBZ-PLANNING', 'BUSINESS', 'SEOL WOOKHWAN', 'SEOL WOOKHWAN', 'Nickname: VITOU · Duty: Business & Product Strategy · Category: Business · Employment status: FEC', NULL::date, NULL::date),
  (99, 'CHEA RATMONITA', 'chea.ratmonita', 'AX Senior Business Consultant I', 'KS-LBZ-PLANNING', 'BUSINESS', 'LAY BUNNAVITOU', 'SEOL WOOKHWAN', 'Nickname: MONITA · Duty: Business & Product Strategy · Category: Business · Employment status: FEC', NULL::date, NULL::date),
  (100, 'SAN PHATH', 'san.phath', 'AX Senior Business Consultant I', 'KS-LBZ-PROJECTS', 'BUSINESS', 'LAY BUNNAVITOU', 'SEOL WOOKHWAN', 'Nickname: PHATH · Duty: Business Analysis & Delivery / QA · Category: Business · Employment status: FEC', NULL::date, NULL::date),
  (101, 'SOMANG ROTHNAK', 'somang.rothnak', 'AX Senior Business Consultant I', 'KS-LBZ-PROJECTS', 'BUSINESS', 'LAY BUNNAVITOU', 'SEOL WOOKHWAN', 'Nickname: ROTHNAK · Duty: Business Analysis & Delivery / QA · Category: Business · Employment status: FEC', NULL::date, NULL::date),
  (102, 'HUOT VONGSA', 'huot.vongsa', 'AX Software Engineer II', 'KS-LBZ-PROJECTS', 'BUSINESS', 'LAY BUNNAVITOU', 'SEOL WOOKHWAN', 'Nickname: MAX · Duty: Business Analysis & Delivery / QA · Category: Business · Employment status: FEC', NULL::date, NULL::date),
  (103, 'CHREK SOPHANITH', 'chrek.sophanith', 'AX Software Engineer II', 'KS-LBZ-PROJECTS', 'BUSINESS', 'LAY BUNNAVITOU', 'SEOL WOOKHWAN', 'Nickname: SCOTT · Duty: Business Analysis & Delivery / QA · Category: Business · Employment status: FEC', NULL::date, NULL::date),
  (104, 'PAO CHINDA', 'pao.chinda', 'AX Software Engineer II', 'KS-LBZ-PROJECTS', 'BUSINESS', 'LAY BUNNAVITOU', 'SEOL WOOKHWAN', 'Nickname: CHINDA · Duty: Project Development / QA · Category: Business · Employment status: FEC', NULL::date, NULL::date),
  (105, 'PHO SOMNANG', 'pho.somnang', 'AX Software Engineer I', 'KS-LBZ-PROJECTS', 'BUSINESS', 'LAY BUNNAVITOU', 'SEOL WOOKHWAN', 'Nickname: SIMON · Duty: Project Development / QA · Category: Business · Employment status: FEC', NULL::date, NULL::date),
  (106, 'CHAN YOUVITA', 'chan.youvita', 'AX Senior Business Consultant I', 'KS-LBZ-PRODUCTS', 'BUSINESS', 'LAY BUNNAVITOU', 'SEOL WOOKHWAN', 'Nickname: JICKY · Duty: QA Lead · Category: Business · Employment status: FEC', NULL::date, NULL::date),
  (107, 'IT CHHAIYA', 'it.chhaiya', 'AX Business Planner I', 'KS-LBZ-PRODUCTS', 'BUSINESS', 'LAY BUNNAVITOU', 'SEOL WOOKHWAN', 'Nickname: CHHAIYA · Duty: Business Development / QA · Category: Business · Employment status: FEC', NULL::date, NULL::date),
  (108, 'UN LYRANUT', 'un.lyranut', 'AX Business Planner I', 'KS-LBZ-PRODUCTS', 'BUSINESS', 'LAY BUNNAVITOU', 'SEOL WOOKHWAN', 'Nickname: NUT · Duty: Business Development / QA · Category: Business · Employment status: FEC', NULL::date, NULL::date),
  (109, 'VENG LIM CHHORNG', 'veng.lim.chhorng', 'AX Business Planner I', 'KS-LBZ-PRODUCTS', 'BUSINESS', 'LAY BUNNAVITOU', 'SEOL WOOKHWAN', 'Nickname: LIMCHHORNG · Duty: Business Development / QA · Category: Business · Employment status: FEC', NULL::date, NULL::date),
  (110, 'HENG HAP', 'heng.hap', 'AX Senior Business Consultant I', 'KS-LBZ-PRODUCTS', 'BUSINESS', 'LAY BUNNAVITOU', 'SEOL WOOKHWAN', 'Nickname: MIN · Duty: Sales / CX · Category: Business · Employment status: FEC', NULL::date, NULL::date),
  (111, 'KOL CHAMNAB', 'kol.chamnab', 'AX Senior Business Consultant I', 'KS-LBZ-PRODUCTS', 'BUSINESS', 'LAY BUNNAVITOU', 'SEOL WOOKHWAN', 'Nickname: NAB · Duty: Sales / CX · Category: Business · Employment status: FEC', NULL::date, NULL::date),
  (112, 'KOL BORAN', 'kol.boran', 'AX Business Planner II', 'KS-LBZ-PRODUCTS', 'BUSINESS', 'LAY BUNNAVITOU', 'SEOL WOOKHWAN', 'Nickname: RAN · Duty: CX / QA · Category: Business · Employment status: FEC', NULL::date, NULL::date),
  (113, 'YON YUOS', 'yon.yuos', 'AX Senior Software Engineer I', 'KS-LBZ-PRODUCTS', 'BUSINESS', 'LAY BUNNAVITOU', 'SEOL WOOKHWAN', 'Nickname: YUOS · Duty: Product Development / QA · Category: Business · Employment status: FEC', NULL::date, NULL::date),
  (114, 'SOEUK SOPHANIT', 'soeuk.sophanit', 'AX Software Engineer I', 'KS-LBZ-PRODUCTS', 'BUSINESS', 'LAY BUNNAVITOU', 'SEOL WOOKHWAN', 'Nickname: PHANIT · Duty: Product Development / QA · Category: Business · Employment status: FEC', NULL::date, NULL::date),
  (115, 'YEN SAKARY', 'yen.sakary', 'AX Principal Business Consultant', 'KS-SPO-STRATEGY', 'BUSINESS', 'SEOL WOOKHWAN', 'SEOL WOOKHWAN', 'Nickname: KARY · Duty: Strategy & Planning · Category: Business · Employment status: FEC', NULL::date, NULL::date),
  (116, 'ROUS SOTHY', 'rous.sothy', 'AX Senior Business Consultant I', 'KS-SPO-STRATEGY', 'BUSINESS', 'YEN SAKARY', 'YEN SAKARY', 'Nickname: SOTHY · Duty: Strategy & Planning · Category: Business · Employment status: FEC', NULL::date, NULL::date),
  (117, 'MORNG MANY', 'morng.many', 'AX Business Planner I', 'KS-SPO-STRATEGY', 'BUSINESS', 'YEN SAKARY', 'YEN SAKARY', 'Nickname: MANY · Duty: Strategy & Planning · Category: Business · Employment status: FEC', NULL::date, NULL::date),
  (118, 'PUM RANY', 'pum.rany', 'Manager II', 'KS-GM-ACCOUNTING', 'NON_SW', 'SEOL WOOKHWAN', 'SEOL WOOKHWAN', 'Nickname: RANY · Duty: Accounting · Category: Non-Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (119, 'SANN PUTHY', 'sann.puthy', 'Manager I', 'KS-GM-ACCOUNTING', 'NON_SW', 'PUM RANY', 'PUM RANY', 'Nickname: ALICE · Duty: Accounting · Category: Non-Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (120, 'LY SREYLIN', 'ly.sreylin', 'Assistant Manager', 'KS-GM-ACCOUNTING', 'NON_SW', 'PUM RANY', 'PUM RANY', 'Nickname: LILY · Duty: Accounting · Category: Non-Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (121, 'DY SOVANNVOLEAK', 'dy.sovannvoleak', 'General Manager', 'KS-GM-HRGA', 'NON_SW', 'SEOL WOOKHWAN', 'SEOL WOOKHWAN', 'Nickname: JANE · Duty: HR & GA · Category: Non-Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (122, 'CHUM SAVRY', 'chum.savry', 'Manager I', 'KS-GM-HRGA', 'NON_SW', 'DY SOVANNVOLEAK', 'DY SOVANNVOLEAK', 'Nickname: TYNA · Duty: HR & GA · Category: Non-Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (123, 'DOK THAVY', 'dok.thavy', 'Officer', 'KS-GM-HRGA', 'NON_SW', 'DY SOVANNVOLEAK', 'DY SOVANNVOLEAK', 'Nickname: THAVY · Duty: GA · Category: Non-Software Engineer · Employment status: FEC', NULL::date, NULL::date),
  (124, 'HEANG ROTHA', 'heang.rotha', 'Staff', 'KS-GM-HRGA', 'SUPPORT_CLERK', 'CHUM SAVRY', 'DY SOVANNVOLEAK', 'Nickname: ROTHA · Duty: Office Cleaning · Category: Support Clerk · Employment status: FEC', NULL::date, NULL::date),
  (125, 'KHUN KOSAL', 'khun.kosal', 'Staff', 'KS-GM-HRGA', 'SUPPORT_CLERK', 'CHUM SAVRY', 'DY SOVANNVOLEAK', 'Nickname: KOSAL · Duty: Chauffeur · Category: Support Clerk · Employment status: FEC', NULL::date, NULL::date),
  (126, 'MIN CHANNY', 'min.channy', 'Staff', 'KS-GM-HRGA', 'SUPPORT_CLERK', 'CHUM SAVRY', 'DY SOVANNVOLEAK', 'Nickname: CHANNY · Duty: Cook · Category: Support Clerk · Employment status: FEC', NULL::date, NULL::date),
  (127, 'MOEUN SYTHA', 'moeun.sytha', 'Staff', 'KS-GM-HRGA', 'SUPPORT_CLERK', 'CHUM SAVRY', 'DY SOVANNVOLEAK', 'Nickname: SYTHA · Duty: Cook Assistant · Category: Support Clerk · Employment status: FEC', NULL::date, NULL::date);

-- A login ID another company already uses gets ".ks" added.
UPDATE seed_person s SET login = s.login || '.ks'
 WHERE EXISTS (SELECT 1 FROM users u WHERE lower(u.login_id) = s.login AND u.organization_id <> 'ORG_KOSIGN')
    OR EXISTS (SELECT 1 FROM auth_account a WHERE lower(a.user_id) = s.login AND a.org_id <> 'ORG_KOSIGN');

CREATE TEMP TABLE seed_new (user_id bigint) ON COMMIT DROP;

WITH ins AS (
    INSERT INTO users (login_id, name, full_name, position, remark, active_status, available_checking, multi_devices,
                       job_type, organization_id, department_id, default_work_hour_set_id, update_at)
    SELECT s.login, initcap(s.full_name), initcap(s.full_name), s.position, s.remark, 'Y', 'N', 'OFF', s.job,
           'ORG_KOSIGN',
           (SELECT id FROM department WHERE organization_id = 'ORG_KOSIGN' AND department_code = s.unit),
           (SELECT default_hour_set_id FROM organization WHERE id = 'ORG_KOSIGN'), current_date
      FROM seed_person s
     WHERE NOT EXISTS (SELECT 1 FROM users u WHERE u.organization_id = 'ORG_KOSIGN'
                                              AND upper(u.full_name) = s.full_name)
     ORDER BY s.seq
    RETURNING id)
INSERT INTO seed_new SELECT id FROM ins;

-- person -> user id, for everything below
CREATE TEMP TABLE seed_map ON COMMIT DROP AS
SELECT s.*, u.id AS user_id
  FROM seed_person s
  JOIN users u ON u.organization_id = 'ORG_KOSIGN' AND upper(u.full_name) = s.full_name;

-- Roles: the two HR & GA managers are HR admins, everyone else a regular employee (new records only).
INSERT INTO user_roles (user_id, role)
SELECT m.user_id, CASE WHEN m.full_name IN ('DY SOVANNVOLEAK', 'CHUM SAVRY') THEN 'HR_ADMIN' ELSE 'USER' END
  FROM seed_map m JOIN seed_new n ON n.user_id = m.user_id;

-- Leave balances for this year, as the app gives a new employee (new records only).
INSERT INTO leave_balance (user_id, leave_type_id, year, balance_day)
SELECT n.user_id, t.id, extract(year FROM current_date)::int, coalesce(t.default_balance_day, 0)
  FROM seed_new n CROSS JOIN leave_type t
 WHERE t.org_id IS NULL OR t.org_id = 'ORG_KOSIGN';

-- 6. 1st and 2nd managers (a person is never their own manager; a 2nd manager equal to the 1st is skipped)
INSERT INTO user_manager (user_id, manager_id, manager_level, relationship_type, enabled)
SELECT m.user_id, mgr.user_id, v.lvl, 'Manager-' || v.lvl, true
  FROM seed_map m
  CROSS JOIN LATERAL (VALUES (1, m.manager1),
                             (2, CASE WHEN m.manager2 IS DISTINCT FROM m.manager1 THEN m.manager2 END)) v(lvl, name)
  JOIN seed_map mgr ON mgr.full_name = v.name
 WHERE mgr.user_id <> m.user_id
   AND NOT EXISTS (SELECT 1 FROM user_manager x WHERE x.user_id = m.user_id AND x.manager_level = v.lvl
                                                  AND x.enabled);

-- 7. Unit heads -------------------------------------------------------------------------------------
UPDATE department d SET head_user_id = m.user_id, updated_at = now()
  FROM seed_unit s JOIN seed_map m ON m.full_name = s.head
 WHERE d.organization_id = 'ORG_KOSIGN' AND d.department_code = s.code AND d.head_user_id IS NULL;

-- 8. Business trips -> attendance exceptions ---------------------------------------------------------
INSERT INTO att_except (user_id, start_date, end_date, reason)
SELECT m.user_id, m.trip_start, m.trip_end, 'Business trip'
  FROM seed_map m
 WHERE m.trip_start IS NOT NULL
   AND NOT EXISTS (SELECT 1 FROM att_except x WHERE x.user_id = m.user_id
                                                AND x.start_date = m.trip_start AND x.end_date = m.trip_end);

-- 9. The HR admin's login (DY SOVANNVOLEAK) ------------------------------------------------------------
SELECT login AS hr_login FROM seed_map WHERE full_name = 'DY SOVANNVOLEAK' \gset
SELECT EXISTS (SELECT 1 FROM auth_account WHERE lower(user_id) = lower(:'hr_login')) AS hr_existed \gset

UPDATE users SET email = :'hr_email'
 WHERE organization_id = 'ORG_KOSIGN' AND login_id = :'hr_login' AND email IS NULL;

INSERT INTO auth_account (user_id, org_id, full_name, email, phone_country_code, dept_code, dept_name, position,
                          password_hash, enabled, locked, failed_count, request_status, must_change_password,
                          platform_admin, created_at, updated_at)
SELECT :'hr_login', 'ORG_KOSIGN', 'Dy Sovannvoleak', :'hr_email', '+855', 'KS-GM-HRGA',
       'Human Resources & General Affairs', 'General Manager',
       crypt(:'hr_password', gen_salt('bf', 10)), true, false, 0, 'Y', true, false, now(), now()
 WHERE NOT :'hr_existed'::boolean;

COMMIT;

SELECT count(*) AS n_people FROM users WHERE organization_id = 'ORG_KOSIGN' \gset
SELECT count(*) AS n_units FROM department WHERE organization_id = 'ORG_KOSIGN' \gset
\echo
\echo 'KOSIGN is ready: company code KOSIGN-1001,' :n_units 'units,' :n_people 'employees.'
\if :hr_existed
  \echo 'HR admin login' :hr_login 'already existed: its password was not changed.'
\elif :generated_password
  \echo 'HR admin login' :hr_login 'created. Temporary password (shown once, must be changed at first sign-in):'
  \echo '    ' :hr_password
\else
  \echo 'HR admin login' :hr_login 'created with the password you gave (must be changed at first sign-in).'
\endif
\echo 'Restart the application so it adds the built-in roles, job levels and starting assignments for KOSIGN.'
