-- Seed: the platform super admin and the Royal Group company with its organization structure (PostgreSQL).
--
-- Run with psql AFTER the application has started once on this database (so Hibernate has created the
-- tables), then restart the application. The startup jobs then add the company's built-in roles, job
-- levels, career grades and the admin's starting assignment.
--
--   psql -h <host> -U <user> -d <db> \
--        -v admin_email='you@company.com' \
--        [-v admin_login='superadmin'] [-v admin_name='Platform Admin'] [-v admin_password='...'] \
--        -f docs/db/migrations/V2026_12_10_2__seed_superadmin_royal_group.sql
--
-- * admin_email is required (password resets and sign-in codes are sent there).
-- * Without admin_password a random temporary password is generated and printed once. Either way the
--   admin must choose a new password at first sign-in. No password is ever stored in this file.
-- * Safe to re-run: nothing that already exists is changed or duplicated. If the login ID is already
--   used (in any company) that account is only made a platform admin; its password is left alone.
--
-- The Royal Group structure follows public information about the group's businesses (Cellcard, EZECOM,
-- CTN, Royal Railway, Phnom Penh SEZ, Koh Rong development). Adjust it afterwards in Organization > Units.

\set ON_ERROR_STOP on
\set QUIET on
SET client_min_messages = warning;

\if :{?admin_email}
\else
  \echo 'admin_email is required, e.g. -v admin_email=you@company.com'
  \quit
\endif
\if :{?admin_login}
\else
  \set admin_login superadmin
\endif
\if :{?admin_name}
\else
  \set admin_name 'Platform Admin'
\endif

CREATE EXTENSION IF NOT EXISTS pgcrypto;

\if :{?admin_password}
  \set generated_password false
\else
  -- 16 characters, with upper, lower, digit and symbol so it passes the password rules
  SELECT 'Co' || substr(translate(encode(gen_random_bytes(12), 'base64'), '+/=', 'xyz'), 1, 11) || '7!a' AS admin_password \gset
  \set generated_password true
\endif

SELECT EXISTS (SELECT 1 FROM users WHERE lower(login_id) = lower(:'admin_login'))
    OR EXISTS (SELECT 1 FROM auth_account WHERE lower(user_id) = lower(:'admin_login')) AS admin_existed \gset

BEGIN;

-- 1. Company --------------------------------------------------------------------------------------
INSERT INTO organization (id, name, code, status, address, contact_email, created_at, approved_at)
SELECT 'ORG_ROYALGROUP', 'Royal Group', 'ROYALG-1001', 'ACTIVE', 'Phnom Penh, Cambodia', :'admin_email', now(), now()
 WHERE NOT EXISTS (SELECT 1 FROM organization WHERE id = 'ORG_ROYALGROUP');

-- 2. Default work schedule (Mon-Fri 08:00-17:00, as the app creates it) ------------------------------
INSERT INTO work_hour_set (org_id, work_type)
SELECT 'ORG_ROYALGROUP', 'FULL_TIME'
 WHERE NOT EXISTS (SELECT 1 FROM work_hour_set WHERE org_id = 'ORG_ROYALGROUP' AND work_type = 'FULL_TIME');
INSERT INTO seting_hours (start_work_time, end_work_time, org_id, work_hour_set_id)
SELECT '08:00', '17:00', 'ORG_ROYALGROUP', w.id
  FROM work_hour_set w
 WHERE w.org_id = 'ORG_ROYALGROUP' AND w.work_type = 'FULL_TIME'
   AND NOT EXISTS (SELECT 1 FROM seting_hours WHERE org_id = 'ORG_ROYALGROUP');
UPDATE organization o SET default_hour_set_id = (SELECT min(id) FROM seting_hours WHERE org_id = o.id)
 WHERE o.id = 'ORG_ROYALGROUP' AND o.default_hour_set_id IS NULL;

