# CO-HR (HRMS)

Project facts, commands and the rules every change must follow: `.team/PROJECT.md`. Read it first.

## Software company team (only for `Company:` goals)
A team of 8 agents in `.claude/agents/` works like a software company:

| Role | Agent |
|---|---|
| Project Manager (leader) | `project-manager` |
| Product Manager | `product-manager` |
| Software Architect | `architect` |
| Backend Developer | `backend-dev` |
| Frontend Developer | `frontend-dev` |
| QA Engineer | `qa-engineer` |
| Code Reviewer | `code-reviewer` |
| DevOps Engineer | `devops-engineer` |

They talk on `.team/board.md` and track work in `.team/tasks.md`. Rules: `.team/PROTOCOL.md`. Documents go in `docs/`.

Outside the team there is also `security-reviewer`: a read-only security and code audit (findings only, no edits). Use it before a release or after changing routes, auth, database access or config.

### When to use it
Only when the user's message starts with `Company:` (for example `Company: add a Reject button for sign-up requests`).
Every other request is handled normally in this session, and you ask the user when a decision is theirs.

### How the main session runs it
1. Launch `project-manager` with the user's goal.
2. Read the `NEXT: <agent>: <task id>` line at the end of each agent's reply and launch that agent with the task id.
3. Two tasks that don't depend on each other (for example backend and frontend against an agreed API) may run in parallel.
4. Repeat until `project-manager` writes `## Done` on the board.
5. Give the user a short summary: what changed, how to run it, the `ASSUMPTION:` list and any `NEEDS HUMAN:` items.

### Questions during a `Company:` goal
- Don't stop to ask clarifying questions. Choose the most reasonable option, log it as `ASSUMPTION:` on the board, and continue.
- Stop only for `NEEDS HUMAN:` items: deleting data, running SQL on a database, spending money, pushing, merging, deploying, or anything that can't be undone.
