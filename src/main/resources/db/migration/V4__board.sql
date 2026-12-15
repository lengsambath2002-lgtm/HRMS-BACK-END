-- Board: announcements get a category, and employees can comment, react and are counted as readers.
ALTER TABLE public.announcements ADD COLUMN IF NOT EXISTS category character varying(20);

CREATE TABLE IF NOT EXISTS public.board_comments (
    id bigserial PRIMARY KEY,
    post_id bigint NOT NULL REFERENCES public.announcements(id) ON DELETE CASCADE,
    user_id bigint NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    content text NOT NULL,
    created_at timestamp(6) without time zone NOT NULL
);
CREATE INDEX IF NOT EXISTS board_comments_post_idx ON public.board_comments (post_id, created_at);

-- one row per person and reaction type (LIKE, LOVE, CELEBRATE, THANKS, WOW)
CREATE TABLE IF NOT EXISTS public.board_reactions (
    id bigserial PRIMARY KEY,
    post_id bigint NOT NULL REFERENCES public.announcements(id) ON DELETE CASCADE,
    user_id bigint NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    type character varying(20) NOT NULL,
    created_at timestamp(6) without time zone NOT NULL,
    CONSTRAINT board_reactions_once UNIQUE (post_id, user_id, type)
);

-- first time each person opened a post
CREATE TABLE IF NOT EXISTS public.board_reads (
    id bigserial PRIMARY KEY,
    post_id bigint NOT NULL REFERENCES public.announcements(id) ON DELETE CASCADE,
    user_id bigint NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    read_at timestamp(6) without time zone NOT NULL,
    CONSTRAINT board_reads_once UNIQUE (post_id, user_id)
);
