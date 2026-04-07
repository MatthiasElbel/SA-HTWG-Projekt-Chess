package chess.model

// [MONAD] - Sealed ADT for move errors, replaces String error messages
sealed trait MoveError:
  def message: String

case class IllegalMove(move: Move) extends MoveError:
  def message: String = s"Illegal move: $move"

case class AmbiguousMove(candidates: List[Move]) extends MoveError:
  def message: String =
    s"Ambiguous move: ${candidates.map(_.from).mkString(", ")} can all reach the target (${candidates.length} candidates)"

case class ParseError(input: String) extends MoveError:
  def message: String = s"Cannot parse: '$input'"

case class PromotionError(move: Move) extends MoveError:
  def message: String = s"Invalid promotion in move: $move"

// [MONAD] - MoveResult monad replaces Either[String, Board] in the model layer
sealed trait MoveResult[+A]:
  def map[B](f: A => B): MoveResult[B]
  def flatMap[B](f: A => MoveResult[B]): MoveResult[B]
  def withFilter(p: A => Boolean): MoveResult[A]
  def isSuccess: Boolean
  def isFailure: Boolean
  def toEither: Either[MoveError, A]
  def toOption: Option[A]

case class MoveSuccess[A](value: A) extends MoveResult[A]:
  def map[B](f: A => B): MoveResult[B]                  = MoveSuccess(f(value))
  def flatMap[B](f: A => MoveResult[B]): MoveResult[B]  = f(value)
  def withFilter(p: A => Boolean): MoveResult[A] =
    if p(value) then this
    else MoveFailure(ParseError("filter condition failed"))
  def isSuccess: Boolean                                 = true
  def isFailure: Boolean                                 = false
  def toEither: Either[MoveError, A]                     = Right(value)
  def toOption: Option[A]                                = Some(value)

case class MoveFailure(error: MoveError) extends MoveResult[Nothing]:
  def map[B](f: Nothing => B): MoveResult[B]                  = this
  def flatMap[B](f: Nothing => MoveResult[B]): MoveResult[B]  = this
  def withFilter(p: Nothing => Boolean): MoveResult[Nothing]  = this
  def isSuccess: Boolean                                       = false
  def isFailure: Boolean                                       = true
  def toEither: Either[MoveError, Nothing]                     = Left(error)
  def toOption: Option[Nothing]                                = None

object MoveResult:
  // [MONAD] - converts Either[String, A] to MoveResult[A] for legacy compatibility
  def fromEither[A](e: Either[String, A]): MoveResult[A] = e match
    case Right(a) => MoveSuccess(a)
    case Left(s)  => MoveFailure(ParseError(s))
