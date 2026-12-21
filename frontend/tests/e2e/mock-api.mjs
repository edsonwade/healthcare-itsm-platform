// Stand-in for the backend in the Kanban E2E test (TASK-030), on the port Vite proxies /api to.
// It keeps tickets in memory and, like the real /api/v1/stream (TASK-024), sends a
// `ticket.status-changed` event to every open stream after a status transition.
// Local only: listens on 127.0.0.1, no real data, tokens generated per run.
import { randomUUID } from 'node:crypto';
import { createServer } from 'node:http';

const PORT = Number(process.env.E2E_API_PORT ?? 8080);
const user = {
  id: '00000000-0000-4000-8000-000000000001',
  username: 'owner',
  displayName: 'E2E Owner',
  role: 'OWNER',
  timeZone: 'Europe/Lisbon',
  passwordChangeRequired: false,
};

const ticketId = (n) => `00000000-0000-4000-8000-${String(n).padStart(12, '0')}`;
const tickets = new Map(
  [
    [1, 'NEW'],
    [2, 'TO_DO'],
    [3, 'IN_PROGRESS'],
  ].map(([n, status]) => [
    ticketId(n),
    {
      id: ticketId(n),
      easyVistaReference: `EV-${n}`,
      subject: `E2E ticket ${n}`,
      priorityCode: 'P3',
      status,
      categoryId: null,
      subcategoryId: null,
      receivedAt: new Date(Date.now() - 3_600_000).toISOString(),
      updatedAt: new Date().toISOString(),
      favorite: false,
      version: 1,
    },
  ]),
);

const streams = new Set();
let eventId = 0;

const json = (res, status, body) => {
  res.writeHead(status, { 'Content-Type': 'application/json' });
  res.end(JSON.stringify(body));
};
const problem = (res, status, detail) => {
  res.writeHead(status, { 'Content-Type': 'application/problem+json' });
  res.end(JSON.stringify({ title: detail, status, detail }));
};
const readBody = (req) =>
  new Promise((resolve) => {
    let data = '';
    req.on('data', (chunk) => (data += chunk));
    req.on('end', () => resolve(data === '' ? {} : JSON.parse(data)));
  });

function broadcast(type, payload) {
  eventId += 1;
  const chunk = `id: ${eventId}\nevent: ${type}\ndata: ${JSON.stringify(payload)}\n\n`;
  streams.forEach((res) => res.write(chunk));
}

const server = createServer(async (req, res) => {
  const url = new URL(req.url ?? '/', `http://127.0.0.1:${PORT}`);
  const path = url.pathname.replace(/^\/api\/v1/, '');
  const authorized = (req.headers.authorization ?? '').startsWith('Bearer ');

  if (req.method === 'POST' && path === '/auth/refresh') {
    return json(res, 200, {
      accessToken: `e2e-${randomUUID()}`,
      tokenType: 'Bearer',
      expiresIn: 600,
      passwordChangeRequired: false,
    });
  }
  if (req.method === 'POST' && path === '/auth/logout') {
    res.writeHead(204);
    return res.end();
  }
  if (!authorized) return problem(res, 401, 'Authentication is required.');

  if (req.method === 'GET' && path === '/auth/me') return json(res, 200, user);

  if (req.method === 'GET' && path === '/stream') {
    // no-transform: the preview server's compression would otherwise hold the stream back.
    res.writeHead(200, {
      'Content-Type': 'text/event-stream',
      'Cache-Control': 'no-cache, no-transform',
    });
    res.write(': open\n\n');
    streams.add(res);
    res.on('close', () => streams.delete(res));
    return undefined;
  }

  if (req.method === 'GET' && path === '/tickets') {
    const statuses = url.searchParams.getAll('status');
    const page = Number(url.searchParams.get('page') ?? '0');
    const size = Number(url.searchParams.get('size') ?? '20');
    const matching = [...tickets.values()].filter(
      (t) => statuses.length === 0 || statuses.includes(t.status),
    );
    return json(res, 200, {
      content: matching.slice(page * size, (page + 1) * size),
      page,
      size,
      totalElements: matching.length,
      totalPages: Math.ceil(matching.length / size),
    });
  }

  const sla = path.match(/^\/tickets\/([^/]+)\/sla$/);
  if (req.method === 'GET' && sla) {
    return json(res, 200, {
      ticketId: sla[1],
      serverTime: new Date().toISOString(),
      current: null,
      nextWorkingTransitionAt: null,
      clockRunning: true,
      previousCycles: [],
    });
  }

  const move = path.match(/^\/tickets\/([^/]+)\/status-transitions$/);
  if (req.method === 'POST' && move) {
    const body = await readBody(req);
    const ticket = tickets.get(move[1]);
    if (ticket === undefined) return problem(res, 404, 'Ticket not found.');
    if (body.version !== ticket.version) {
      return problem(res, 409, 'The ticket was changed by someone else.');
    }
    const from = ticket.status;
    const moved = {
      ...ticket,
      status: body.target,
      version: ticket.version + 1,
      updatedAt: new Date().toISOString(),
    };
    tickets.set(moved.id, moved);
    json(res, 200, { ...moved, allowedTargets: [] });
    broadcast('ticket.status-changed', { ticketId: moved.id, from, to: moved.status });
    return undefined;
  }

  return problem(res, 404, `No mock for ${req.method} ${path}`);
});

server.listen(PORT, '127.0.0.1', () => {
  console.log(`E2E mock API on http://127.0.0.1:${PORT}`);
});
