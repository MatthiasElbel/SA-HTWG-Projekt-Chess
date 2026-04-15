import { describe, it, expect } from 'vitest'
import { extractMovesFromPgn, buildPgnString } from '../src/services/pgnImporter.js'

// ── extractMovesFromPgn ───────────────────────────────────────────────────

describe('extractMovesFromPgn', () => {

  it('should return error on empty string', () => {
    const { moves, error } = extractMovesFromPgn('')
    expect(moves).toHaveLength(0)
    expect(error).toBeTruthy()
  })

  it('should return error on null/undefined', () => {
    expect(extractMovesFromPgn(null).error).toBeTruthy()
    expect(extractMovesFromPgn(undefined).error).toBeTruthy()
  })

  it('should extract moves from simple movetext without headers', () => {
    const pgn = '1. e4 e5 2. Nf3 Nc6'
    const { moves, error } = extractMovesFromPgn(pgn)
    expect(error).toBeNull()
    expect(moves).toEqual(['e4', 'e5', 'Nf3', 'Nc6'])
  })

  it('should strip PGN headers', () => {
    const pgn = `[Event "Test"]
[White "Alice"]
[Black "Bob"]

1. d4 d5 2. c4`
    const { moves, headers } = extractMovesFromPgn(pgn)
    expect(moves).toEqual(['d4', 'd5', 'c4'])
    expect(headers.Event).toBe('Test')
    expect(headers.White).toBe('Alice')
  })

  it('should strip brace comments', () => {
    const pgn = '1. e4 {Best by test} e5 2. Nf3 {developing} Nc6'
    const { moves } = extractMovesFromPgn(pgn)
    expect(moves).toEqual(['e4', 'e5', 'Nf3', 'Nc6'])
  })

  it('should strip semicolon line comments', () => {
    const pgn = '1. e4 e5 ; this is a comment\n2. Nf3 Nc6'
    const { moves } = extractMovesFromPgn(pgn)
    expect(moves).toEqual(['e4', 'e5', 'Nf3', 'Nc6'])
  })

  it('should skip result tokens', () => {
    const pgn = '1. e4 e5 1-0'
    const { moves } = extractMovesFromPgn(pgn)
    expect(moves).not.toContain('1-0')
    expect(moves).toEqual(['e4', 'e5'])
  })

  it('should handle all result tokens', () => {
    for (const result of ['1-0', '0-1', '1/2-1/2', '*']) {
      const pgn = `1. e4 e5 ${result}`
      const { moves } = extractMovesFromPgn(pgn)
      expect(moves).not.toContain(result)
    }
  })

  it('should skip NAG annotation glyphs', () => {
    const pgn = '1. e4 $1 e5 $2 2. Nf3 $18'
    const { moves } = extractMovesFromPgn(pgn)
    expect(moves).toEqual(['e4', 'e5', 'Nf3'])
  })

  it('should handle coordinate-notation moves (backend format)', () => {
    const pgn = '1. e2e4 e7e5 2. g1f3 b8c6'
    const { moves } = extractMovesFromPgn(pgn)
    expect(moves).toEqual(['e2e4', 'e7e5', 'g1f3', 'b8c6'])
  })

  it('should handle promotion notation', () => {
    const pgn = '1. e4 e5 40. a7a8Q a2a1Q'
    const { moves } = extractMovesFromPgn(pgn)
    expect(moves).toContain('a7a8Q')
    expect(moves).toContain('a2a1Q')
  })

  it('should strip variation parentheses (one level)', () => {
    const pgn = '1. e4 (1. d4 d5) e5 2. Nf3'
    const { moves } = extractMovesFromPgn(pgn)
    // Variation moves are removed; main line remains
    expect(moves).toContain('e4')
    expect(moves).toContain('e5')
    expect(moves).toContain('Nf3')
    expect(moves).not.toContain('d4')
  })

  it('should handle multi-line PGN', () => {
    const pgn = `1. e4 e5
2. Nf3 Nc6
3. Bb5 a6`
    const { moves } = extractMovesFromPgn(pgn)
    expect(moves).toEqual(['e4', 'e5', 'Nf3', 'Nc6', 'Bb5', 'a6'])
  })

  it('should return empty moves with an error for movetext-less PGN', () => {
    const pgn = '[Event "Empty"]\n[White "?"]\n'
    const { moves, error } = extractMovesFromPgn(pgn)
    expect(moves).toHaveLength(0)
    expect(error).toBeTruthy()
  })
})

// ── buildPgnString ────────────────────────────────────────────────────────

describe('buildPgnString', () => {

  it('should produce correct move numbering', () => {
    const pgn = buildPgnString(['e2e4', 'e7e5', 'd2d4'])
    expect(pgn).toMatch(/1\. e2e4 e7e5/)
    expect(pgn).toMatch(/2\. d2d4/)
  })

  it('should include default headers', () => {
    const pgn = buildPgnString(['e2e4'])
    expect(pgn).toContain('[White "?"]')
    expect(pgn).toContain('[Black "?"]')
    expect(pgn).toContain('[Event "?"]')
  })

  it('should include custom metadata', () => {
    const pgn = buildPgnString(['e2e4'], { white: 'Alice', black: 'Bob', result: '1-0' })
    expect(pgn).toContain('[White "Alice"]')
    expect(pgn).toContain('[Black "Bob"]')
    expect(pgn).toContain('[Result "1-0"]')
    expect(pgn).toContain('1-0')
  })

  it('should handle empty history', () => {
    const pgn = buildPgnString([])
    expect(pgn).toContain('[Event')   // headers still present
  })

  it('should append result token at end', () => {
    const pgn = buildPgnString(['e2e4', 'e7e5'], { result: '0-1' })
    expect(pgn.trim().endsWith('0-1')).toBe(true)
  })
})
