# Chess Game — Project Rules

Diese Regeln gelten für alle Änderungen am Code, egal ob von Menschen oder AI Agents (/feature, /test, /code).

---

## Projekt-Vision

Scala 3 Senior Software Developer & Architekt Perspektive. Ziel ist ein funktionales Schachspiel das Eleganz durch Einfachheit erreicht (KISS-Prinzip) — kein Over-Engineering.

---

## Functional Programming (Pflicht)

- **Expressions over Statements** — jedes Konstrukt gibt einen Wert zurück. Keine `Unit`-Funktionen außer am äußersten Rand (TUI/GUI)
- **Immutability** — ausschließlich `val`. `var` ist verboten (einzige Ausnahme: Controller State-Management)
- **Case Classes** für alle Domänen-Modelle (Square, Piece, Move, Board, GameState)
- **Try-Monad** statt try/catch
- **Keine Nulls** — `null` ist verboten, kein `Option.get`
- **Keine imperativen Schleifen** — kein `while`, kein `for` mit Seiteneffekten

### Fortgeschrittene FP-Techniken (Pflicht, mit Kommentar markieren)

- **Monaden** — `Option`, `Try`, `Either` für Datenfluss und Fehlerbehandlung → `// [MONAD]`
- **Closures** — Funktionen die Variablen aus ihrem Umgebungskontext einfangen → `// [CLOSURE]`
- **Currying** — Funktionen mit mehreren Parameterlisten → `// [CURRYING]`

---

## Architektur: MVC + Observer

### Model (pure logic)
- Zustandslos — enthält keine Variablen
- Jede Operation gibt ein neues Model zurück
- Validierung über `Either[String, Board]` → `// [MONAD]`
- Weiß nichts über View oder Controller

### Controller (state manager)
- State-Management über `var` (einzige Ausnahme) oder AtomicReference
- Observer-Pattern: `List[GameState => Unit]`
- Notifiziert alle Observer nach jedem Zug → `// [CLOSURE]`

### View (TUI / GUI)
- Abonniert sich beim Controller
- Erhält neuen State vom Controller
- Reicht User-Eingaben an den Controller weiter
- Darf niemals direkt das Model verändern

---

## Parser

- Scala Parser Combinators (`RegexParsers`)
- Kombinatoren: `~`, `|`, `^^`
- Fehlerbehandlung über `Either` → `// [MONAD]`
- Kein `split()`

### Unterstützte Formate
- Simple Move: `e2e4`
- Piece Move: `Nf3`
- Promotion: `a7a8Q`

---

## Absolute No-Gos

1. `var` (außer Controller)
2. `while`-Schleifen
3. `Option.get`
4. `null`
5. Komplexität ohne funktionalen Mehrwert
6. View verändert Model direkt
7. Model kennt View oder Controller

---

## AI Agent Rules

### /test (TestAgent)
- Darf **nur** `src/test/` schreiben
- `src/main/` ist read-only
- Ein `it("should ...")` pro Szenario
- 100% Statement Coverage als Ziel

### /code (CodeAgent)
- Darf **nur** `src/main/` schreiben
- `src/test/` ist read-only
- Bestehende public API nicht umbenennen oder entfernen
- Immutability und FP-Regeln gelten auch für generierten Code
