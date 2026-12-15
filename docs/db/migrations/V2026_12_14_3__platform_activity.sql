-- Same as src/main/resources/db/migration/V11__platform_activity.sql. Safe to re-run.
-- The platform activity record (who approved, suspended, edited or reset what, and why).
CREATE TABLE IF NOT EXISTS public.platform_activity (
    id              bigserial    PRIMARY KEY,
    org_id          varchar(64)  NOT NULL,
    action          varchar(40)  NOT NULL,
    actor_user_id   varchar(100),
    actor_org_id    varchar(64),
    actor_name      varchar(200),
    target_user_id  varchar(100),
    reason          varchar(1000),
    detail          varchar(2000),
    created_at      timestamp    NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS ix_platform_activity_org_time ON public.platform_activity (org_id, created_at DESC);
CREATE INDEX IF NOT EXISTS ix_platform_activity_time ON public.platform_activity (created_at DESC);
