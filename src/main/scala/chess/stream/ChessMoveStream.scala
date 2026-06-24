package chess.stream

import org.apache.pekko.actor.ActorSystem
import org.apache.pekko.stream.scaladsl.*
import org.apache.pekko.NotUsed

import scala.concurrent.{Await, Future}
import scala.concurrent.duration.*
import scala.util.Random

import chess.model.*
import chess.parser.ChessParser

// ── Domain types ──────────────────────────────────────────────────────────

case class ParsedMove(raw: String, move: Move)

case class MoveEvent(
  ply:      Int,      // half-moves since start (1 = White's first)
  color:    Color,
  raw:      String,
  move:     Move,
  state:    GameState,
  balance:  Int,      // material: positive = White leads
  line:     String    // human-readable line for the sink
)

// ── Reactive Streams Pipeline ──────────────────────────────────────────────
//
// Reactive Streams Spec defines 4 elements:
//
//   Publisher    → produziert Elemente, wartet auf request(n) vom Subscriber
//   Subscriber   → konsumiert Elemente, steuert das Tempo via request(n)
//   Subscription → der Vertrag zwischen Publisher und Subscriber;
//                  entsteht beim Aufruf von runWith() / run()
//   Processor    → implementiert Publisher UND Subscriber gleichzeitig;
//                  nimmt Elemente an, transformiert sie, gibt sie weiter
//
// Pekko-Mapping:
//   Source[T]    = Publisher<T>
//   Sink[T]      = Subscriber<T>
//   Flow[A, B]   = Processor<A, B>
//   runWith()    = erzeugt die Subscription und startet den Datenfluss
//
// Backpressure: Der Subscriber ruft intern request(n) auf — der Publisher
// darf niemals mehr Elemente senden als angefordert. Kein Buffer-Overflow.

