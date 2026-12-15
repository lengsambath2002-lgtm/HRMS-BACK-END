-- Same as src/main/resources/db/migration/V15__company_info.sql. Safe to re-run.
-- Company information that HR keeps up to date: tax ID, HR contact and the company seal.
ALTER TABLE public.organization ADD COLUMN IF NOT EXISTS tax_id varchar(40);
ALTER TABLE public.organization ADD COLUMN IF NOT EXISTS hr_contact_name varchar(150);
ALTER TABLE public.organization ADD COLUMN IF NOT EXISTS hr_contact_title varchar(150);
ALTER TABLE public.organization ADD COLUMN IF NOT EXISTS hr_contact_phone varchar(40);
ALTER TABLE public.organization ADD COLUMN IF NOT EXISTS hr_contact_email varchar(150);
ALTER TABLE public.organization ADD COLUMN IF NOT EXISTS seal text;
CREATE UNIQUE INDEX IF NOT EXISTS ux_organization_tax_id ON public.organization (tax_id) WHERE tax_id IS NOT NULL;
