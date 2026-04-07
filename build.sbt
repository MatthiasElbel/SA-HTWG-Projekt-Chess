name := "chess-game"
version := "0.1.0"
scalaVersion := "3.3.3"

libraryDependencies ++= Seq(
  "org.scala-lang.modules" %% "scala-parser-combinators" % "2.3.0",
  "org.scala-lang.modules" %% "scala-swing" % "3.0.0",
  "org.scalatest" %% "scalatest" % "3.2.18" % Test,
  "com.vladsch.flexmark" % "flexmark-all" % "0.64.8" % Test,
  "com.lihaoyi" %% "fastparse" % "3.0.2"
)

// Coverage: run via `sbt "set coverageEnabled := true" test coverageReport`
// Note: overall % is dragged down by Swing/stdin views (not unit-testable) and
// fastparse macro expansion (949/1338 synthetic stmts for ~70 LOC each).
// Parser-layer coverage: Combinator 100%, Regex 92-100%, FenSerializer 98%, PengSerializer 94%.
coverageEnabled          := false
coverageHighlighting     := true
coverageMinimumStmtTotal := 80
coverageFailOnMinimum    := false

// Test reporting: JUnit XML (for dashboard) + HTML (for humans)
testOptions += Tests.Argument(
  TestFrameworks.ScalaTest,
  "-u", "target/test-reports",        // JUnit XML → parsed by dashboard.py
  "-h", "target/test-reports/html",   // HTML report
  "-oDS"                               // console: durations + summary
)

scalacOptions ++= Seq(
  "-deprecation",
  "-feature"
)

fork         := false   // tests stay in-process (faster, coverage works)
run / fork   := true    // GUI needs its own JVM so Swing EDT keeps the process alive
