import Keycloak from 'keycloak-js'

const keycloakUrl = import.meta.env.VITE_KEYCLOAK_URL ||
  `http://${globalThis.location.hostname}/auth`

const keycloak = new Keycloak({
  url:      keycloakUrl,
  realm:    'chess',
  clientId: 'chess-frontend'
})

export async function initKeycloak() {
  // check-sso: app works without login; no forced redirect
  const authenticated = await keycloak.init({
    onLoad:           'check-sso',
    checkLoginIframe: false,
    responseMode:     'query',      // avoid conflict with Vue hash-router
    redirectUri:      globalThis.location.origin + '/'
  })
  if (!authenticated) console.info('[keycloak] running unauthenticated')

  // Auto-refresh token 30s before expiry
  setInterval(() => {
    keycloak.updateToken(30).catch(() => keycloak.login())
  }, 10_000)

  return keycloak
}

export default keycloak
