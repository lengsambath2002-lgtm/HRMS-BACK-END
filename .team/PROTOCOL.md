# Company Communication Protocol

All agents talk through files in `.team/`. The board is the company chat room.

**Before any task, read `.team/PROJECT.md`**: the HRMS stack, run/test commands and the rules every change must follow (company isolation, no secrets in logs, EN + KM text, branch-only git).

| File | Purpose |
|---|---|
| `.team/board.md` | Message log. Append only, never delete old messages. |
| `.team/tasks.md` | Sprint task list with owner, status and dependencies. |
| `.team/notes/` | Longer working notes, one file per task. |
| `docs/` | Project documents: requirements, architecture, test plan, deployment, release notes. |

## Message format (append at the bottom of `board.md`)

```
### [YYYY-MM-DD HH:MM] <from> → <to>
<message>
```

`<to>` is a role name (`project-manager`, `product-manager`, `architect`, `backend-dev`, `frontend-dev`, `qa-engineer`, `code-reviewer`, `devops-engineer`) or `all`.

## Tags
| Tag | Used by | Meaning |
|---|---|---|
| `ASSUMPTION:` | anyone | a decision made without asking the user |
| `BLOCKED:` | anyone | can't continue; say why and who can unblock |
| `BUG:` | qa-engineer | defect found; steps / expected / actual |
| `QA PASSED:` | qa-engineer | all acceptance criteria pass |
| `CHANGES:` | code-reviewer | fixes required before approval |
| `APPROVED:` | code-reviewer | task accepted |
| `NEEDS HUMAN:` | anyone | the only time the user is involved: deleting data, running SQL on a database, spending money, push/merge/deploy, anything irreversible |

## Hand-off
Every agent ends its reply with one line:
```
NEXT: <agent>: <task id>
```
The main session launches that agent next. The cycle ends when `project-manager` writes `## Done` on the board.

## Task status
`todo` → `doing` → `done` (or `blocked`)

## Flow
```
project-manager → product-manager → architect → project-manager
   → backend-dev → frontend-dev → qa-engineer ──BUG──→ developer
                                     │
                                 QA PASSED
                                     ↓
                               code-reviewer ──CHANGES──→ developer
                                     │
                                  APPROVED
                                     ↓
                devops-engineer (if needed) → project-manager → Done
```
