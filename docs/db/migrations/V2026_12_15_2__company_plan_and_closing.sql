-- Same as src/main/resources/db/migration/V14__company_plan_and_closing.sql. Safe to re-run.
-- Plans and limits per company, and closing a company (data kept for a retention period, then anonymised).
ALTER TABLE public.organization ADD COLUMN IF NOT EXISTS plan varchar(20);
ALTER TABLE public.organization ADD COLUMN IF NOT EXISTS employee_limit integer;
ALTER TABLE public.organization ADD COLUMN IF NOT EXISTS trial_ends_at date;
ALTER TABLE public.organization ADD COLUMN IF NOT EXISTS closed_at timestamp;
ALTER TABLE public.organization ADD COLUMN IF NOT EXISTS data_deleted_at timestamp;
