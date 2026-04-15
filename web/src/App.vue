<template>
  <RouterView />
</template>

<script setup>
import { RouterView } from 'vue-router'
</script>

<style>
/* ── Global reset ─────────────────────────────────────────────────────── */
*, *::before, *::after { box-sizing: border-box; margin: 0; padding: 0; }

html, body, #app {
  width: 100%;
  height: 100%;
  overflow: hidden;
}

body {
  background: #0f0d0a;
  color: var(--p-surface-100, #f0ede8);
  font-family: 'Segoe UI', system-ui, -apple-system, sans-serif;
  font-size: 14px;
  line-height: 1.5;
  -webkit-font-smoothing: antialiased;
}

/* ── PrimeVue overrides ───────────────────────────────────────────────── */
.p-button.p-button-sm { padding: 5px 10px; font-size: 12px; }
.p-inputtext {
  background: #1a1712 !important;
  border-color: #332f2b !important;
}
.p-inputtext:focus {
  border-color: var(--p-primary-500) !important;
  box-shadow: 0 0 0 1px var(--p-primary-700) !important;
}

/* ── Services page overflow ───────────────────────────────────────────── */
.services-page-root { overflow: auto; height: 100%; }
</style>
