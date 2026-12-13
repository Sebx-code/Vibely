// Access tokens are passed on stdin and never persisted. Subscribe only to the fixture thread.
import { createRequire } from 'node:module'
import { randomUUID } from 'node:crypto'
import { setTimeout as sleep } from 'node:timers/promises'

const require = createRequire(new URL('../../admin/package.json', import.meta.url))
const { createClient } = require('@supabase/supabase-js')
let input = ''
for await (const chunk of process.stdin) input += chunk
const { key, sender, recipient, outsider, thread } = JSON.parse(input)
const clients = []
const messages = { recipient: [], outsider: [] }
const clientMessageId = randomUUID()
async function watch(accessToken, who) {
  const client = createClient('http://127.0.0.1:54321', key, {
    accessToken: async () => accessToken,
    auth: { persistSession: false, autoRefreshToken: false }
  })
  clients.push(client)
  await client.realtime.setAuth(accessToken)
  const snapshot = await client.from('messages').select('id').eq('conversation_id',thread)
  if (snapshot.error || snapshot.data.length !== (who==='recipient' ? 1 : 0)) {
    throw new Error('RLS snapshot failed for ' + who + ': ' + (snapshot.error?.code || snapshot.data.length))
  }
  let ready = false
  const channel = client.channel('discussion-' + thread)
    .on('system', {}, event => {
      if (event.extension === 'postgres_changes') {
        console.log('Postgres Changes ' + who + ': ' + event.status)
        ready = event.status === 'ok'
      }
    })
    .on('postgres_changes', {
      event: 'INSERT', schema: 'public', table: 'messages', filter: 'conversation_id=eq.' + thread
    }, event => messages[who].push(event.new.id))
  await new Promise((resolve, reject) => {
    const timeout = setTimeout(() => reject(new Error('Realtime subscription timeout')), 20000)
    channel.subscribe(status => {
      if (status === 'SUBSCRIBED') { clearTimeout(timeout); resolve() }
      if (['CHANNEL_ERROR', 'TIMED_OUT'].includes(status)) {
        clearTimeout(timeout)
        reject(new Error('Subscription failed for ' + who + ': ' + status))
      }
    })
  })
  for (let i=0; i<80 && !ready; i++) await sleep(100)
  if (!ready) throw new Error('Postgres Changes not ready for ' + who)
}
try {
  await Promise.all([watch(recipient, 'recipient'), watch(outsider, 'outsider')])
  const result = await fetch('http://127.0.0.1:8082/api/conversations/' + thread + '/messages', {
    method: 'POST', headers: { authorization: 'Bearer ' + sender, 'content-type': 'application/json' },
    body: JSON.stringify({ content: 'Notification locale', clientMessageId }), redirect: 'error',
    signal: AbortSignal.timeout(20000)
  })
  if (!result.ok) throw new Error('Ktor send failed: ' + result.status)
  const { id } = await result.json()
  for (let i=0; i<100 && !messages.recipient.length; i++) await sleep(150)
  await sleep(1200)
  if (messages.recipient.length !== 1 || messages.recipient[0] !== id || messages.outsider.length) {
    throw new Error('Unexpected deliveries: recipient=' + messages.recipient.length + ', outsider=' + messages.outsider.length)
  }
  console.log('Realtime delivered one message to its recipient and none to an unrelated reviewer.')
} finally {
  await Promise.all(clients.map(client => client.removeAllChannels()))
  for (const client of clients) client.realtime.disconnect()
}
