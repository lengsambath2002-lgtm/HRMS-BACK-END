# AI Software Development Company for Claude Code

Eight agents that work together like a software company, talking through a shared board in your project.

```
                 project-manager (leader)
                         │
     ┌──────────┬────────┼─────────┬──────────┬─────────────┐
 product-   architect  backend-  frontend-  qa-engineer  devops-
 manager                 dev       dev          │        engineer
                                           code-reviewer
```

## Install
Unzip into the root of your project. You'll get:

```
.claude/agents/   8 role agents
.team/            board.md, tasks.md, PROTOCOL.md, notes/
docs/             requirements, architecture, test plan... (written by the team)
CLAUDE.md         tells Claude Code how to run the company
```

If you already have a `CLAUDE.md`, paste this one's content into yours.

## Use
Open Claude Code in the project and give it a goal:

```
Company: build a to-do app with login, a REST API and a React frontend.
```

The project manager plans the sprint, then product → architecture → backend/frontend → QA → code review → DevOps take turns. Open `.team/board.md` at any time to read their conversation.

## Why it doesn't ask you
- Every agent has a "never ask the user" rule and logs its decisions as `ASSUMPTION:` on the board.
- The only thing that comes back to you is `NEEDS HUMAN:`: deleting data, spending money, production deploys, or anything that can't be undone.

Claude Code may still show its own permission pop-ups for edits and commands. You choose how much to allow, in Claude Code's `/permissions` menu or in your own `.claude/settings.json`.
