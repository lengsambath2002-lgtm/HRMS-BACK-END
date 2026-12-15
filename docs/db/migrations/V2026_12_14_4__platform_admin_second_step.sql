-- Same as src/main/resources/db/migration/V12__platform_admin_second_step.sql. Safe to re-run.
-- Platform admins sign in with their password and then an emailed code. After a correct password the
-- code may be used until this time (a few minutes); an emailed code alone does not sign them in.
ALTER TABLE public.auth_account ADD COLUMN IF NOT EXISTS second_step_until timestamp;
