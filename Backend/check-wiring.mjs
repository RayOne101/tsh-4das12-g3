// From the repository root: node Backend/check-wiring.mjs [--team] [--live]
// No credentials or response bodies are printed. Live checks use anonymous GETs only.
import { execFileSync } from 'node:child_process'
import { existsSync, readFileSync, readdirSync } from 'node:fs'
import { fileURLToPath } from 'node:url'

process.chdir(fileURLToPath(new URL('../', import.meta.url)))
const read = path => readFileSync(path, 'utf8')
const team = process.argv.includes('--team')
const args = ['compose', '-f', 'Backend/docker-compose.yml', '-f', 'Backend/docker-compose.prod.yml']
if (existsSync('Backend/.env')) args.push('--env-file', 'Backend/.env')
const { services } = JSON.parse(execFileSync('docker', [...args, 'config', '--format', 'json'],
  { encoding: 'utf8', stdio: ['ignore', 'pipe', 'inherit'] }))
const gateway = read('Backend/infrastructure/Gateway/src/main/java/tn/esprit/tsh/gateway/GatewayApplication.java')
const release = read('.github/workflows/release.yml')
const routes = {
  user: ['/utilisateurs/me', 401],
  housing: ['/logements?size=1', 200],
  colocation: ['/colocations/annonces', 401],
  communication: ['/conversations', 401],
  review: ['/reclamations', 401],
  contract: ['/contrats', 401],
  marketplace: ['/meubles/annonces', 401],
  transport: ['/transports/profils', 200],
}
// Compare Spring MVC mappings to the running service's OpenAPI without issuing writes.
// Follow the canonical /api route when a controller also supports a legacy alias.
const operations = new Map()
function controllerOperations(module) {
  const root = 'Backend/microservices/' + module + '/src/main/java'
  const result = new Set()
  for (const file of readdirSync(root, { recursive: true })) {
    if (!file.endsWith('Controller.java')) continue
    const source = read(root + '/' + file)
    const prefix = source.match(/@RequestMapping\(\s*\{?\s*"([^"]+)"/)?.[1] ?? ''
    for (const m of source.matchAll(/@(Get|Post|Put|Delete|Patch)Mapping(?:\(\s*(?:value\s*=\s*)?"([^"]*)")?/g)) {
      result.add(m[1].toLowerCase() + ' ' + prefix + (m[2] ?? ''))
    }
  }
  return result
}
function check(ok, message) {
  if (!ok) {
    console.error('FAIL', message)
    process.exitCode = 1
  }
}
for (const [name, [path]] of Object.entries(routes)) {
  const module = name[0].toUpperCase() + name.slice(1)
  const endpoints = controllerOperations(module)
  operations.set(name, endpoints)
  const service = services[name]
  const props = read('Backend/microservices/' + module + '/src/main/resources/application.properties')
  const id = props.match(/^spring\.application\.name=(\S+)/m)?.[1].toUpperCase()
  const prefix = '/api/' + path.split('/')[1].split('?')[0] + '/**'
  const route = gateway.split('.route(').find(block => block.includes('"' + prefix + '"'))
  check(route?.includes('lb://' + id + '"'), prefix + ' -> ' + id)
  check(endpoints.has('get /api' + path.split('?')[0]), name + ' probe has no controller')
  for (const op of endpoints) {
    const root = op.split(' ')[1].split('/').slice(2, op.includes('/api/admin/') ? 4 : 3).join('/')
    check(route?.includes('"/api/' + root + '/**"'), 'Unrouted ' + op)
  }
  check(gateway.includes('/v3/api-docs/' + name), name + ' docs route')
  check(service?.build?.args?.SERVICE_DIR === 'microservices/' + module, name + ' build context')
  check(service?.image?.includes('/tsh-' + name + ':') && release.includes('service_dir: microservices/' + module), name + ' release')
  check(service?.environment?.EUREKA_URL === 'http://eureka:8761/eureka/', name + ' discovery')
  check(service?.environment?.KEYCLOAK_ISSUER_URI === services.user.environment.KEYCLOAK_ISSUER_URI, name + ' issuer')
}
const contract = services.contract.environment
check(contract.HOUSING_URL === 'http://housing:8763' && contract.PROFIL_URL === 'http://user:8762', 'Contract dependencies')
check(gateway.split('.route(').some(r => r.includes('/api/paiements/**') && r.includes('lb://CONTRACT')), 'Payment route')
check('KEYCLOAK_REGISTRATION_CLIENT_SECRET' in services.user.environment, 'Registration secret forwarding')
if (team) {
  check(services.user.environment.KEYCLOAK_REGISTRATION_CLIENT_SECRET?.trim() ||
    (services.user.environment.KEYCLOAK_ADMIN && services.user.environment.KEYCLOAK_ADMIN_PASSWORD), 'Registration credentials missing')
  const required = { SIMULATION: [], WEBHOOK: ['PAYMENT_WEBHOOK_SECRET'],
    STRIPE: ['STRIPE_SECRET_KEY', 'STRIPE_RETURN_URL'], KONNECT: ['KONNECT_API_KEY', 'KONNECT_WALLET_ID'] }
  check(Object.hasOwn(required, contract.PAYMENT_MODE), 'Unknown PAYMENT_MODE')
  for (const key of required[contract.PAYMENT_MODE] ?? []) check(contract[key]?.trim(), 'Missing ' + key)
  check(services.user.environment.KEYCLOAK_ISSUER_URI === services.keycloak.environment.KC_HOSTNAME.replace(/\/$/, '') + '/realms/tsh', 'Issuer differs from Keycloak hostname')
}
if (process.argv.includes('--live')) {
  const base = process.env.TSH_GATEWAY_URL || 'http://localhost:8083'
  const probes = [...Object.values(routes), ['/paiements', 401]].map(([p, code]) => ['/api' + p, code])
  for (const name of Object.keys(routes)) probes.push(['/v3/api-docs/' + name, 200])
  await Promise.all(probes.map(async ([path, code]) => {
    try {
      const res = await fetch(new URL(path, base), { signal: AbortSignal.timeout(10000), redirect: 'manual' })
      check(res.status === code, path + ' expected ' + code + ', got ' + res.status)
      if (res.status === 200) {
        const body = await res.json()
        if (path.startsWith('/v3/')) {
          check(body.openapi && Object.keys(body.paths ?? {}).length, path + ' empty OpenAPI')
          for (const op of operations.get(path.split('/').at(-1))) {
            const [method, endpoint] = op.split(' ')
            check(body.paths?.[endpoint]?.[method], path + ' missing ' + op)
          }
        } else check(Array.isArray(body.content ?? body), path + ' unexpected JSON')
      } else await res.body?.cancel()
    } catch {
      check(false, path + ' unavailable or invalid JSON')
    }
  }))
}
const count = [...operations.values()].reduce((sum, ops) => sum + ops.size, 0)
if (!process.exitCode) console.log('OK: eight service configurations, ' + count + ' controller mappings' + (team ? ', team settings' : '') +
  (process.argv.includes('--live') ? ', Gateway probes' : ' (static only)'))
