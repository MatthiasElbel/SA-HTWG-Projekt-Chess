# MVC-Entkopplung und funktionales Observer-Pattern

## 1. Model (The Pure Logic)
- **Zustandslos**: Das Model enthält keine Variablen.
- **Transformation**: Jede Operation am Model gibt ein neues Model zurück.
- **Validierung**: `Either[String, Board]` für legale Züge. `// [MONAD]`

## 2. Controller (The State Manager)
- **State-Management**: Über `var` (einzige Ausnahme) oder AtomicReference.
- **Observer-Pattern**: `List[GameState => Unit]`
- **Add Observer**: Registriert neue Subscriber-Funktionen.
- **Notify**: Ruft alle Observer nach jedem Zug auf. `// [CLOSURE]`

## 3. View (The TUI / GUI)
- Abonniert sich beim Controller.
- Erhält neues Board vom Controller.
- Reicht User-Eingaben an den Controller weiter.

## 🚫 No-Go Check
- View darf niemals direkt das Model verändern.
- Model weiß nichts über View oder Controller.
- Keine harten Abhängigkeiten: Callbacks garantieren Entkopplung.
