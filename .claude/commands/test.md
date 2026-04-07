Write comprehensive ScalaTest WordSpec tests for ticket #$ARGUMENTS from the backlog.

Steps:
1. Read backlog.json and find ticket #$ARGUMENTS
2. Read all affected source files listed in the ticket
3. Write WordSpec tests in src/test/scala/ that:
   - Cover every acceptance criterion from the ticket
   - Cover all edge cases and error paths
   - Aim for 100% statement coverage of the affected files
   - Use one `it("should ...")` per scenario
4. Run `sbt test` to verify the tests compile and run
5. Fix any compilation errors (never touch src/main/)
6. Update backlog.json: set status to "tests-written" and fill test_cases array with test names
7. Run `python agents/backlog.py html` to update the HTML
8. Show a summary of all written test cases

You may ONLY write to src/test/ — never modify src/main/.
