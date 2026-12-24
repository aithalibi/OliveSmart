import http from 'node:http'
import type { Plugin } from 'vite'

/**
 * Reverse-proxy `/api` vers la passerelle.
 *
 * Le proxy http-proxy utilise par Vite ne gere pas le cas ou Netty (Spring Cloud
 * Gateway) ferme la socket juste apres la reponse : Node leve alors
 * "Parse Error: Data after `Connection: close`" et la requete echoue en 500.
 * On proxifie donc avec `node:http` en desactivant l'agent keep-alive.
 */
export function apiProxy(target: string): Plugin {
  const url = new URL(target)

  return {
    name: 'olivesmart-api-proxy',
    configureServer(server) {
      server.middlewares.use('/api', (req, res) => {
        const chunks: Buffer[] = []
        req.on('data', (chunk: Buffer) => chunks.push(chunk))
        req.on('error', (cause) => {
          server.config.logger.error(`[api-proxy-req] ${req.method} ${req.url} : ${cause.message}`)
          res.destroy()
        })
        req.on('end', () => {
          const body = Buffer.concat(chunks)

          const headers: http.OutgoingHttpHeaders = { ...req.headers }
          // Spring Cloud Gateway route la requete selon l'en-tete Host. Transmettre
          // celui du navigateur (localhost:5173) casse le routage et Netty ferme la
          // socket en plein corps de reponse ("Data after `Connection: close`").
          // On laisse Node renseigner le Host de la connexion sortante.
          delete headers.host
          delete headers.connection
          delete headers.expect
          delete headers['content-length']
          if (body.length > 0) headers['content-length'] = body.length

          const upstream = http.request(
            {
              hostname: url.hostname,
              port: url.port || 80,
              path: `/api${req.url ?? ''}`,
              method: req.method,
              headers,
              agent: false,
            },
            (response) => {
              res.writeHead(response.statusCode ?? 502, response.headers)
              response.pipe(res)
            },
          )

          upstream.on('error', (cause) => {
            server.config.logger.error(`[api-proxy] ${req.method} ${req.url} : ${cause.message}`)
            if (!res.headersSent) res.writeHead(502, { 'content-type': 'application/json' })
            res.end(JSON.stringify({ title: 'Passerelle indisponible', status: 502 }))
          })

          upstream.end(body)
        })
      })
    },
  }
}
