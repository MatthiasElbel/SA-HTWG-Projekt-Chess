package chess.parser

import org.scalatest.wordspec.AnyWordSpec
import org.scalatest.matchers.should.Matchers
import chess.model.Board
import chess.parser.fen.*
import chess.parser.peng.*

class BoardParserFactorySpec extends AnyWordSpec with Matchers:

  // ── Factory produces correct parser types ────────────────────────────────

  "BoardParserFactory.create" should {

    "return CombinatorFenParser for (FEN, Combinator)" in {
      val p = BoardParserFactory.create(NotationFormat.FEN)(ParserType.Combinator)
      p shouldBe a[CombinatorFenParser]
    }

    "return FastParseFenParser for (FEN, FastParse)" in {
      val p = BoardParserFactory.create(NotationFormat.FEN)(ParserType.FastParse)
      p shouldBe a[FastParseFenParser]
    }

    "return RegexFenParser for (FEN, Regex)" in {
      val p = BoardParserFactory.create(NotationFormat.FEN)(ParserType.Regex)
      p shouldBe a[RegexFenParser]
    }

    "return CombinatorPengParser for (PENG, Combinator)" in {
      val p = BoardParserFactory.create(NotationFormat.PENG)(ParserType.Combinator)
      p shouldBe a[CombinatorPengParser]
    }

    "return FastParsePengParser for (PENG, FastParse)" in {
      val p = BoardParserFactory.create(NotationFormat.PENG)(ParserType.FastParse)
      p shouldBe a[FastParsePengParser]
    }

    "return RegexPengParser for (PENG, Regex)" in {
      val p = BoardParserFactory.create(NotationFormat.PENG)(ParserType.Regex)
      p shouldBe a[RegexPengParser]
    }
  }

  // ── Curried factory: partial application ─────────────────────────────────

  "BoardParserFactory.create supports currying" should {

    "allow partial application on format" in {
      val fenFactory = BoardParserFactory.create(NotationFormat.FEN)
      fenFactory(ParserType.Combinator) shouldBe a[CombinatorFenParser]
      fenFactory(ParserType.FastParse)  shouldBe a[FastParseFenParser]
      fenFactory(ParserType.Regex)      shouldBe a[RegexFenParser]
    }

    "allow partial application for PENG" in {
      val pengFactory = BoardParserFactory.create(NotationFormat.PENG)
      pengFactory(ParserType.Combinator) shouldBe a[CombinatorPengParser]
      pengFactory(ParserType.FastParse)  shouldBe a[FastParsePengParser]
      pengFactory(ParserType.Regex)      shouldBe a[RegexPengParser]
    }
  }

  // ── DI usage: GameService scenario ───────────────────────────────────────

  "BoardNotationParser (DI usage)" should {

    "parse Board.initial round-trip via any FEN parser" in {
      ParserType.values.foreach { pt =>
        val parser = BoardParserFactory.create(NotationFormat.FEN)(pt)
        val fen    = parser.serialize(Board.initial)
        parser.parse(fen) shouldBe Right(Board.initial)
      }
    }

    "parse Board.initial round-trip via any PENG parser" in {
      ParserType.values.foreach { pt =>
        val parser = BoardParserFactory.create(NotationFormat.PENG)(pt)
        val peng   = parser.serialize(Board.initial)
        parser.parse(peng) shouldBe Right(Board.initial)
      }
    }
  }
