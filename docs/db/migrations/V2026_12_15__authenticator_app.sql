-- Same as src/main/resources/db/migration/V13__authenticator_app.sql. Safe to re-run.
-- Authenticator app (TOTP) for the second sign-in step: the secret is stored encrypted by the app.
ALTER TABLE public.auth_account ADD COLUMN IF NOT EXISTS totp_secret varchar(255);
ALTER TABLE public.auth_account ADD COLUMN IF NOT EXISTS totp_pending_secret varchar(255);
ALTER TABLE public.auth_account ADD COLUMN IF NOT EXISTS totp_last_step bigint;
