package chess.rest

import cats.effect.{IO, IOApp, ExitCode, Resource}
import chess.controller.ChessController
import com.comcast.ip4s.*
import org.http4s.{Header, HttpRoutes}
import org.http4s.ember.server.EmberServerBuilder
import org.http4s.server.middleware.CORS
import org.http4s.implicits.*
import org.typelevel.ci.CIString

// Http4s server entry point.  Start with: sbt run  (or sbt rest/run in multi-module build)
// Port is configurable via the PORT environment variable (default: 8080).
object ChessServer extends IOApp: // [MONAD] IO wraps all side effects

  def run(args: List[String]): IO[ExitCode] =
    serverResource.useForever.as(ExitCode.Success)

  val serverResource: Resource[IO, org.http4s.server.Server] =
    val controller = new ChessController()
    val port       = resolvePort()
    val httpApp    = corsMiddleware(GameRoutes.routes[IO](controller)).orNotFound

    EmberServerBuilder
      .default[IO]
      .withHost(host"0.0.0.0")
      .withPort(port)
      .withHttpApp(httpApp)
      .build

  // ── Helpers ─────────────────────────────────────────────────────────────────

  // [MONAD] Option chain to resolve port from env or fall back to default
  private def resolvePort(): Port =
    sys.env.get("PORT")
      .flatMap(s => scala.util.Try(s.toInt).toOption) // [MONAD]
      .flatMap(Port.fromInt)                           // [MONAD]
      .getOrElse(port"8080")

  // CORS middleware: unconditionally adds Access-Control-Allow-Origin: * to every response
  // so that both browser cross-origin requests AND simple curl/test clients see the header.
  private def corsMiddleware(routes: HttpRoutes[IO]): HttpRoutes[IO] =
    CORS.policy
      .withAllowOriginAll
      .withAllowMethodsAll
      .withAllowHeadersAll
      .apply(routes)
      .map(_.putHeaders(                                      // always inject header [MONAD]
        Header.Raw(CIString("Access-Control-Allow-Origin"), "*")
      ))
