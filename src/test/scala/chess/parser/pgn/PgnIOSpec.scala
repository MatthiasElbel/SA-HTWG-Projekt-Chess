package chess.parser.pgn

import org.scalatest.wordspec.AnyWordSpec
import org.scalatest.matchers.should.Matchers
import java.io.File
import java.nio.file.Files

class PgnIOSpec extends AnyWordSpec with Matchers:

  "PgnIO.readFile" should {

    "return Success with the file content for an existing file" in {
      val tmp = File.createTempFile("pgn-read-test", ".pgn")
      tmp.deleteOnExit()
      Files.writeString(tmp.toPath, "[Event \"Test\"]\n\n*")
      val result = PgnIO.readFile(tmp.getAbsolutePath)
      result.isSuccess shouldBe true
      result.get shouldBe "[Event \"Test\"]\n\n*"
    }

    "return Success and read multi-line content correctly" in {
      val tmp = File.createTempFile("pgn-multi-test", ".pgn")
      tmp.deleteOnExit()
      val content = "[Event \"X\"]\n[Result \"*\"]\n\n1. e4 e5 *"
      Files.writeString(tmp.toPath, content)
      val result = PgnIO.readFile(tmp.getAbsolutePath)
      result.isSuccess shouldBe true
      result.get shouldBe content
    }

    "return Failure for a non-existent file path" in {
      val result = PgnIO.readFile("/does/not/exist/game.pgn")
      result.isFailure shouldBe true
    }

    "return Failure for a directory path instead of a file" in {
      val dir = System.getProperty("java.io.tmpdir")
      val result = PgnIO.readFile(dir)
      result.isFailure shouldBe true
    }
  }

  "PgnIO.writeFile" should {

    "write content to a temp file and read it back correctly" in {
      val tmp = File.createTempFile("pgn-write-test", ".pgn")
      tmp.deleteOnExit()
      val content = "[Event \"Write Test\"]\n[Result \"*\"]\n\n1. d4 d5 *"
      val writeResult = PgnIO.writeFile(tmp.getAbsolutePath, content)
      writeResult.isSuccess shouldBe true
      Files.readString(tmp.toPath) shouldBe content
    }

    "overwrite existing file content" in {
      val tmp = File.createTempFile("pgn-overwrite-test", ".pgn")
      tmp.deleteOnExit()
      Files.writeString(tmp.toPath, "old content")
      PgnIO.writeFile(tmp.getAbsolutePath, "new content")
      Files.readString(tmp.toPath) shouldBe "new content"
    }

    "return Failure for a path inside a non-existent directory" in {
      val result = PgnIO.writeFile("/does/not/exist/game.pgn", "content")
      result.isFailure shouldBe true
    }

    "write an empty string without error" in {
      val tmp = File.createTempFile("pgn-empty-test", ".pgn")
      tmp.deleteOnExit()
      val result = PgnIO.writeFile(tmp.getAbsolutePath, "")
      result.isSuccess shouldBe true
      Files.readString(tmp.toPath) shouldBe ""
    }
  }
