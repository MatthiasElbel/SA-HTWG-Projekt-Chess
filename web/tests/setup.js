import { vi } from 'vitest'

// Provide a minimal navigator.clipboard stub for tests that call copy
Object.defineProperty(navigator, 'clipboard', {
  value: { writeText: vi.fn().mockResolvedValue(undefined) },
  writable: true
})

// Silence PrimeVue console warnings in test output
vi.spyOn(console, 'warn').mockImplementation(() => {})
