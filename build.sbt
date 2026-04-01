name := "chess-game"
version := "0.1.0"
scalaVersion := "3.3.3"

libraryDependencies ++= Seq(
  "org.scala-lang.modules" %% "scala-parser-combinators" % "2.3.0",
  "org.scala-lang.modules" %% "scala-swing" % "3.0.0"
)

scalacOptions ++= Seq(
  "-deprecation",
  "-feature"
)

fork := true
