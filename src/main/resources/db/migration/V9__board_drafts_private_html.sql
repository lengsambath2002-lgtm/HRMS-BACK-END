-- Board posts: formatted content (HTML, cleaned on save), drafts only their writer sees, and private questions
-- only their writer and HR see.
ALTER TABLE public.announcements ADD COLUMN IF NOT EXISTS content_format character varying(10) NOT NULL DEFAULT 'TEXT';
ALTER TABLE public.announcements ADD COLUMN IF NOT EXISTS is_draft boolean NOT NULL DEFAULT false;
ALTER TABLE public.announcements ADD COLUMN IF NOT EXISTS is_private boolean NOT NULL DEFAULT false;
