# Contributing

1. Open an issue first if the change is large.
2. Set up the project as described in the [README](README.md#development).
3. Keep the change small and focused, and match the style around it.
4. Add a test for every bug you fix.
5. Run the [tests](README.md#testing) for each part you touched. CI runs all of them.

A few project rules:

- Never edit a migration that has been released. Add a new one in `backend/src/main/resources/db/migration`.
- If an accuracy score changes on purpose, run `eval/run.sh --update-baseline` and explain why.
- Interface colours, spacing and motion come from the tokens described in [frontend/DESIGN.md](frontend/DESIGN.md).
- If you change how a page looks, retake the screenshots with `npm run screenshots` in `frontend`.
- Never commit secrets or real financial data.
