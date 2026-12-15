-- Must-read posts: employees confirm they have read them; HR sees who has and reminds the rest.
ALTER TABLE public.announcements ADD COLUMN IF NOT EXISTS must_read boolean NOT NULL DEFAULT false;
ALTER TABLE public.announcements ADD COLUMN IF NOT EXISTS reminded_at timestamp(6) without time zone;

-- "I have read this", once per person and post
CREATE TABLE IF NOT EXISTS public.board_acks (
    id bigserial PRIMARY KEY,
    post_id bigint NOT NULL REFERENCES public.announcements(id) ON DELETE CASCADE,
    user_id bigint NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    acked_at timestamp(6) without time zone NOT NULL,
    CONSTRAINT board_acks_once UNIQUE (post_id, user_id)
);
