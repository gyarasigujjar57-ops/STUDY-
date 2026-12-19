export interface Env {
  DB: D1Database;
  BOOTSTRAP_SECRET: string;
  PASSWORD_PEPPER: string;
  ADMIN_ORIGIN?: string;
}

interface D1Result<T = Record<string, unknown>> {
  results: T[];
  success: boolean;
  meta: { changes: number };
}
interface D1PreparedStatement {
  bind(...values: unknown[]): D1PreparedStatement;
  first<T = Record<string, unknown>>(): Promise<T | null>;
  all<T = Record<string, unknown>>(): Promise<D1Result<T>>;
  run(): Promise<D1Result>;
}
interface D1Database {
  prepare(query: string): D1PreparedStatement;
  batch<T = unknown>(statements: D1PreparedStatement[]): Promise<D1Result<T>[]>;
}

type UserRow = { id: string; email: string; display_name: string; password_hash: string; salt: string; role: string; active: number };
type SessionRow = { id: string; user_id: string; access_hash: string; refresh_hash: string; access_expires_at: number; refresh_expires_at: number; role: string; email: string; display_name: string };
type CourseRow = { id: string; title: string; description: string; status: string; created_at: number; updated_at: number };

const ACCESS_TTL = 15 * 60;
const REFRESH_TTL = 30 * 24 * 60 * 60;
const encoder = new TextEncoder();