object ChessMoveStream:

  private val parser = ChessParser()

  // ── PUBLISHER (Source) ─────────────────────────────────────────────────
  //
  // RS-Spec: Publisher.subscribe(Subscriber) → Publisher beginnt zu produzieren.
  // Source.unfold hält den aktuellen GameState als internen Zustand und emittiert
  // einen UCI-String pro Zug. Sobald das Spiel endet, gibt Option.None zurück
  // und der Stream terminiert — ohne Exception, sauber via Protokoll.
  //
  // [MONAD] Option: Some(nextState, uciString) → emit, None → onComplete()
  val randomGameSource: Source[String, NotUsed] =
    Source.unfold(GameState(Board.initial, GameStatus.InProgress, Nil)) { state =>
      Option.when(!state.isOver) {                              // [MONAD]
        val legal = MoveValidator.legalMoves(state.board)
        val move  = legal(Random.nextInt(legal.length))
        (advance(state, move), move.toString)
      }
    }

  // ── PROCESSOR 1: Parse (Flow) ──────────────────────────────────────────
  //
  // RS-Spec: Processor = Subscriber<String> + Publisher<ParsedMove>.
  // Nimmt UCI-Strings vom Publisher (randomGameSource) entgegen,
  // gibt ParsedMove-Objekte an den nächsten Processor weiter.
  // mapConcat gibt List() (1 Element weiter) oder Nil (Element verwerfen).
  // Parse-Fehler werden geloggt und herausgefiltert — Stream läuft weiter.
  //
  // [MONAD] Either: Right(Right(move)) → gültig, sonst Nil
  val parseFlow: Flow[String, ParsedMove, NotUsed] =
    Flow[String].mapConcat { raw =>                            // [MONAD]
      parser.parseInput(raw) match
        case Right(Right(move)) => List(ParsedMove(raw, move))
        case Right(Left(_))     => Nil  // PieceMoveHint needs board context
        case Left(err)          => println(s"[parse-error] $err"); Nil
    }

  // ── PROCESSOR 2: Apply (Flow, stateful) ───────────────────────────────
  //
  // RS-Spec: Processor = Subscriber<ParsedMove> + Publisher<(ParsedMove, GameState)>.
  // scan() akkumuliert den GameState über alle Züge — im Gegensatz zu fold()
  // wird nach jedem Element ein Zwischenergebnis emittiert, nicht erst am Ende.
  // Seed ist (None, initialState); das None wird per .collect weggefiltert,
  // damit kein Dummy-Element an den nächsten Processor geliefert wird.
  val applyMoveFlow: Flow[ParsedMove, (ParsedMove, GameState), NotUsed] =
    Flow[ParsedMove]
      .scan[(Option[ParsedMove], GameState)](
        (None, GameState(Board.initial, GameStatus.InProgress, Nil))
      ) {
        case ((_, state), parsed) =>
          MoveValidator.applyMove(state.board, parsed.move) match
            case MoveSuccess(newBoard) =>
              val next = GameState(
                board   = newBoard,
                status  = MoveValidator.gameStatus(newBoard),
                history = parsed.move :: state.history
              )
              (Some(parsed), next)
            case MoveFailure(err) =>
              println(s"[illegal-move] ${err.message}")
              (Some(parsed), state)
      }
      .collect { case (Some(parsed), state) => (parsed, state) }  // drop seed

  // ── PROCESSOR 3: Enrich (Flow) ────────────────────────────────────────
  //
  // RS-Spec: Processor = Subscriber<(ParsedMove,GameState)> + Publisher<MoveEvent>.
  // Reichert jeden Zug mit Metadaten an: Zug-Nummer (ply), aktive Farbe,
  // Material-Balance und Spielstatus-Flag (Check/Mate/Stalemate).
  //
  // [CLOSURE] materialBalance ist eine Funktion die PIECE_VALUES aus dem
  // umgebenden Object einfängt — die Werte werden zur Definition-Zeit gebunden.
  private val PIECE_VALUES: Map[Role, Int] = Map(
    Role.Pawn -> 1, Role.Knight -> 3, Role.Bishop -> 3,
    Role.Rook -> 5, Role.Queen  -> 9, Role.King   -> 0
  )

  // [CLOSURE] captures PIECE_VALUES
  private val materialBalance: Board => Int =
    board => board.pieces.values.foldLeft(0) { (acc, piece) =>
      val v = PIECE_VALUES(piece.role)
      if piece.color == Color.White then acc + v else acc - v
    }

  val enrichFlow: Flow[(ParsedMove, GameState), MoveEvent, NotUsed] =
    Flow[(ParsedMove, GameState)].zipWithIndex.map { case ((parsed, state), idx) =>
      val ply    = idx.toInt + 1
      val color  = if ply % 2 != 0 then Color.White else Color.Black
      val bal    = materialBalance(state.board)
      val balStr = if bal >= 0 then s"+$bal" else s"$bal"
      val flag   = state.status match
        case GameStatus.Check     => " ✚check"
        case GameStatus.Checkmate => " ✖mate"
        case GameStatus.Stalemate => " ½stalemate"
        case GameStatus.Draw      => " ½draw"
        case _                    => ""
      val moveLabel = s"${(ply + 1) / 2}${if color == Color.White then "." else "..."}"
      MoveEvent(
        ply     = ply,
        color   = color,
        raw     = parsed.raw,
        move    = parsed.move,
        state   = state,
        balance = bal,
        line    = f"$moveLabel%-6s ${parsed.raw.padTo(7, ' ')} (mat $balStr)$flag"
      )
    }

  // ── SUBSCRIBER (Sink) ──────────────────────────────────────────────────
  //
  // RS-Spec: Subscriber.onNext(T) → verarbeitet ein Element.
  // Der Sink ruft intern request(n) auf und steuert damit das Tempo
  // der gesamten Pipeline (Backpressure). Sink.fold gibt als
  // materialisiertes Ergebnis ein Future[GameStats] zurück —
  // es completed wenn der Publisher onComplete() signalisiert.
  //
  // [CURRYING] Sink.fold(seed)(fn) — zwei Parameterlisten
  val printSink: Sink[MoveEvent, Future[GameStats]] =
    Sink.fold(GameStats()) { (stats, event) =>             // [CURRYING]
      println(event.line)
      stats.record(event)
    }

  // ── SUBSCRIPTION: Pipeline verdrahten und starten ─────────────────────
  //
  // RS-Spec: Publisher.subscribe(Subscriber) erzeugt eine Subscription.
  // runWith() ist der Moment wo alle Komponenten verbunden werden:
  //   randomGameSource (Publisher) → parseFlow (Processor)
  //                                → applyMoveFlow (Processor)
  //                                → enrichFlow (Processor)
  //                                → printSink (Subscriber)
  // Erst jetzt fließen Elemente — der Subscriber startet den request(n)-Kreislauf.
  def runRandomGame(maxMoves: Int = 20)(using system: ActorSystem): Future[GameStats] =
    randomGameSource
      .take(maxMoves)
      .via(parseFlow)       // Processor 1
      .via(applyMoveFlow)   // Processor 2
      .via(enrichFlow)      // Processor 3
      .runWith(printSink)   // Subscription entsteht hier → Datenfluss startet

  // ── Helpers ────────────────────────────────────────────────────────────

  private def advance(state: GameState, move: Move): GameState =
    MoveValidator.applyMove(state.board, move) match
      case MoveSuccess(b) => GameState(b, MoveValidator.gameStatus(b), move :: state.history)
      case _              => state


// ── Statistics collected in the Sink ──────────────────────────────────────

case class GameStats(
  totalPlies:  Int    = 0,
  checks:      Int    = 0,
  maxBalance:  Int    = 0,
  finalStatus: String = "InProgress"
):
  def record(e: MoveEvent): GameStats = copy(
    totalPlies  = totalPlies + 1,
    checks      = if e.line.contains("✚") then checks + 1 else checks,
    maxBalance  = math.max(maxBalance, math.abs(e.balance)),
    finalStatus = e.state.status.toString
  )

  def report: String =
    s"""
    |══════════════════════════════════════════
    |  Result     : $finalStatus
    |  Total plies: $totalPlies (${totalPlies / 2} full moves)
    |  Checks     : $checks
    |  Max mat gap: ±$maxBalance points
    |══════════════════════════════════════════""".stripMargin


// ── Entry point ────────────────────────────────────────────────────────────

@main def runChessMoveStream(): Unit =
  given system: ActorSystem = ActorSystem("chess-stream")
  import system.dispatcher

  println("═══ Reactive Chess Stream (Source → Flow → Sink) ═══\n")

  ChessMoveStream
    .runRandomGame(maxMoves = 20)
    .foreach { stats =>
      println(stats.report)
      system.terminate()
    }

  Await.result(system.whenTerminated, 60.seconds)
