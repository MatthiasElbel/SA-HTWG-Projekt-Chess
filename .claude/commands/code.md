Implement the feature for ticket #$ARGUMENTS by fixing src/main/ until all tests pass.

Steps:
1. Read backlog.json and find ticket #$ARGUMENTS
2. Read the test files to understand what is expected
3. Read the affected source files
4. Run `sbt test` to see current failures
5. Fix src/main/ source files to make the tests pass
6. Repeat until `sbt test` is fully green
7. Run `sbt coverage test coverageReport` to verify coverage
8. Update backlog.json: set status to "done"
9. Run `python agents/backlog.py html` to update the HTML
10. Run `python agents/dashboard.py` to regenerate the full dashboard
11. Show a summary of all changes made

You may ONLY modify src/main/ — never touch src/test/.
