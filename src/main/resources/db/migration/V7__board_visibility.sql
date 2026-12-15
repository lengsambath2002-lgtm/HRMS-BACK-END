-- Board visibility: PUBLIC (everyone in the company) or PRIVATE (only invited departments and people; HR always).
ALTER TABLE public.boards ADD COLUMN IF NOT EXISTS visibility character varying(10) NOT NULL DEFAULT 'PUBLIC';

-- who is invited to a private board: a department (with its sub-units) or one person
CREATE TABLE IF NOT EXISTS public.board_members (
    id bigserial PRIMARY KEY,
    board_id bigint NOT NULL REFERENCES public.boards(id) ON DELETE CASCADE,
    member_type character varying(12) NOT NULL, -- DEPARTMENT | USER
    member_id bigint NOT NULL,
    CONSTRAINT board_members_once UNIQUE (board_id, member_type, member_id)
);
CREATE INDEX IF NOT EXISTS board_members_board_idx ON public.board_members (board_id);
