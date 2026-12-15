-- Request forms: HR builds forms (attendance correction, allowance, sport, trip, ...) that employees fill in
-- and approvers decide on. Leave and overtime keep their own tables.

-- a form HR made; fields_json is the list of fields: [{key, label, type, required, options, currency, help}]
CREATE TABLE IF NOT EXISTS public.request_form (
    id bigserial PRIMARY KEY,
    org_id character varying(64) NOT NULL,
    name character varying(120) NOT NULL,
    description text,
    icon character varying(40),
    color character varying(16),
    kind character varying(30) NOT NULL DEFAULT 'CUSTOM', -- CUSTOM | ATTENDANCE_CORRECTION
    fields_json text NOT NULL,
    active boolean NOT NULL DEFAULT true,
    sort_order integer NOT NULL DEFAULT 0,
    created_at timestamp(6) without time zone,
    updated_at timestamp(6) without time zone
);
CREATE INDEX IF NOT EXISTS request_form_org_idx ON public.request_form (org_id, sort_order);

-- one filled-in form; the form's name, kind and fields are copied in, so editing the form later never
-- changes what was sent
CREATE TABLE IF NOT EXISTS public.form_request (
    id bigserial PRIMARY KEY,
    org_id character varying(64) NOT NULL,
    form_id bigint REFERENCES public.request_form(id) ON DELETE SET NULL,
    form_name character varying(120) NOT NULL,
    form_kind character varying(30) NOT NULL,
    form_color character varying(16),
    fields_json text NOT NULL,
    values_json text NOT NULL,
    user_id bigint NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    status character varying(20) NOT NULL, -- PENDING | IN_APPROVAL | APPROVED | REJECTED | CANCELLED
    submitted_at timestamp(6) without time zone NOT NULL,
    decided_at timestamp(6) without time zone,
    decided_by_id bigint REFERENCES public.users(id) ON DELETE SET NULL,
    decision_note text,
    applied_note text
);
CREATE INDEX IF NOT EXISTS form_request_org_idx ON public.form_request (org_id, status, submitted_at);
CREATE INDEX IF NOT EXISTS form_request_user_idx ON public.form_request (user_id, submitted_at);

-- who approves, level 1 first; decision is null until they decide
CREATE TABLE IF NOT EXISTS public.form_request_step (
    id bigserial PRIMARY KEY,
    request_id bigint NOT NULL REFERENCES public.form_request(id) ON DELETE CASCADE,
    level integer NOT NULL,
    approver_id bigint NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    decision character varying(10), -- APPROVED | REJECTED
    comment text,
    decided_at timestamp(6) without time zone
);
CREATE INDEX IF NOT EXISTS form_request_step_request_idx ON public.form_request_step (request_id, level);
CREATE INDEX IF NOT EXISTS form_request_step_approver_idx ON public.form_request_step (approver_id);
