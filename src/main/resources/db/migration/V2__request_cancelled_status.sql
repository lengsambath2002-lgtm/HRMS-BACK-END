-- Employees can cancel their own leave / overtime requests before the final approval.
-- Leave statuses are stored as text, overtime status as its enum position (CANCELLED = 4).

ALTER TABLE public.leave DROP CONSTRAINT IF EXISTS leave_status_check;
ALTER TABLE public.leave ADD CONSTRAINT leave_status_check
    CHECK (status IN ('PENDING', 'ACCEPTED', 'REJECTED', 'REQUEST', 'CANCELLED'));

ALTER TABLE public.leave_history DROP CONSTRAINT IF EXISTS leave_history_current_status_check;
ALTER TABLE public.leave_history ADD CONSTRAINT leave_history_current_status_check
    CHECK (current_status IN ('PENDING', 'ACCEPTED', 'REJECTED', 'REQUEST', 'CANCELLED'));
ALTER TABLE public.leave_history DROP CONSTRAINT IF EXISTS leave_history_previous_status_check;
ALTER TABLE public.leave_history ADD CONSTRAINT leave_history_previous_status_check
    CHECK (previous_status IN ('PENDING', 'ACCEPTED', 'REJECTED', 'REQUEST', 'CANCELLED'));

ALTER TABLE public.overtime DROP CONSTRAINT IF EXISTS overtime_status_check;
ALTER TABLE public.overtime ADD CONSTRAINT overtime_status_check CHECK (status >= 0 AND status <= 4);

ALTER TABLE public.overtime_history DROP CONSTRAINT IF EXISTS overtime_history_current_status_check;
ALTER TABLE public.overtime_history ADD CONSTRAINT overtime_history_current_status_check
    CHECK (current_status IN ('PENDING', 'ACCEPTED', 'REJECTED', 'REQUEST', 'CANCELLED'));
ALTER TABLE public.overtime_history DROP CONSTRAINT IF EXISTS overtime_history_previous_status_check;
ALTER TABLE public.overtime_history ADD CONSTRAINT overtime_history_previous_status_check
    CHECK (previous_status IN ('PENDING', 'ACCEPTED', 'REJECTED', 'REQUEST', 'CANCELLED'));
