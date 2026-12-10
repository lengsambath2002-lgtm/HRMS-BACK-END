-- Organization & HR hierarchy module (PostgreSQL).
--
-- In development Hibernate (ddl-auto=update) creates these tables and OrgBootstrap fills them at
-- startup. In production, run this script before deploying the new version, then start the app:
-- OrgBootstrap links unit parents, seeds job levels / career grades / organization roles per
-- company and gives every employee a starting assignment. Every statement is safe to re-run.

BEGIN;

-- 1. Units: the existing department table becomes the organization unit tree --------------------
ALTER TABLE department ADD COLUMN IF NOT EXISTS unit_type    varchar(20);
ALTER TABLE department ADD COLUMN IF NOT EXISTS parent_id    bigint REFERENCES department(id);
ALTER TABLE department ADD COLUMN IF NOT EXISTS head_user_id bigint;
ALTER TABLE department ADD COLUMN IF NOT EXISTS sort_order   integer;
ALTER TABLE department ADD COLUMN IF NOT EXISTS active       boolean;
ALTER TABLE department ADD COLUMN IF NOT EXISTS description  varchar(500);
ALTER TABLE department ADD COLUMN IF NOT EXISTS created_at   timestamp;
ALTER TABLE department ADD COLUMN IF NOT EXISTS updated_at   timestamp;
UPDATE department SET unit_type = 'DEPARTMENT' WHERE unit_type IS NULL;
UPDATE department SET active = true WHERE active IS NULL;
UPDATE department SET sort_order = 0 WHERE sort_order IS NULL;
CREATE INDEX IF NOT EXISTS ix_department_org_parent ON department (organization_id, parent_id);

-- Old text links become real parent links (same company, not itself).
UPDATE department c SET parent_id = p.id
  FROM department p
 WHERE c.parent_id IS NULL
   AND c.parent_department_code IS NOT NULL
   AND p.department_code = c.parent_department_code
   AND p.organization_id = c.organization_id
   AND p.id <> c.id;

-- 2. Job catalog ---------------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS org_job_level (
    id          bigserial PRIMARY KEY,
    org_id      varchar(64)  NOT NULL,
    code        varchar(40)  NOT NULL,
    name        varchar(80)  NOT NULL,
    sort_rank   integer      NOT NULL,
    managerial  boolean      NOT NULL DEFAULT false,
    active      boolean      NOT NULL DEFAULT true
);
CREATE INDEX IF NOT EXISTS ix_job_level_org ON org_job_level (org_id);

CREATE TABLE IF NOT EXISTS org_career_grade (
    id          bigserial PRIMARY KEY,
    org_id      varchar(64)  NOT NULL,
    code        varchar(40)  NOT NULL,
    name        varchar(80)  NOT NULL,
    track       varchar(20)  NOT NULL,            -- MANAGEMENT | INDIVIDUAL
    sort_rank   integer      NOT NULL,
    active      boolean      NOT NULL DEFAULT true
);
CREATE INDEX IF NOT EXISTS ix_career_grade_org ON org_career_grade (org_id);

CREATE TABLE IF NOT EXISTS org_job_position (
    id                      bigserial PRIMARY KEY,
    org_id                  varchar(64)  NOT NULL,
    code                    varchar(40)  NOT NULL,
    title                   varchar(120) NOT NULL,
    unit_id                 bigint REFERENCES department(id),
    job_level_id            bigint REFERENCES org_job_level(id),
    career_grade_id         bigint REFERENCES org_career_grade(id),
    reports_to_position_id  bigint REFERENCES org_job_position(id),
    headcount               integer      NOT NULL DEFAULT 1,
    description             varchar(500),
    active                  boolean      NOT NULL DEFAULT true,
    created_at              timestamp,
    updated_at              timestamp
);
CREATE INDEX IF NOT EXISTS ix_job_position_org  ON org_job_position (org_id);
CREATE INDEX IF NOT EXISTS ix_job_position_unit ON org_job_position (unit_id);

