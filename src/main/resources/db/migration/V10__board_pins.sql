-- Boards each person pinned to the top of their own board list.
CREATE TABLE IF NOT EXISTS public.board_pins (
    id         bigserial PRIMARY KEY,
    board_id   bigint    NOT NULL REFERENCES public.boards (id) ON DELETE CASCADE,
    user_id    bigint    NOT NULL REFERENCES public.users (id) ON DELETE CASCADE,
    pinned_at  timestamp NOT NULL DEFAULT now(),
    CONSTRAINT uq_board_pins UNIQUE (board_id, user_id)
);
CREATE INDEX IF NOT EXISTS idx_board_pins_user ON public.board_pins (user_id);