-- 3. Organization units ------------------------------------------------------------------------------
CREATE TEMP TABLE seed_unit (code text, parent text, unit_type text, name text, description text, sort int) ON COMMIT DROP;
INSERT INTO seed_unit VALUES
  ('RG',              NULL,      'GROUP',      'Royal Group',                         'Group head office in Phnom Penh.', 0),

  ('RG-HQ',           'RG',      'DIVISION',   'Group Corporate Office',              'Shared services for all Royal Group companies.', 0),
  ('RG-HQ-EXEC',      'RG-HQ',   'DEPARTMENT', 'Executive Office',                    NULL, 0),
  ('RG-HQ-HR',        'RG-HQ',   'DEPARTMENT', 'Human Resources',                     NULL, 1),
  ('RG-HQ-FIN',       'RG-HQ',   'DEPARTMENT', 'Finance & Accounting',                NULL, 2),
  ('RG-HQ-LEGAL',     'RG-HQ',   'DEPARTMENT', 'Legal & Compliance',                  NULL, 3),
  ('RG-HQ-IT',        'RG-HQ',   'DEPARTMENT', 'Information Technology',              NULL, 4),
  ('RG-HQ-COMMS',     'RG-HQ',   'DEPARTMENT', 'Corporate Communications',            NULL, 5),

  ('RG-CELLCARD',     'RG',      'SUBSIDIARY', 'Cellcard (CamGSM Plc.)',              'Telecommunications: mobile network operator.', 1),
  ('RG-CELLCARD-NET', 'RG-CELLCARD', 'DEPARTMENT', 'Network Operations',              NULL, 0),
  ('RG-CELLCARD-SAL', 'RG-CELLCARD', 'DEPARTMENT', 'Sales & Distribution',            NULL, 1),
  ('RG-CELLCARD-MKT', 'RG-CELLCARD', 'DEPARTMENT', 'Marketing',                       NULL, 2),
  ('RG-CELLCARD-CC',  'RG-CELLCARD', 'DEPARTMENT', 'Customer Care',                   NULL, 3),

  ('RG-EZECOM',       'RG',      'SUBSIDIARY', 'EZECOM',                              'Telecommunications: internet and data services.', 2),
  ('RG-EZECOM-ENG',   'RG-EZECOM', 'DEPARTMENT', 'Network Engineering',               NULL, 0),
  ('RG-EZECOM-ENT',   'RG-EZECOM', 'DEPARTMENT', 'Enterprise Sales',                  NULL, 1),
  ('RG-EZECOM-SUP',   'RG-EZECOM', 'DEPARTMENT', 'Customer Support',                  NULL, 2),

  ('RG-CTN',          'RG',      'SUBSIDIARY', 'CTN (Cambodian Television Network)',  'Media: television broadcasting.', 3),
  ('RG-CTN-NEWS',     'RG-CTN',  'DEPARTMENT', 'News',                                NULL, 0),
  ('RG-CTN-PROD',     'RG-CTN',  'DEPARTMENT', 'Production',                          NULL, 1),
  ('RG-CTN-BCAST',    'RG-CTN',  'DEPARTMENT', 'Broadcast Engineering',               NULL, 2),
  ('RG-CTN-ADS',      'RG-CTN',  'DEPARTMENT', 'Advertising Sales',                   NULL, 3),

  ('RG-RAIL',         'RG',      'SUBSIDIARY', 'Royal Railway Cambodia',              'Transport: national railway operator, freight and logistics.', 4),
  ('RG-RAIL-OPS',     'RG-RAIL', 'DEPARTMENT', 'Rail Operations',                     NULL, 0),
  ('RG-RAIL-FRT',     'RG-RAIL', 'DEPARTMENT', 'Freight & Logistics',                 NULL, 1),
  ('RG-RAIL-MNT',     'RG-RAIL', 'DEPARTMENT', 'Track & Rolling Stock Maintenance',   NULL, 2),
  ('RG-RAIL-SAFE',    'RG-RAIL', 'DEPARTMENT', 'Safety & Security',                   NULL, 3),

  ('RG-SEZ',          'RG',      'SUBSIDIARY', 'Royal Group Phnom Penh SEZ',          'Property: special economic zone for manufacturers.', 5),
  ('RG-SEZ-INV',      'RG-SEZ',  'DEPARTMENT', 'Investor Services',                   NULL, 0),
  ('RG-SEZ-FAC',      'RG-SEZ',  'DEPARTMENT', 'Facilities & Utilities',              NULL, 1),

  ('RG-KOHRONG',      'RG',      'SUBSIDIARY', 'Royal Group Koh Rong Development',    'Hospitality: island resort development.', 6),
  ('RG-KOHRONG-FO',   'RG-KOHRONG', 'DEPARTMENT', 'Front Office',                     NULL, 0),
  ('RG-KOHRONG-FB',   'RG-KOHRONG', 'DEPARTMENT', 'Food & Beverage',                  NULL, 1),
  ('RG-KOHRONG-HK',   'RG-KOHRONG', 'DEPARTMENT', 'Housekeeping',                     NULL, 2);

