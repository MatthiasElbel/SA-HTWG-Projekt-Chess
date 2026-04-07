package chess.parser

import chess.parser.fen.*
import chess.parser.peng.*

enum ParserType:
  case Combinator, FastParse, Regex

enum NotationFormat:
  case FEN, PENG

object BoardParserFactory:

  // [CURRYING] - format is partially applied; parserType applied later
  def create(format: NotationFormat)(parserType: ParserType): BoardNotationParser = // [CURRYING]
    (format, parserType) match
      case (NotationFormat.FEN,  ParserType.Combinator) => CombinatorFenParser()
      case (NotationFormat.FEN,  ParserType.FastParse)  => FastParseFenParser()
      case (NotationFormat.FEN,  ParserType.Regex)      => RegexFenParser()
      case (NotationFormat.PENG, ParserType.Combinator) => CombinatorPengParser()
      case (NotationFormat.PENG, ParserType.FastParse)  => FastParsePengParser()
      case (NotationFormat.PENG, ParserType.Regex)      => RegexPengParser()
