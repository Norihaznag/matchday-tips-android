
const API_BASE = "https://api.football-data.org/v4";
const CORS_HEADERS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type",
  "Vary": "Origin"
};

function errorJson(message, status = 400) {
  return new Response(JSON.stringify({ error: message }), {
    status,
    headers: { ...CORS_HEADERS, "Content-Type": "application/json; charset=utf-8", "Cache-Control": "no-store" }
  });
}

function isAllowed(path) {
  return path === "/api/competitions" ||
    /^\/api\/competitions\/[A-Z0-9]{2,5}\/(matches|standings)$/.test(path) ||
    /^\/api\/matches\/\d+(\/head2head)?$/.test(path) ||
    /^\/api\/teams\/\d+\/matches$/.test(path);
}

function ttl(path) {
  if (path.endsWith("/head2head")) return 86400;
  if (path.endsWith("/standings")) return 7200;
  if (path === "/api/competitions") return 43200;
  if (path.includes("/teams/") && path.endsWith("/matches")) return 1800;
  if (path.includes("/matches/")) return 600;
  return 1200;
}

function safeQuery(path, source) {
  const allowed = path.endsWith("/matches")
    ? ["dateFrom", "dateTo", "status", "matchday", "stage", "group", "limit", "venue", "competitions"]
    : path.endsWith("/standings")
      ? ["season", "matchday", "date"]
      : path.endsWith("/head2head")
        ? ["limit"]
        : path.includes("/teams/")
          ? ["dateFrom", "dateTo", "status", "limit", "venue", "competitions"]
          : [];
  const out = new URLSearchParams();
  for (const key of allowed) {
    const value = source.get(key);
    if (value && value.length <= 40) out.set(key, value);
  }
  return out;
}

export default {
  async fetch(request, env, ctx) {
    const url = new URL(request.url);
    if (request.method === "OPTIONS") return new Response(null, { status: 204, headers: CORS_HEADERS });
    if (request.method !== "GET") return errorJson("Method not allowed.", 405);
    if (!isAllowed(url.pathname)) return errorJson("Unsupported route.", 404);
    if (!env.FOOTBALL_DATA_TOKEN) return errorJson("Football data service is not configured.", 503);

    const query = safeQuery(url.pathname, url.searchParams);
    const upstreamUrl = new URL(API_BASE + url.pathname.replace(/^\/api/, ""));
    upstreamUrl.search = query.toString();

    const cacheUrl = new URL(url.pathname + (query.toString() ? "?" + query.toString() : ""), "https://whispers-cache.invalid");
    const cacheKey = new Request(cacheUrl.toString(), { method: "GET" });
    const cached = await caches.default.match(cacheKey);
    if (cached) {
      const headers = new Headers(cached.headers);
      Object.entries(CORS_HEADERS).forEach(([key, value]) => headers.set(key, value));
      headers.set("X-Whispers-Cache", "HIT");
      return new Response(cached.body, { status: cached.status, headers });
    }

    const upstream = await fetch(upstreamUrl.toString(), {
      headers: { "X-Auth-Token": env.FOOTBALL_DATA_TOKEN, "Accept": "application/json" }
    });
    const body = await upstream.text();
    const headers = new Headers({
      ...CORS_HEADERS,
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": upstream.ok ? "public, max-age=" + ttl(url.pathname) : "no-store",
      "X-Content-Type-Options": "nosniff"
    });
    const response = new Response(body, { status: upstream.status, headers });
    if (upstream.ok) ctx.waitUntil(caches.default.put(cacheKey, response.clone()));
    return response;
  }
};
