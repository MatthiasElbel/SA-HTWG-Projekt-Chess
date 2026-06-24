package chess.bench

import org.openjdk.jmh.annotations.*
import java.util.concurrent.TimeUnit
import chess.model.*
import chess.parser.fen.*

@BenchmarkMode(Array(Mode.AverageTime))
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@Warmup(iterations = 5, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 10, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(1)
@State(Scope.Benchmark)
class ChessBenchmark:

  val initialFen    = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
  val midgameFen    = "r1bqk2r/pppp1ppp/2n2n2/2b1p3/2B1P3/3P1N2/PPP2PPP/RNBQK2R w KQkq - 4 6"

  val regexParser      = new RegexFenParser()
  val combinatorParser = new CombinatorFenParser()
  val fastParseParser  = new FastParseFenParser()

  val initialBoard  = Board.initial
  val midgameBoard  = regexParser.parse(midgameFen).getOrElse(Board.initial)
  val initialState  = GameState(initialBoard, GameStatus.InProgress, Nil)

  @Benchmark
  def regexFenParse_initial(): Either[String, Board] =
    regexParser.parse(initialFen)

  @Benchmark
  def regexFenParse_midgame(): Either[String, Board] =
    regexParser.parse(midgameFen)

  @Benchmark
  def combinatorFenParse_initial(): Either[String, Board] =
    combinatorParser.parse(initialFen)

  @Benchmark
  def fastParseFenParse_initial(): Either[String, Board] =
    fastParseParser.parse(initialFen)

  @Benchmark
  def fenSerialize_initial(): String =
    regexParser.serialize(initialBoard)

  @Benchmark
  def fenSerialize_midgame(): String =
    regexParser.serialize(midgameBoard)

  @Benchmark
  def legalMoves_initial(): List[Move] =
    MoveValidator.legalMoves(initialBoard)

  @Benchmark
  def legalMoves_midgame(): List[Move] =
    MoveValidator.legalMoves(midgameBoard)

  @Benchmark
  def gameStateFenCached(): String =
    initialState.fen
