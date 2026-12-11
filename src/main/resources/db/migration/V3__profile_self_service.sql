-- Employee self-service profile.
-- Contact details the employee keeps up to date themselves:
ALTER TABLE public.users ADD COLUMN IF NOT EXISTS address character varying(300);
ALTER TABLE public.users ADD COLUMN IF NOT EXISTS emergency_contact_name character varying(120);
ALTER TABLE public.users ADD COLUMN IF NOT EXISTS emergency_contact_phone character varying(40);

-- Personal details HR must confirm: one row per requested field change.
CREATE TABLE IF NOT EXISTS public.profile_change_request (
    id bigserial PRIMARY KEY,
    user_id bigint NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    field character varying(40) NOT NULL,
    old_value character varying(300),
    new_value character varying(300),
    note character varying(300),
    status character varying(20) NOT NULL
        CONSTRAINT profile_change_request_status_check CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'WITHDRAWN')),
    created_at timestamp(6) without time zone NOT NULL,
    decided_by_id bigint REFERENCES public.users(id) ON DELETE SET NULL,
    decided_at timestamp(6) without time zone,
    decision_note character varying(300)
);

CREATE INDEX IF NOT EXISTS profile_change_request_user_idx ON public.profile_change_request (user_id, status);
CREATE INDEX IF NOT EXISTS profile_change_request_status_idx ON public.profile_change_request (status, created_at);
