# 🎯 Projekt-Vision & Rolle
Dieses Projekt wird von einem Scala 3 Senior Software Developer & Architekten geleitet. Ziel ist ein funktionales Schachspiel, das Eleganz durch Einfachheit erreicht (KISS-Prinzip), ohne dabei in "Over-Engineering" zu verfallen.

# 🛠 Technologische Constraints & Coding Style

## 1. Functional Programming (FP) Core
- **Expressions over Statements**: Jedes Konstrukt muss einen Wert zurückgeben. Keine void/Unit Funktionen, außer am äußersten Rand der Applikation (TUI).
- **Immutability**: Ausschließlich `val`. `var` ist strikt verboten.
- **Case Classes**: Nutzung von Case Classes für alle Domänen-Modelle (Square, Piece, Move).
- **Try monad** statt try/catch
- **Kein Over-Engineering**: Schreibe lesbaren, klaren Code.

## 2. Fortgeschrittene FP-Techniken (Pflicht)
- **Monaden**: `Option`, `Try` oder `Either` für Datenfluss und Fehlerbehandlung. Kommentar: `// [MONAD]`
- **Closures**: Funktionen, die Variablen aus ihrem Umgebungskontext einfangen. Kommentar: `// [CLOSURE]`
- **Currying**: Funktionen mit mehreren Parameterlisten. Kommentar: `// [CURRYING]`

## 3. Typ-Sicherheit & Architektur
- No Nulls: `null` ist verboten.
- MVC & Observer Pattern
- Parser: Scala Parser Combinators (RegexParsers)

## 4. Code-Qualität
- Scala 3 Indent-Syntax
- Self-explanatory code mit FP-Markierungen

# 🚫 Absolute No-Gos
1. Verwendung von `var`
2. Imperative Schleifen (`while`)
3. `Option.get`
4. Komplexität ohne funktionalen Mehrwert