-- 3. Employee assignments (history of transfers, promotions, extra assignments) ------------------
CREATE TABLE IF NOT EXISTS org_employee_assignment (
    id                    bigserial PRIMARY KEY,
    org_id                varchar(64) NOT NULL,
    user_id               bigint      NOT NULL REFERENCES users(id),
    unit_id               bigint REFERENCES department(id),
    position_id           bigint REFERENCES org_job_position(id),
    job_level_id          bigint REFERENCES org_job_level(id),
    career_grade_id       bigint REFERENCES org_career_grade(id),
    reporting_manager_id  bigint REFERENCES users(id),
    employment_type       varchar(20),        -- FULL_TIME | PART_TIME | CONTRACT | INTERN | TEMPORARY
    start_date            date        NOT NULL,
    end_date              date,               -- null = still current
    is_primary            boolean     NOT NULL,
    change_type           varchar(20),        -- HIRE | TRANSFER | PROMOTION | DEMOTION | REASSIGNMENT | ADDITIONAL | UPDATE | END
    reason                varchar(500),
    created_by            bigint,
    created_at            timestamp
);
CREATE INDEX IF NOT EXISTS ix_assignment_org_user ON org_employee_assignment (org_id, user_id);
CREATE INDEX IF NOT EXISTS ix_assignment_unit     ON org_employee_assignment (unit_id);
CREATE INDEX IF NOT EXISTS ix_assignment_position ON org_employee_assignment (position_id);

-- 4. Approval workflows and delegations ----------------------------------------------------------
CREATE TABLE IF NOT EXISTS org_approval_workflow (
    id            bigserial PRIMARY KEY,
    org_id        varchar(64)  NOT NULL,
    name          varchar(120) NOT NULL,
    request_type  varchar(20)  NOT NULL,      -- LEAVE | OVERTIME | ATTENDANCE | HR_REQUEST
    unit_id       bigint REFERENCES department(id),   -- null = company default
    active        boolean      NOT NULL DEFAULT true,
    created_at    timestamp,
    updated_at    timestamp
);
CREATE INDEX IF NOT EXISTS ix_workflow_org_type ON org_approval_workflow (org_id, request_type);

CREATE TABLE IF NOT EXISTS org_approval_step (
    id                bigserial PRIMARY KEY,
    workflow_id       bigint      NOT NULL REFERENCES org_approval_workflow(id) ON DELETE CASCADE,
    level             integer     NOT NULL,
    approver_type     varchar(30) NOT NULL,   -- REPORTING_MANAGER | UNIT_HEAD | PARENT_UNIT_HEAD | UNIT_TYPE_HEAD | HR_ADMIN | SPECIFIC_USER
    approver_user_id  bigint,
    unit_type         varchar(20)
);

CREATE TABLE IF NOT EXISTS org_approval_delegation (
    id            bigserial PRIMARY KEY,
    org_id        varchar(64) NOT NULL,
    delegator_id  bigint      NOT NULL REFERENCES users(id),
    delegate_id   bigint      NOT NULL REFERENCES users(id),
    start_date    date        NOT NULL,
    end_date      date        NOT NULL,
    request_type  varchar(20),                -- null = all request types
    reason        varchar(300),
    active        boolean     NOT NULL DEFAULT true,
    created_at    timestamp
);
CREATE INDEX IF NOT EXISTS ix_delegation_org_delegator ON org_approval_delegation (org_id, delegator_id);

-- 5. Audit trail ---------------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS org_change_log (
    id              bigserial PRIMARY KEY,
    org_id          varchar(64)  NOT NULL,
    entity_type     varchar(40)  NOT NULL,
    entity_id       bigint,
    action          varchar(40)  NOT NULL,
    detail          varchar(2000),
    actor_user_id   bigint,
    created_at      timestamp
);
CREATE INDEX IF NOT EXISTS ix_org_change_org_time ON org_change_log (org_id, created_at);
CREATE INDEX IF NOT EXISTS ix_org_change_entity   ON org_change_log (entity_type, entity_id);

-- 6. Role scope ----------------------------------------------------------------------------------
ALTER TABLE company_role ADD COLUMN IF NOT EXISTS data_scope varchar(20);   -- COMPANY | UNIT_TREE | OWN_UNIT | SELF

COMMIT;
