Analyze the chess game codebase and create a structured backlog ticket for this feature request: $ARGUMENTS

Steps:
1. Read the relevant source files in src/main/scala to understand where this feature fits
2. Check backlog.json for duplicates (read the file)
3. Create a new ticket by running: `python agents/backlog.py add "<title>" "<description>"`
4. Then update the ticket in backlog.json directly with:
   - Clear acceptance criteria (testable, specific)
   - Affected files (which src/main/ files need to change)
   - Implementation notes for the CodeAgent
   - Edge cases for the TestAgent
5. Run `python agents/backlog.py html` to regenerate backlog.html
6. Show the created ticket as a summary

The ticket should be detailed enough that TestAgent can derive tests and CodeAgent can implement without further clarification.
