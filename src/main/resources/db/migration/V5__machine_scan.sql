-- Machine Scan: terminals the system reads over the network, and when it reads them.
ALTER TABLE public.attendance_machine ADD COLUMN IF NOT EXISTS address character varying(64);
ALTER TABLE public.attendance_machine ADD COLUMN IF NOT EXISTS port integer;

-- AUTO (default schedule) or CUSTOM; times "HH:mm,HH:mm"; days "MON,TUE,..."
ALTER TABLE public.organization ADD COLUMN IF NOT EXISTS machine_sync_mode character varying(10);
ALTER TABLE public.organization ADD COLUMN IF NOT EXISTS machine_sync_times character varying(200);
ALTER TABLE public.organization ADD COLUMN IF NOT EXISTS machine_sync_days character varying(40);