function json(data: unknown, status = 200, headers: HeadersInit = {}): Response {
  return new Response(JSON.stringify(data), {
    status,
    headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store", ...headers },
  });
}
function cors(request: Request, env: Env): Headers {
  const origin = request.headers.get("Origin");
  const headers = new Headers({ "Vary": "Origin", "Access-Control-Allow-Methods": "GET,POST,PATCH,OPTIONS", "Access-Control-Allow-Headers": "Content-Type,Authorization,X-Bootstrap-Secret" });
  if (origin && env.ADMIN_ORIGIN && origin === env.ADMIN_ORIGIN) headers.set("Access-Control-Allow-Origin", origin);
  return headers;
}
function withCors(response: Response, headers: Headers): Response {
  const merged = new Headers(response.headers);
  headers.forEach((v, k) => merged.set(k, v));
  return new Response(response.body, { status: response.status, headers: merged });
}
function b64url(bytes: Uint8Array): string {
  let binary = "";
  for (const byte of bytes) binary += String.fromCharCode(byte);
  return btoa(binary).replace(/=/g, "").replace(/\+/g, "-").replace(/\//g, "_");
}
function randomToken(): string {
  return b64url(crypto.getRandomValues(new Uint8Array(32)));
}
async function digest(value: string): Promise<string> {
  const hash = await crypto.subtle.digest("SHA-256", encoder.encode(value));
  return b64url(new Uint8Array(hash));
}
async function passwordHash(password: string, salt: string, env: Env): Promise<string> {
  // Cloudflare Workers Web Crypto currently caps PBKDF2 at 100,000 iterations.
  // Keep this shared function identical for owner bootstrap and login verification.
  if (!env.PASSWORD_PEPPER || env.PASSWORD_PEPPER.length < 40) throw new Error("PASSWORD_PEPPER_NOT_CONFIGURED");
  const material = password + "\u0000" + env.PASSWORD_PEPPER;
  const key = await crypto.subtle.importKey("raw", encoder.encode(material), "PBKDF2", false, ["deriveBits"]);
  const bits = await crypto.subtle.deriveBits({ name: "PBKDF2", salt: encoder.encode(salt), iterations: 100000, hash: "SHA-256" }, key, 256);
  return b64url(new Uint8Array(bits));
}
function safeEqual(a: string, b: string): boolean {
  const aa = encoder.encode(a); const bb = encoder.encode(b);
  if (aa.length !== bb.length) return false;
  let diff = 0; for (let i = 0; i < aa.length; i++) diff |= aa[i] ^ bb[i];
  return diff === 0;
}
async function body(request: Request): Promise<Record<string, unknown>> {
  const value: unknown = await request.json();
  if (!value || typeof value !== "object" || Array.isArray(value)) throw new Error("INVALID_BODY");
  return value as Record<string, unknown>;
}
function text(value: unknown, max = 200): string {
  return typeof value === "string" ? value.trim().slice(0, max) : "";
}
function rawText(value: unknown, max = 256): string {
  return typeof value === "string" ? value.slice(0, max) : "";
}
async function rateLimit(env: Env, key: string): Promise<boolean> {
  const now = Math.floor(Date.now() / 1000);
  await env.DB.prepare("DELETE FROM login_attempts WHERE window_started_at < ?").bind(now - 900).run();
  const row = await env.DB.prepare("SELECT attempts, window_started_at FROM login_attempts WHERE attempt_key = ?").bind(key).first<{ attempts: number; window_started_at: number }>();
  if (row && row.window_started_at > now - 900 && row.attempts >= 8) return false;
  if (!row || row.window_started_at <= now - 900) {
    await env.DB.prepare("INSERT OR REPLACE INTO login_attempts(attempt_key, attempts, window_started_at) VALUES(?, 1, ?)").bind(key, now).run();
  } else {
    await env.DB.prepare("UPDATE login_attempts SET attempts = attempts + 1 WHERE attempt_key = ?").bind(key).run();
  }
  return true;
}
async function clearRateLimit(env: Env, key: string): Promise<void> {
  await env.DB.prepare("DELETE FROM login_attempts WHERE attempt_key = ?").bind(key).run();
}
async function createSession(env: Env, user: UserRow): Promise<Response> {
  const accessToken = randomToken(); const refreshToken = randomToken();
  const now = Math.floor(Date.now() / 1000);
  await env.DB.prepare("INSERT INTO sessions(id,user_id,access_hash,refresh_hash,access_expires_at,refresh_expires_at,created_at) VALUES(?,?,?,?,?,?,?)")
    .bind(crypto.randomUUID(), user.id, await digest(accessToken), await digest(refreshToken), now + ACCESS_TTL, now + REFRESH_TTL, now).run();
  return json({ accessToken, refreshToken, expiresAt: now + ACCESS_TTL, user: { id: user.id, displayName: user.display_name, email: user.email, roles: [user.role] } });
}
async function authenticate(request: Request, env: Env): Promise<SessionRow | null> {
  const token = request.headers.get("Authorization")?.replace(/^Bearer\s+/i, "") ?? "";
  if (!token) return null;
  const now = Math.floor(Date.now() / 1000);
  return env.DB.prepare("SELECT s.id,s.user_id,s.access_expires_at,u.role,u.email,u.display_name FROM sessions s JOIN users u ON u.id=s.user_id WHERE s.access_hash=? AND s.access_expires_at>? AND u.active=1")
    .bind(await digest(token), now).first<SessionRow>();
}
function adminOnly(session: SessionRow | null): boolean {
  return !!session && (session.role === "admin" || session.role === "owner");
}
async function handle(request: Request, env: Env): Promise<Response> {
  const url = new URL(request.url); const path = url.pathname; const method = request.method;
  if (method === "OPTIONS") return new Response(null, { status: 204 });
  if (method === "GET" && path === "/health") return json({ ok: true, service: "drs-study-world-api" });

  if (method === "POST" && path === "/v1/admin/bootstrap") {
    const data = await body(request);
    const supplied = text(request.headers.get("X-Bootstrap-Secret"), 512);
    if (!env.BOOTSTRAP_SECRET || !safeEqual(supplied, env.BOOTSTRAP_SECRET)) return json({ error: "NOT_AUTHORIZED" }, 401);
    const existing = await env.DB.prepare("SELECT id FROM users WHERE role IN ('admin','owner') LIMIT 1").first();
    if (existing) return json({ error: "BOOTSTRAP_CLOSED" }, 409);
    const email = text(data.email, 254).toLowerCase(); const name = text(data.displayName, 80); const password = rawText(data.password, 256);
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email) || name.length < 2 || password.length < 12) return json({ error: "INVALID_INPUT", message: "Valid email, display name and password of at least 12 characters are required." }, 400);
    const salt = randomToken(); const hash = await passwordHash(password, salt, env); const id = crypto.randomUUID();
    try {
      await env.DB.prepare("INSERT INTO users(id,email,display_name,password_hash,salt,role,active,created_at) VALUES(?,?,?,?,?,'owner',1,?)")
        .bind(id, email, name, hash, salt, Math.floor(Date.now() / 1000)).run();
    } catch { return json({ error: "ACCOUNT_CREATE_FAILED" }, 409); }
    const user: UserRow = { id, email, display_name: name, password_hash: hash, salt, role: "owner", active: 1 };
    return createSession(env, user);
  }

  if (method === "POST" && path === "/v1/auth/login") {
    const data = await body(request); const email = text(data.email, 254).toLowerCase(); const password = rawText(data.password, 256);
    const ip = request.headers.get("CF-Connecting-IP") ?? "unknown";
    const key = await digest(ip + ":" + email);
    if (!await rateLimit(env, key)) return json({ error: "TOO_MANY_ATTEMPTS" }, 429);
    const user = await env.DB.prepare("SELECT id,email,display_name,password_hash,salt,role,active FROM users WHERE email=?").bind(email).first<UserRow>();
    const candidate = user ? await passwordHash(password, user.salt, env) : await passwordHash(password || "invalid-password", "constant-dummy-salt", env);
    if (!user || !user.active || !safeEqual(candidate, user.password_hash)) return json({ error: "INVALID_CREDENTIALS" }, 401);
    await clearRateLimit(env, key);
    return createSession(env, user);
  }

  if (method === "POST" && path === "/v1/auth/refresh") {
    const data = await body(request); const token = text(data.refreshToken, 256); if (!token) return json({ error: "INVALID_TOKEN" }, 401);
    const now = Math.floor(Date.now() / 1000);
    const session = await env.DB.prepare("SELECT s.id,s.user_id,u.email,u.display_name,u.role,u.active FROM sessions s JOIN users u ON u.id=s.user_id WHERE s.refresh_hash=? AND s.refresh_expires_at>?")
      .bind(await digest(token), now).first<{id:string;user_id:string;email:string;display_name:string;role:string;active:number}>();
    if (!session || !session.active) return json({ error: "INVALID_TOKEN" }, 401);
    const accessToken = randomToken(); const refreshToken = randomToken();
    const oldRefreshHash = await digest(token);
    const rotated = await env.DB.prepare("UPDATE sessions SET access_hash=?,refresh_hash=?,access_expires_at=?,refresh_expires_at=? WHERE id=? AND refresh_hash=? AND refresh_expires_at>?")
      .bind(await digest(accessToken), await digest(refreshToken), now + ACCESS_TTL, now + REFRESH_TTL, session.id, oldRefreshHash, now).run();
    if (rotated.meta.changes !== 1) return json({ error: "INVALID_TOKEN" }, 401);
    return json({ accessToken, refreshToken, expiresAt: now + ACCESS_TTL, user: { id: session.user_id, displayName: session.display_name, email: session.email, roles: [session.role] } });
  }

  if (method === "POST" && path === "/v1/auth/logout") {
    const data = await body(request); const token = text(data.refreshToken, 256);
    if (token) await env.DB.prepare("DELETE FROM sessions WHERE refresh_hash=?").bind(await digest(token)).run();
    return json({ ok: true });
  }

  if (method === "GET" && path === "/v1/courses") {
    const result = await env.DB.prepare("SELECT id,title,description,updated_at FROM courses WHERE status = 'published' ORDER BY updated_at DESC").all<Pick<CourseRow, "id" | "title" | "description" | "updated_at">>();
    return json({ courses: result.results });
  }

  const session = await authenticate(request, env);
  if (method === "GET" && path === "/v1/me") {
    if (!session) return json({ error: "UNAUTHENTICATED" }, 401);
    return json({ user: { id: session.user_id, displayName: session.display_name, email: session.email, roles: [session.role] } });
  }

  if (path === "/v1/admin/courses") {
    if (!adminOnly(session)) return json({ error: "FORBIDDEN" }, session ? 403 : 401);
    if (method === "GET") {
      const result = await env.DB.prepare("SELECT id,title,description,status,created_at,updated_at FROM courses ORDER BY updated_at DESC").all<CourseRow>();
      return json({ courses: result.results });
    }
    if (method === "POST") {
      const data = await body(request); const title = text(data.title, 120); const description = text(data.description, 2000);
      if (title.length < 2) return json({ error: "INVALID_TITLE" }, 400);
      const id = crypto.randomUUID(); const now = Math.floor(Date.now() / 1000);
      await env.DB.prepare("INSERT INTO courses(id,title,description,status,created_by,created_at,updated_at) VALUES(?,?,?,'draft',?,?,?)")
        .bind(id, title, description, session!.user_id, now, now).run();
      await env.DB.prepare("INSERT INTO audit_events(id,actor_id,action,target_type,target_id,created_at) VALUES(?,?, 'course.create','course',?,?)")
        .bind(crypto.randomUUID(), session!.user_id, id, now).run();
      return json({ course: { id, title, description, status: "draft", created_at: now, updated_at: now } }, 201);
    }
  }

  const courseMatch = path.match(/^\/v1\/admin\/courses\/([a-f0-9-]+)$/i);
  if (courseMatch && method === "PATCH") {
    if (!adminOnly(session)) return json({ error: "FORBIDDEN" }, session ? 403 : 401);
    const data = await body(request); const id = courseMatch[1];
    const existing = await env.DB.prepare("SELECT id FROM courses WHERE id=?").bind(id).first();
    if (!existing) return json({ error: "NOT_FOUND" }, 404);
    const title = text(data.title, 120); const description = text(data.description, 2000);
    const status = text(data.status, 20);
    if (status && !["draft", "published", "archived"].includes(status)) return json({ error: "INVALID_STATUS" }, 400);
    if (title.length < 2 && "title" in data) return json({ error: "INVALID_TITLE" }, 400);
    const now = Math.floor(Date.now() / 1000);
    await env.DB.prepare("UPDATE courses SET title=COALESCE(?,title),description=COALESCE(?,description),status=COALESCE(?,status),updated_at=? WHERE id=?")
      .bind("title" in data ? title : null, "description" in data ? description : null, status || null, now, id).run();
    await env.DB.prepare("INSERT INTO audit_events(id,actor_id,action,target_type,target_id,created_at) VALUES(?,?, 'course.update','course',?,?)")
      .bind(crypto.randomUUID(), session!.user_id, id, now).run();
    return json({ ok: true });
  }

  // Admin content creation endpoints. Parent ownership is enforced by foreign keys.
  const learningAdmin = path.match(/^\/v1\/admin\/learning\/(subjects|chapters|lessons|resources|tests)$/);

  if (learningAdmin && method === "GET") {
    if (!adminOnly(session)) return json({ error: "FORBIDDEN" }, session ? 403 : 401);
    const kind = learningAdmin[1], parentKey = kind === "subjects" ? "courseId" : kind === "chapters" ? "subjectId" : "chapterId";
    const parentId = text(url.searchParams.get(parentKey), 64);
    if (!parentId) return json({ error: "PARENT_ID_REQUIRED", parentKey }, 400);
    const table = ({subjects:"subjects",chapters:"chapters",lessons:"lessons",resources:"learning_resources",tests:"tests"} as const)[kind as "subjects"|"chapters"|"lessons"|"resources"|"tests"];
    const column = kind === "subjects" ? "course_id" : kind === "chapters" ? "subject_id" : "chapter_id";
    const rows = await env.DB.prepare("SELECT * FROM "+table+" WHERE "+column+"=? ORDER BY sort_order,created_at").bind(parentId).all();
    return json({ items: rows.results });
  }
  if (learningAdmin && method === "POST") {
    if (!adminOnly(session)) return json({ error: "FORBIDDEN" }, session ? 403 : 401);
    const kind = learningAdmin[1];
    const data = await body(request);
    const title = text(data.title, 160);
    const description = text(data.description, 3000);
    if (title.length < 2) return json({ error: "INVALID_TITLE" }, 400);
    const id = crypto.randomUUID();
    const now = Math.floor(Date.now() / 1000);
    const order = Math.max(0, Math.min(100000, Number(data.sortOrder) || 0));
    if (kind === "subjects") {
      const courseId = text(data.courseId, 64);
      const parent = await env.DB.prepare("SELECT id FROM courses WHERE id=?").bind(courseId).first();
      if (!parent) return json({ error: "COURSE_NOT_FOUND" }, 404);
      await env.DB.prepare("INSERT INTO subjects(id,course_id,title,description,sort_order,status,created_at,updated_at) VALUES(?,?,?,?,?,'draft',?,?)").bind(id,courseId,title,description,order,now,now).run();
    } else if (kind === "chapters") {
      const subjectId = text(data.subjectId, 64);
      const parent = await env.DB.prepare("SELECT id FROM subjects WHERE id=?").bind(subjectId).first();
      if (!parent) return json({ error: "SUBJECT_NOT_FOUND" }, 404);
      await env.DB.prepare("INSERT INTO chapters(id,subject_id,title,description,sort_order,status,created_at,updated_at) VALUES(?,?,?,?,?,'draft',?,?)").bind(id,subjectId,title,description,order,now,now).run();
    } else if (kind === "lessons") {
      const chapterId = text(data.chapterId, 64);
      const parent = await env.DB.prepare("SELECT id FROM chapters WHERE id=?").bind(chapterId).first();
      if (!parent) return json({ error: "CHAPTER_NOT_FOUND" }, 404);
      const videoUrl = text(data.videoUrl, 2048);
      if (videoUrl && !/^https:\/\//i.test(videoUrl)) return json({ error: "HTTPS_VIDEO_URL_REQUIRED" }, 400);
      const duration = Math.max(0, Math.min(86400, Number(data.durationSeconds) || 0));
      await env.DB.prepare("INSERT INTO lessons(id,chapter_id,title,description,video_url,duration_seconds,sort_order,status,created_at,updated_at) VALUES(?,?,?,?,?,?,?,'draft',?,?)").bind(id,chapterId,title,description,videoUrl,duration,order,now,now).run();
    } else if (kind === "resources") {
      const chapterId = text(data.chapterId, 64);
      const parent = await env.DB.prepare("SELECT id FROM chapters WHERE id=?").bind(chapterId).first();
      if (!parent) return json({ error: "CHAPTER_NOT_FOUND" }, 404);
      const resourceType = text(data.resourceType, 10);
      const resourceUrl = text(data.resourceUrl, 2048);
      if (!["note","pdf","link"].includes(resourceType) || !/^https:\/\//i.test(resourceUrl)) return json({ error: "INVALID_RESOURCE" }, 400);
      await env.DB.prepare("INSERT INTO learning_resources(id,chapter_id,title,resource_type,resource_url,sort_order,status,created_at,updated_at) VALUES(?,?,?,?,?,?,'draft',?,?)").bind(id,chapterId,title,resourceType,resourceUrl,order,now,now).run();
    } else {
      const chapterId = text(data.chapterId, 64);
      const parent = await env.DB.prepare("SELECT id FROM chapters WHERE id=?").bind(chapterId).first();
      if (!parent) return json({ error: "CHAPTER_NOT_FOUND" }, 404);
      const duration = Math.max(0, Math.min(600, Number(data.durationMinutes) || 0));
      const marks = Math.max(0, Math.min(10000, Number(data.totalMarks) || 0));
      await env.DB.prepare("INSERT INTO tests(id,chapter_id,title,description,duration_minutes,total_marks,status,created_at,updated_at) VALUES(?,?,?,?,?,?,'draft',?,?)").bind(id,chapterId,title,description,duration,marks,now,now).run();
    }
    await env.DB.prepare("INSERT INTO audit_events(id,actor_id,action,target_type,target_id,created_at) VALUES(?,?,? ,?,?,?)")
      .bind(crypto.randomUUID(),session!.user_id,"learning."+kind.slice(0,-1)+".create",kind,id,now).run();
    return json({ id, kind, status: "draft" }, 201);
  }

  const learningPublish = path.match(/^\/v1\/admin\/learning\/(subjects|chapters|lessons|resources|tests)\/([a-f0-9-]+)$/i);
  if (learningPublish && method === "PATCH") {
    if (!adminOnly(session)) return json({ error: "FORBIDDEN" }, session ? 403 : 401);
    const kind = learningPublish[1];
    const id = learningPublish[2];
    const data = await body(request);
    const status = text(data.status, 20);
    if (!["draft","published","archived"].includes(status)) return json({ error: "INVALID_STATUS" }, 400);
    const table = ({subjects:"subjects",chapters:"chapters",lessons:"lessons",resources:"learning_resources",tests:"tests"} as const)[kind as "subjects"|"chapters"|"lessons"|"resources"|"tests"];
    const updated = await env.DB.prepare("UPDATE "+table+" SET status=?,updated_at=? WHERE id=?").bind(status,Math.floor(Date.now()/1000),id).run();
    if (updated.meta.changes !== 1) return json({ error: "NOT_FOUND" }, 404);
    return json({ ok: true, status });
  }

  if (method === "GET" && /^\/v1\/learning\/courses\/[a-f0-9-]+$/i.test(path)) {
    const courseId = path.split("/").pop()!;
    const course = await env.DB.prepare("SELECT id,title,description FROM courses WHERE id=? AND status='published'").bind(courseId).first<{id:string;title:string;description:string}>();
    if (!course) return json({ error: "NOT_FOUND" }, 404);
    const subjects = await env.DB.prepare("SELECT id,title,description,sort_order FROM subjects WHERE course_id=? AND status='published' ORDER BY sort_order,title").bind(courseId).all();
    const output = [];
    for (const subject of subjects.results as Array<{id:string;title:string;description:string;sort_order:number}>) {
      const chapters = await env.DB.prepare("SELECT id,title,description,sort_order FROM chapters WHERE subject_id=? AND status='published' ORDER BY sort_order,title").bind(subject.id).all();
      const chapterOutput = [];
      for (const chapter of chapters.results as Array<{id:string;title:string;description:string;sort_order:number}>) {
        const [lessons,resources,tests] = await Promise.all([
          env.DB.prepare("SELECT id,title,description,video_url,duration_seconds,sort_order FROM lessons WHERE chapter_id=? AND status='published' ORDER BY sort_order,title").bind(chapter.id).all(),
          env.DB.prepare("SELECT id,title,resource_type,resource_url,sort_order FROM learning_resources WHERE chapter_id=? AND status='published' ORDER BY sort_order,title").bind(chapter.id).all(),
          env.DB.prepare("SELECT id,title,description,duration_minutes,total_marks FROM tests WHERE chapter_id=? AND status='published' ORDER BY updated_at DESC").bind(chapter.id).all()
        ]);
        chapterOutput.push({...chapter,lessons:lessons.results,resources:resources.results,tests:tests.results});
      }
      output.push({...subject,chapters:chapterOutput});
    }
    return json({course,subjects:output});
  }

  return json({ error: "NOT_FOUND" }, 404);
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const headers = cors(request, env);
    try {
      const response = await handle(request, env);
      return withCors(response, headers);
    } catch (error) {
      console.error(JSON.stringify({ level: "error", message: error instanceof Error ? error.message : "unknown" }));
      return withCors(json({ error: "INTERNAL_ERROR" }, 500), headers);
    }
  },
};