INSERT INTO department (organization_id, department_code, parent_department_code, unit_type, name, description,
                        sort_order, active, created_at, updated_at)
SELECT 'ORG_ROYALGROUP', s.code, s.parent, s.unit_type, s.name, s.description, s.sort, true, now(), now()
  FROM seed_unit s
 WHERE NOT EXISTS (SELECT 1 FROM department d WHERE d.organization_id = 'ORG_ROYALGROUP' AND d.department_code = s.code);

UPDATE department c SET parent_id = p.id
  FROM department p
 WHERE c.organization_id = 'ORG_ROYALGROUP' AND p.organization_id = 'ORG_ROYALGROUP'
   AND c.parent_id IS NULL AND c.parent_department_code = p.department_code AND p.id <> c.id;

-- 4. Super admin (only when the login ID is not used yet) ---------------------------------------------
INSERT INTO users (login_id, name, full_name, email, position, active_status, available_checking, multi_devices,
                   job_type, hired_date, organization_id, department_id, default_work_hour_set_id)
SELECT :'admin_login', :'admin_name', :'admin_name', :'admin_email', 'HR Admin', 'Y', 'N', 'OFF', 'NON_SW', current_date,
       'ORG_ROYALGROUP',
       (SELECT id FROM department WHERE organization_id = 'ORG_ROYALGROUP' AND department_code = 'RG-HQ-HR'),
       (SELECT default_hour_set_id FROM organization WHERE id = 'ORG_ROYALGROUP')
 WHERE NOT :'admin_existed'::boolean;

INSERT INTO user_roles (user_id, role)
SELECT u.id, 'HR_ADMIN' FROM users u
 WHERE NOT :'admin_existed'::boolean AND u.login_id = :'admin_login' AND u.organization_id = 'ORG_ROYALGROUP';

INSERT INTO leave_balance (user_id, leave_type_id, year, balance_day)
SELECT u.id, t.id, extract(year FROM current_date)::int, coalesce(t.default_balance_day, 0)
  FROM users u CROSS JOIN leave_type t
 WHERE NOT :'admin_existed'::boolean AND u.login_id = :'admin_login' AND u.organization_id = 'ORG_ROYALGROUP';

INSERT INTO auth_account (user_id, org_id, full_name, email, phone_country_code, dept_code, dept_name, position,
                          password_hash, enabled, locked, failed_count, request_status, must_change_password,
                          platform_admin, created_at, updated_at)
SELECT :'admin_login', 'ORG_ROYALGROUP', :'admin_name', :'admin_email', '+855', 'RG-HQ-HR', 'Human Resources', 'HR Admin',
       crypt(:'admin_password', gen_salt('bf', 10)), true, false, 0, 'Y', true, true, now(), now()
 WHERE NOT :'admin_existed'::boolean;

-- An existing account with that login ID becomes (or stays) a platform admin; nothing else changes.
UPDATE auth_account SET platform_admin = true, updated_at = now()
 WHERE :'admin_existed'::boolean AND lower(user_id) = lower(:'admin_login') AND request_status = 'Y'
   AND platform_admin IS DISTINCT FROM true;

COMMIT;

\echo
\echo 'Royal Group is ready: company code ROYALG-1001.'
\if :admin_existed
  \echo 'Login ID' :admin_login 'already existed: it is now a platform admin; its password was not changed.'
\elif :generated_password
  \echo 'Super admin' :admin_login 'created. Temporary password (shown once, must be changed at first sign-in):'
  \echo '    ' :admin_password
\else
  \echo 'Super admin' :admin_login 'created with the password you gave (must be changed at first sign-in).'
\endif
\echo 'Restart the application so it adds the built-in roles and job levels for Royal Group.'
