-- Boards: a company has several boards (e.g. General, HR News); every post belongs to one.
-- Each board has its own settings: shown to employees or not, who can post, comments and reactions on or off.
CREATE TABLE IF NOT EXISTS public.boards (
    id bigserial PRIMARY KEY,
    org_id character varying(255) NOT NULL REFERENCES public.organization(id) ON DELETE CASCADE,
    name character varying(60) NOT NULL,
    description character varying(300),
    color character varying(7) NOT NULL DEFAULT '#596AF4',
    sort_order integer NOT NULL DEFAULT 0,
    is_active boolean NOT NULL DEFAULT true,
    -- MANAGERS: only HR / "board.manage"; EVERYONE: every employee can post
    who_can_post character varying(20) NOT NULL DEFAULT 'MANAGERS',
    allow_comments boolean NOT NULL DEFAULT true,
    allow_reactions boolean NOT NULL DEFAULT true,
    created_at timestamp(6) without time zone NOT NULL DEFAULT now(),
    updated_at timestamp(6) without time zone
);
CREATE INDEX IF NOT EXISTS boards_org_idx ON public.boards (org_id, sort_order);

ALTER TABLE public.announcements ADD COLUMN IF NOT EXISTS board_id bigint
    REFERENCES public.boards(id) ON DELETE SET NULL;
CREATE INDEX IF NOT EXISTS announcements_board_idx ON public.announcements (board_id);

-- Boards replace the fixed categories. Each company's existing posts move to a board named after the category
-- they had (posts without one: "General"). Companies without posts start with no boards; HR adds them.
INSERT INTO public.boards (org_id, name, color, sort_order)
SELECT c.organization_id, c.name, c.color, c.ord
FROM (
    SELECT DISTINCT a.organization_id,
        CASE COALESCE(a.category, 'GENERAL')
            WHEN 'NEWS' THEN 'News' WHEN 'POLICY' THEN 'Policy' WHEN 'EVENT' THEN 'Event'
            WHEN 'HOLIDAY' THEN 'Holiday' ELSE 'General' END AS name,
        CASE COALESCE(a.category, 'GENERAL')
            WHEN 'NEWS' THEN '#4338CA' WHEN 'POLICY' THEN '#047857' WHEN 'EVENT' THEN '#C2410C'
            WHEN 'HOLIDAY' THEN '#B91C1C' ELSE '#475569' END AS color,
        CASE COALESCE(a.category, 'GENERAL')
            WHEN 'NEWS' THEN 1 WHEN 'POLICY' THEN 2 WHEN 'EVENT' THEN 3 WHEN 'HOLIDAY' THEN 4 ELSE 0 END AS ord
    FROM public.announcements a
) c
WHERE NOT EXISTS (SELECT 1 FROM public.boards b WHERE b.org_id = c.organization_id AND lower(b.name) = lower(c.name));

UPDATE public.announcements a
SET board_id = (
    SELECT b.id FROM public.boards b
    WHERE b.org_id = a.organization_id
      AND lower(b.name) = CASE COALESCE(a.category, 'GENERAL')
            WHEN 'NEWS' THEN 'news' WHEN 'POLICY' THEN 'policy' WHEN 'EVENT' THEN 'event'
            WHEN 'HOLIDAY' THEN 'holiday' ELSE 'general' END
    ORDER BY b.id LIMIT 1)
WHERE a.board_id IS NULL;
