# Parser-Spezifikation für Schachzüge

## 1. Grammatik-Definition
1. **Simple Move**: `e2e4` (von Feld zu Feld)
2. **Piece Move**: `Nf3` (Springer nach f3)
3. **Promotion**: `a7a8Q` (Bauer nach a8, Umwandlung in Dame)

## 2. Parser-Struktur
```scala
class ChessParser extends RegexParsers:
  def file: Parser[File] = "[a-h]".r ^^ { s => File.valueOf(s.toUpperCase) }
  def rank: Parser[Rank] = "[1-8]".r ^^ { s => Rank.values(s.toInt - 1) }
  def square: Parser[Square] = file ~ rank ^^ { case f ~ r => Square(f, r) }
  def pieceRole: Parser[Role] = "[KQRBNP]".r ^^ { ... }
  def move: Parser[Move] = square ~ square ^^ { case from ~ to => Move(from, to, None) }
  def parseMove(input: String): ParseResult[Move] = parseAll(move, input)
```

## 3. Technische Constraints
- RegexParsers für Terminals
- `~`, `|`, `^^` Kombinatoren
- Fehlerbehandlung über Either `// [MONAD]`
- Kein `split()`

## 4. Zuordnung im MVC
1. View nimmt String entgegen
2. Controller ruft `ChessParser.parseMove(input)` auf
3. Bei Erfolg: Controller prüft im Model ob Zug legal ist
4. Bei Erfolg: Model gibt neues Board zurück → Controller notifiziert Observer
