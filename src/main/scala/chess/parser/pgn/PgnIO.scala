package chess.parser.pgn

import scala.util.Try
import java.nio.file.{Files, Paths}

// File I/O helpers for PGN (and FEN) files.
// All operations wrapped in Try — no raw exceptions bubble to the caller. [MONAD]
object PgnIO:

  def readFile(path: String): Try[String] = // [MONAD]
    Try {
      val p = Paths.get(path)
      if Files.isDirectory(p) then
        throw java.io.IOException(s"Path is a directory, not a file: $path")
      Files.readString(p)
    }

  def writeFile(path: String, content: String): Try[Unit] = // [MONAD]
    Try {
      Files.writeString(Paths.get(path), content)
      ()
    }
