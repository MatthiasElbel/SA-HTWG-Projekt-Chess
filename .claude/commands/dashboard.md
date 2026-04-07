Generate the full test and coverage dashboard.

Run these commands in order:
1. `sbt coverage test coverageReport` — run tests with coverage instrumentation
2. `python agents/dashboard.py` — generate target/dashboard/index.html
3. `python agents/backlog.py html` — regenerate target/backlog.html

Then show:
- Total tests: passed / failed / skipped
- Coverage percentage
- Links to the generated files:
  - target/dashboard/index.html  (tests + coverage)
  - target/backlog.html           (ticket overview)
