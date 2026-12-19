const ACCESS_TTL = 900;
const REFRESH_TTL = 2592000;
const enc = new TextEncoder();

function json(data, status = 200, headers = {}) {
  return new Response(JSON.stringify(data), { status, headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store", ...headers } });
}
function cors(request, env) {
  const origin = request.headers.get("Origin");
  const h = new Headers({ "Vary": "Origin", "Access-Control-Allow-Methods": "GET,POST,PUT,PATCH,DELETE,OPTIONS", "Access-Control-Allow-Headers": "Content-Type,Authorization,X-Bootstrap-Secret" });
  if (origin && env.ADMIN_ORIGIN && origin === env.ADMIN_ORIGIN) h.set("Access-Control-Allow-Origin", origin);
  return h;
}
function withCors(response, headers) {
  const merged = new Headers(response.headers);
  headers.forEach((v, k) => merged.set(k, v));
  return new Response(response.body, { status: response.status, headers: merged });
}
function b64url(bytes) {
  let binary = "";
  for (const byte of bytes) binary += String.fromCharCode(byte);
  return btoa(binary).replace(/=/g, "").replace(/\+/g, "-").replace(/\//g, "_");
}
function randomToken() { return b64url(crypto.getRandomValues(new Uint8Array(32))); }
async function digest(value) { return b64url(new Uint8Array(await crypto.subtle.digest("SHA-256", enc.encode(value)))); }
async function passwordHash(password, salt, env) {
  // Cloudflare Workers Web Crypto currently caps PBKDF2 at 100,000 iterations.
  // A separately stored Worker secret (pepper) adds protection against a D1-only leak.
  if (!env.PASSWORD_PEPPER || env.PASSWORD_PEPPER.length < 40) throw new Error("PASSWORD_PEPPER_NOT_CONFIGURED");
  const material = password + "\u0000" + env.PASSWORD_PEPPER;
  const key = await crypto.subtle.importKey("raw", enc.encode(material), "PBKDF2", false, ["deriveBits"]);
  const bits = await crypto.subtle.deriveBits({ name: "PBKDF2", salt: enc.encode(salt), iterations: 100000, hash: "SHA-256" }, key, 256);
  return b64url(new Uint8Array(bits));
}
function equal(a, b) {
  const aa = enc.encode(a), bb = enc.encode(b);
  if (aa.length !== bb.length) return false;
  let diff = 0; for (let i = 0; i < aa.length; i++) diff |= aa[i] ^ bb[i];
  return diff === 0;
}
async function body(request) {
  const value = await request.json();
  if (!value || typeof value !== "object" || Array.isArray(value)) throw new Error("INVALID_BODY");
  return value;
}
function text(value, max = 200) { return typeof value === "string" ? value.trim().slice(0, max) : ""; }
function rawText(value, max = 256) { return typeof value === "string" ? value.slice(0, max) : ""; }
function validHttpsUrl(value) {
  try { const parsed = new URL(value); return parsed.protocol === "https:" && !!parsed.hostname && !parsed.username && !parsed.password; }
  catch { return false; }
}
async function createSession(env, user) {
  const accessToken = randomToken(), refreshToken = randomToken(), now = Math.floor(Date.now() / 1000);
  await env.DB.prepare("INSERT INTO sessions(id,user_id,access_hash,refresh_hash,access_expires_at,refresh_expires_at,created_at) VALUES(?,?,?,?,?,?,?)")
    .bind(crypto.randomUUID(), user.id, await digest(accessToken), await digest(refreshToken), now + ACCESS_TTL, now + REFRESH_TTL, now).run();
  return json({ accessToken, refreshToken, expiresAt: now + ACCESS_TTL, user: { id: user.id, displayName: user.display_name, email: user.email, roles: [user.role] } });
}
async function authenticate(request, env) {
  const token = (request.headers.get("Authorization") || "").replace(/^Bearer\s+/i, "");
  if (!token) return null;
  const now = Math.floor(Date.now() / 1000);
  return env.DB.prepare("SELECT s.id,s.user_id,s.access_expires_at,u.role,u.email,u.display_name FROM sessions s JOIN users u ON u.id=s.user_id WHERE s.access_hash=? AND s.access_expires_at>? AND u.active=1")
    .bind(await digest(token), now).first();
}
function adminOnly(session) { return !!session && (session.role === "admin" || session.role === "owner"); }
async function rateLimit(env, key) {
  const now = Math.floor(Date.now() / 1000);
  await env.DB.prepare("DELETE FROM login_attempts WHERE window_started_at < ?").bind(now - 900).run();
  const row = await env.DB.prepare("SELECT attempts,window_started_at FROM login_attempts WHERE attempt_key=?").bind(key).first();
  if (row && row.window_started_at > now - 900 && row.attempts >= 8) return false;
  if (!row || row.window_started_at <= now - 900) {
    await env.DB.prepare("INSERT OR REPLACE INTO login_attempts(attempt_key,attempts,window_started_at) VALUES(?,1,?)").bind(key, now).run();
  } else {
    await env.DB.prepare("UPDATE login_attempts SET attempts=attempts+1 WHERE attempt_key=?").bind(key).run();
  }
  return true;
}
async function handle(request, env) {
  const url = new URL(request.url), path = url.pathname, method = request.method;
  if (method === "OPTIONS") return new Response(null, { status: 204 });
  if (method === "GET" && path === "/health") return json({ ok: true, service: "drs-study-world-api" });

  if (method === "POST" && path === "/v1/admin/bootstrap") {
    const data = await body(request);
    const supplied = text(request.headers.get("X-Bootstrap-Secret"), 512);
    if (!env.BOOTSTRAP_SECRET || !equal(supplied, env.BOOTSTRAP_SECRET)) return json({ error: "NOT_AUTHORIZED" }, 401);
    const existing = await env.DB.prepare("SELECT id FROM users WHERE role IN ('admin','owner') LIMIT 1").first();
    if (existing) return json({ error: "BOOTSTRAP_CLOSED" }, 409);
    const email = text(data.email, 254).toLowerCase(), name = text(data.displayName, 80), password = rawText(data.password, 256);
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email) || name.length < 2 || password.length < 12) return json({ error: "INVALID_INPUT", message: "Valid email, display name and password of at least 12 characters are required." }, 400);
    const salt = randomToken(), hash = await passwordHash(password, salt, env), id = crypto.randomUUID();
    try {
      await env.DB.prepare("INSERT INTO users(id,email,display_name,password_hash,salt,role,active,created_at) VALUES(?,?,?,?,?,'owner',1,?)")
        .bind(id, email, name, hash, salt, Math.floor(Date.now() / 1000)).run();
    } catch { return json({ error: "ACCOUNT_CREATE_FAILED" }, 409); }
    return createSession(env, { id, email, display_name: name, role: "owner" });
  }

  if (path === "/v1/admin/students" && method === "GET") {
    const session = await authenticate(request, env);
    if (!adminOnly(session)) return json({ error: "FORBIDDEN" }, session ? 403 : 401);
    const query = text(url.searchParams.get("q"), 100).replace(/[%_]/g, "");
    const page = Math.max(1, Math.min(100000, Number(url.searchParams.get("page")) || 1));
    const pageSize = Math.max(1, Math.min(100, Number(url.searchParams.get("pageSize")) || 25));
    const where = "role='student' AND (?='' OR display_name LIKE ? OR email LIKE ?)";
    const pattern = "%" + query + "%";
    const count = await env.DB.prepare("SELECT COUNT(*) AS total FROM users WHERE " + where).bind(query, pattern, pattern).first();
    const rows = await env.DB.prepare("SELECT id,email,display_name,active,created_at FROM users WHERE " + where + " ORDER BY created_at DESC LIMIT ? OFFSET ?")
      .bind(query, pattern, pattern, pageSize, (page - 1) * pageSize).all();
    return json({ students: rows.results, page, pageSize, total: count.total || 0 });
  }

  const studentMatch = path.match(/^\/v1\/admin\/students\/([a-f0-9-]+)$/i);
  if (studentMatch && method === "PATCH") {
    const session = await authenticate(request, env);
    if (!adminOnly(session)) return json({ error: "FORBIDDEN" }, session ? 403 : 401);
    const data = await body(request), id = studentMatch[1];
    if (typeof data.active !== "boolean") return json({ error: "ACTIVE_BOOLEAN_REQUIRED" }, 400);
    const student = await env.DB.prepare("SELECT id,role,active FROM users WHERE id=?").bind(id).first();
    if (!student || student.role !== "student") return json({ error: "STUDENT_NOT_FOUND" }, 404);
    const active = data.active ? 1 : 0, now = Math.floor(Date.now() / 1000);
    await env.DB.prepare("UPDATE users SET active=? WHERE id=? AND role='student'").bind(active, id).run();
    if (!active) await env.DB.prepare("DELETE FROM sessions WHERE user_id=?").bind(id).run();
    await env.DB.prepare("INSERT INTO audit_events(id,actor_id,action,target_type,target_id,created_at) VALUES(?,?,?,?,?,?)")
      .bind(crypto.randomUUID(), session.user_id, active ? "student.activate" : "student.deactivate", "student", id, now).run();
    return json({ ok: true, id, active: !!active });
  }

  if (method === "POST" && path === "/v1/admin/students/invitations") {
    const session = await authenticate(request, env);
    if (!adminOnly(session)) return json({ error: "FORBIDDEN" }, session ? 403 : 401);
    const data = await body(request);
    const email = text(data.email, 254).toLowerCase();
    const name = text(data.displayName, 80);
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email) || name.length < 2) {
      return json({ error: "INVALID_INPUT", message: "Valid email and display name are required." }, 400);
    }
    if (await env.DB.prepare("SELECT id FROM users WHERE email=?").bind(email).first()) {
      return json({ error: "EMAIL_ALREADY_REGISTERED" }, 409);
    }
    const token = randomToken(), tokenHash = await digest(token);
    const now = Math.floor(Date.now() / 1000), expiresAt = now + 86400;
    try {
      await env.DB.prepare("INSERT INTO student_invites(id,email,display_name,token_hash,created_by,created_at,expires_at) VALUES(?,?,?,?,?,?,?)")
        .bind(crypto.randomUUID(), email, name, tokenHash, session.user_id, now, expiresAt).run();
    } catch {
      return json({ error: "INVITATION_CREATE_FAILED" }, 409);
    }
    await env.DB.prepare("INSERT INTO audit_events(id,actor_id,action,target_type,target_id,created_at) VALUES(?,?,'student.invite','student_invite',?,?)")
      .bind(crypto.randomUUID(), session.user_id, tokenHash.slice(0, 16), now).run();
    return json({ invitationToken: token, email, displayName: name, expiresAt }, 201);
  }

  if (method === "POST" && path === "/v1/auth/register") {
    const data = await body(request);
    const ip = request.headers.get("CF-Connecting-IP") || "unknown";
    if (!await rateLimit(env, await digest("register:" + ip))) return json({ error: "TOO_MANY_ATTEMPTS" }, 429);
    const token = text(data.invitationToken, 256), password = rawText(data.password, 256);
    if (!token || password.length < 12 || password.length > 256) {
      return json({ error: "INVALID_INPUT", message: "A valid invitation and password of at least 12 characters are required." }, 400);
    }
    const tokenHash = await digest(token), now = Math.floor(Date.now() / 1000);
    const invite = await env.DB.prepare("SELECT id,email,display_name FROM student_invites WHERE token_hash=? AND used_at IS NULL AND expires_at>?")
      .bind(tokenHash, now).first();
    if (!invite) return json({ error: "INVITATION_INVALID_OR_EXPIRED" }, 400);
    const salt = randomToken(), hash = await passwordHash(password, salt, env), userId = crypto.randomUUID();
    try {
      await env.DB.batch([
        env.DB.prepare("INSERT INTO users(id,email,display_name,password_hash,salt,role,active,created_at) SELECT ?,email,display_name,?,?,'student',1,? FROM student_invites WHERE id=? AND used_at IS NULL AND expires_at>?")
          .bind(userId, hash, salt, now, invite.id, now),
        env.DB.prepare("UPDATE student_invites SET used_at=? WHERE id=? AND used_at IS NULL AND expires_at>?")
          .bind(now, invite.id, now)
      ]);
    } catch {
      return json({ error: "REGISTRATION_FAILED" }, 409);
    }
    const user = await env.DB.prepare("SELECT id,email,display_name,role FROM users WHERE id=?").bind(userId).first();
    if (!user) return json({ error: "INVITATION_INVALID_OR_EXPIRED" }, 400);
    await env.DB.prepare("DELETE FROM login_attempts WHERE attempt_key=?").bind(await digest("register:" + ip)).run();
    return createSession(env, user);
  }

  if (method === "POST" && path === "/v1/auth/login") {
    const data = await body(request), email = text(data.email, 254).toLowerCase(), password = rawText(data.password, 256);
    const ip = request.headers.get("CF-Connecting-IP") || "unknown", key = await digest(ip + ":" + email);
    if (!await rateLimit(env, key)) return json({ error: "TOO_MANY_ATTEMPTS" }, 429);
    const user = await env.DB.prepare("SELECT id,email,display_name,password_hash,salt,role,active FROM users WHERE email=?").bind(email).first();
    const candidate = user ? await passwordHash(password, user.salt, env) : await passwordHash(password || "invalid-password", "constant-dummy-salt", env);
    if (!user || !user.active || !equal(candidate, user.password_hash)) return json({ error: "INVALID_CREDENTIALS" }, 401);
    await env.DB.prepare("DELETE FROM login_attempts WHERE attempt_key=?").bind(key).run();
    return createSession(env, user);
  }

  if (method === "POST" && path === "/v1/auth/refresh") {
    const data = await body(request), token = text(data.refreshToken, 256);
    if (!token) return json({ error: "INVALID_TOKEN" }, 401);
    const now = Math.floor(Date.now() / 1000);
    const session = await env.DB.prepare("SELECT s.id,s.user_id,u.email,u.display_name,u.role,u.active FROM sessions s JOIN users u ON u.id=s.user_id WHERE s.refresh_hash=? AND s.refresh_expires_at>?")
      .bind(await digest(token), now).first();
    if (!session || !session.active) return json({ error: "INVALID_TOKEN" }, 401);
    const accessToken = randomToken(), refreshToken = randomToken();
    const oldRefreshHash = await digest(token);
    const rotated = await env.DB.prepare("UPDATE sessions SET access_hash=?,refresh_hash=?,access_expires_at=?,refresh_expires_at=? WHERE id=? AND refresh_hash=? AND refresh_expires_at>?")
      .bind(await digest(accessToken), await digest(refreshToken), now + ACCESS_TTL, now + REFRESH_TTL, session.id, oldRefreshHash, now).run();
    if (!rotated.meta || rotated.meta.changes !== 1) return json({ error: "INVALID_TOKEN" }, 401);
    return json({ accessToken, refreshToken, expiresAt: now + ACCESS_TTL, user: { id: session.user_id, displayName: session.display_name, email: session.email, roles: [session.role] } });
  }

  if (method === "POST" && path === "/v1/auth/logout") {
    const data = await body(request), token = text(data.refreshToken, 256);
    if (token) await env.DB.prepare("DELETE FROM sessions WHERE refresh_hash=?").bind(await digest(token)).run();
    return json({ ok: true });
  }

  const session = await authenticate(request, env);



  // Admin announcements and student notification inbox.
  if (path === "/v1/admin/announcements" && method === "GET") {
    if (!adminOnly(session)) return json({ error: "FORBIDDEN" }, session ? 403 : 401);
    const rows = await env.DB.prepare("SELECT a.id,a.title,a.message,a.audience,a.course_id,a.status,a.created_at,a.updated_at,c.title AS course_title FROM announcements a LEFT JOIN courses c ON c.id=a.course_id ORDER BY a.created_at DESC LIMIT 200").all();
    return json({ announcements: rows.results });
  }
  if (path === "/v1/admin/announcements" && method === "POST") {
    if (!adminOnly(session)) return json({ error: "FORBIDDEN" }, session ? 403 : 401);
    const data = await body(request), title = text(data.title, 120), message = text(data.message, 5000);
    const audience = text(data.audience, 20), courseId = text(data.courseId, 64), status = text(data.status, 20);
    if (title.length < 3 || message.length < 3 || !["all","course"].includes(audience) || !["draft","published","archived"].includes(status) || (audience === "course" && !courseId)) return json({ error: "INVALID_ANNOUNCEMENT" }, 400);
    if (audience === "course" && !await env.DB.prepare("SELECT id FROM courses WHERE id=?").bind(courseId).first()) return json({ error: "COURSE_NOT_FOUND" }, 404);
    const id = crypto.randomUUID(), now = Math.floor(Date.now()/1000);
    await env.DB.prepare("INSERT INTO announcements(id,title,message,audience,course_id,status,created_by,created_at,updated_at) VALUES(?,?,?,?,?,?,?,?,?)")
      .bind(id,title,message,audience,audience === "course" ? courseId : null,status,session.user_id,now,now).run();
    await env.DB.prepare("INSERT INTO audit_events(id,actor_id,action,target_type,target_id,created_at) VALUES(?,?,?,?,?,?)")
      .bind(crypto.randomUUID(),session.user_id,"announcement.create","announcement",id,now).run();
    return json({ ok:true,id },201);
  }
  const announcementMatch = path.match(/^\/v1\/admin\/announcements\/([a-f0-9-]+)$/i);
  if (announcementMatch && method === "PATCH") {
    if (!adminOnly(session)) return json({ error: "FORBIDDEN" }, session ? 403 : 401);
    const data = await body(request), id = announcementMatch[1], status = text(data.status,20);
    if (!["draft","published","archived"].includes(status)) return json({ error:"INVALID_STATUS" },400);
    const now = Math.floor(Date.now()/1000);
    const result = await env.DB.prepare("UPDATE announcements SET status=?,updated_at=? WHERE id=?").bind(status,now,id).run();
    if (!result.meta || result.meta.changes !== 1) return json({ error:"NOT_FOUND" },404);
    await env.DB.prepare("INSERT INTO audit_events(id,actor_id,action,target_type,target_id,created_at) VALUES(?,?,?,?,?,?)")
      .bind(crypto.randomUUID(),session.user_id,"announcement.status","announcement",id,now).run();
    return json({ok:true,status});
  }
  if (path === "/v1/announcements" && method === "GET") {
    if (!session) return json({error:"UNAUTHENTICATED"},401);
    const rows = await env.DB.prepare(`
      SELECT a.id,a.title,a.message,a.audience,a.created_at,
      CASE WHEN r.read_at IS NULL THEN 0 ELSE 1 END AS is_read,r.read_at
      FROM announcements a
      LEFT JOIN announcement_reads r ON r.announcement_id=a.id AND r.student_id=?
      WHERE a.status='published' AND (a.audience='all' OR EXISTS (
        SELECT 1 FROM course_enrollments e WHERE e.student_id=? AND e.course_id=a.course_id AND e.status='active'
      ))
      ORDER BY a.created_at DESC LIMIT 100
    `).bind(session.user_id,session.user_id).all();
    return json({announcements:rows.results,unread:rows.results.filter(x=>!x.is_read).length});
  }
  const readMatch = path.match(/^\/v1\/announcements\/([a-f0-9-]+)\/read$/i);
  if (readMatch && method === "POST") {
    if (!session) return json({error:"UNAUTHENTICATED"},401);
    const id=readMatch[1], now=Math.floor(Date.now()/1000);
    const visible=await env.DB.prepare("SELECT id FROM announcements a WHERE id=? AND status='published' AND (audience='all' OR EXISTS (SELECT 1 FROM course_enrollments e WHERE e.student_id=? AND e.course_id=a.course_id AND e.status='active'))").bind(id,session.user_id).first();
    if (!visible) return json({error:"NOT_FOUND"},404);
    await env.DB.prepare("INSERT OR IGNORE INTO announcement_reads(announcement_id,student_id,read_at) VALUES(?,?,?)").bind(id,session.user_id,now).run();
    return json({ok:true});
  }

  
  
  // Timetable: admin manages weekly schedule; students see general and enrolled-course entries.
  if (path === "/v1/admin/timetable" && method === "GET") {
    if (!adminOnly(session)) return json({error:"FORBIDDEN"}, session ? 403 : 401);
    const rows = await env.DB.prepare("SELECT t.*,c.title AS course_title FROM timetable_entries t LEFT JOIN courses c ON c.id=t.course_id ORDER BY t.day_of_week,t.start_time LIMIT 500").all();
    return json({entries:rows.results});
  }
  if (path === "/v1/admin/timetable" && method === "POST") {
    if (!adminOnly(session)) return json({error:"FORBIDDEN"}, session ? 403 : 401);
    const data=await body(request), title=text(data.title,120), description=text(data.description,1000);
    const day=Number(data.dayOfWeek), start=text(data.startTime,5), end=text(data.endTime,5), courseId=text(data.courseId,64);
    const timePattern=/^(?:[01]\d|2[0-3]):[0-5]\d$/;
    if(title.length<3 || !Number.isInteger(day) || day<1 || day>7 || !timePattern.test(start) || !timePattern.test(end) || start>=end) return json({error:"INVALID_TIMETABLE_ENTRY"},400);
    if(courseId && !await env.DB.prepare("SELECT id FROM courses WHERE id=?").bind(courseId).first()) return json({error:"COURSE_NOT_FOUND"},404);
    const id=crypto.randomUUID(), now=Math.floor(Date.now()/1000);
    await env.DB.prepare("INSERT INTO timetable_entries(id,title,description,day_of_week,start_time,end_time,course_id,created_by,created_at,updated_at) VALUES(?,?,?,?,?,?,?,?,?,?)")
      .bind(id,title,description,day,start,end,courseId||null,session.user_id,now,now).run();
    await env.DB.prepare("INSERT INTO audit_events(id,actor_id,action,target_type,target_id,created_at) VALUES(?,?,?,?,?,?)")
      .bind(crypto.randomUUID(),session.user_id,"timetable.create","timetable_entry",id,now).run();
    return json({ok:true,id},201);
  }
  const timetableDelete=path.match(/^\/v1\/admin\/timetable\/([a-f0-9-]+)$/i);
  if (timetableDelete && method==="DELETE") {
    if (!adminOnly(session)) return json({error:"FORBIDDEN"}, session ? 403 : 401);
    const result=await env.DB.prepare("DELETE FROM timetable_entries WHERE id=?").bind(timetableDelete[1]).run();
    if (!result.meta || result.meta.changes!==1) return json({error:"NOT_FOUND"},404);
    await env.DB.prepare("INSERT INTO audit_events(id,actor_id,action,target_type,target_id,created_at) VALUES(?,?,?,?,?,?)")
      .bind(crypto.randomUUID(),session.user_id,"timetable.delete","timetable_entry",timetableDelete[1],Math.floor(Date.now()/1000)).run();
    return json({ok:true});
  }
  if (path === "/v1/timetable" && method === "GET") {
    if (!session) return json({error:"UNAUTHENTICATED"},401);
    const rows=await env.DB.prepare(`
      SELECT t.id,t.title,t.description,t.day_of_week,t.start_time,t.end_time,t.course_id,c.title AS course_title
      FROM timetable_entries t LEFT JOIN courses c ON c.id=t.course_id
      WHERE t.course_id IS NULL OR EXISTS (
        SELECT 1 FROM course_enrollments e WHERE e.student_id=? AND e.course_id=t.course_id AND e.status='active'
      )
      ORDER BY t.day_of_week,t.start_time LIMIT 300
    `).bind(session.user_id).all();
    return json({entries:rows.results});
  }


  // Attendance: admin creates dated sessions and marks enrolled learners; students see their own history.
  if (path === "/v1/admin/attendance/sessions" && method === "GET") {
    if (!adminOnly(session)) return json({error:"FORBIDDEN"}, session ? 403 : 401);
    const date=text(url.searchParams.get("date"),10), courseId=text(url.searchParams.get("courseId"),64);
    const rows=await env.DB.prepare(`
      SELECT s.id,s.title,s.session_date,s.course_id,c.title AS course_title,s.created_at,
      (SELECT COUNT(*) FROM attendance_records r WHERE r.session_id=s.id) AS marked_count,
      (SELECT COUNT(*) FROM attendance_records r WHERE r.session_id=s.id AND r.status='present') AS present_count
      FROM attendance_sessions s LEFT JOIN courses c ON c.id=s.course_id
      WHERE (?='' OR s.session_date=?) AND (?='' OR s.course_id=?)
      ORDER BY s.session_date DESC,s.created_at DESC LIMIT 200
    `).bind(date,date,courseId,courseId).all();
    return json({sessions:rows.results});
  }
  if (path === "/v1/admin/attendance/sessions" && method === "POST") {
    if (!adminOnly(session)) return json({error:"FORBIDDEN"}, session ? 403 : 401);
    const data=await body(request), title=text(data.title,120), date=text(data.date,10), courseId=text(data.courseId,64);
    if(title.length<3 || !/^\\d{4}-\\d{2}-\\d{2}$/.test(date) || Number.isNaN(Date.parse(date+"T00:00:00Z"))) return json({error:"INVALID_ATTENDANCE_SESSION"},400);
    if(courseId && !await env.DB.prepare("SELECT id FROM courses WHERE id=?").bind(courseId).first()) return json({error:"COURSE_NOT_FOUND"},404);
    const id=crypto.randomUUID(), now=Math.floor(Date.now()/1000);
    await env.DB.prepare("INSERT INTO attendance_sessions(id,title,session_date,course_id,created_by,created_at) VALUES(?,?,?,?,?,?)")
      .bind(id,title,date,courseId||null,session.user_id,now).run();
    await env.DB.prepare("INSERT INTO audit_events(id,actor_id,action,target_type,target_id,created_at) VALUES(?,?,?,?,?,?)")
      .bind(crypto.randomUUID(),session.user_id,"attendance.session.create","attendance_session",id,now).run();
    return json({ok:true,id},201);
  }
  const attendanceRoster=path.match(/^\\/v1\\/admin\\/attendance\\/sessions\\/([a-f0-9-]+)\\/roster$/i);
  if (attendanceRoster && method==="GET") {
    if (!adminOnly(session)) return json({error:"FORBIDDEN"}, session ? 403 : 401);
    const sid=attendanceRoster[1];
    const sessionRow=await env.DB.prepare("SELECT id,course_id FROM attendance_sessions WHERE id=?").bind(sid).first();
    if(!sessionRow) return json({error:"NOT_FOUND"},404);
    const rows=await env.DB.prepare(`
      SELECT u.id AS student_id,u.display_name,u.email,r.status,r.note
      FROM users u
      LEFT JOIN attendance_records r ON r.student_id=u.id AND r.session_id=?
      WHERE u.role='student' AND u.active=1 AND (? IS NULL OR EXISTS (
        SELECT 1 FROM course_enrollments e WHERE e.student_id=u.id AND e.course_id=? AND e.status='active'
      ))
      ORDER BY u.display_name LIMIT 1000
    `).bind(sid,sessionRow.course_id,sessionRow.course_id).all();
    return json({students:rows.results});
  }
  const attendanceSave=path.match(/^\\/v1\\/admin\\/attendance\\/sessions\\/([a-f0-9-]+)\\/records$/i);
  if (attendanceSave && method==="PUT") {
    if (!adminOnly(session)) return json({error:"FORBIDDEN"}, session ? 403 : 401);
    const sid=attendanceSave[1], data=await body(request), records=Array.isArray(data.records)?data.records:[];
    const sessionRow=await env.DB.prepare("SELECT id,course_id FROM attendance_sessions WHERE id=?").bind(sid).first();
    if(!sessionRow) return json({error:"NOT_FOUND"},404);
    if(records.length>1000) return json({error:"TOO_MANY_RECORDS"},400);
    const now=Math.floor(Date.now()/1000); let saved=0;
    for(const item of records){
      const studentId=text(item.studentId,64), status=text(item.status,10), note=text(item.note,300);
      if(!studentId || !["present","absent","late"].includes(status)) return json({error:"INVALID_ATTENDANCE_RECORD"},400);
      const eligible=await env.DB.prepare("SELECT id FROM users WHERE id=? AND role='student' AND active=1").bind(studentId).first();
      if(!eligible) return json({error:"STUDENT_NOT_FOUND"},404);
      if(sessionRow.course_id && !await env.DB.prepare("SELECT id FROM course_enrollments WHERE student_id=? AND course_id=? AND status='active'").bind(studentId,sessionRow.course_id).first()) return json({error:"STUDENT_NOT_ENROLLED"},403);
      await env.DB.prepare("INSERT INTO attendance_records(session_id,student_id,status,note,marked_by,marked_at) VALUES(?,?,?,?,?,?) ON CONFLICT(session_id,student_id) DO UPDATE SET status=excluded.status,note=excluded.note,marked_by=excluded.marked_by,marked_at=excluded.marked_at")
        .bind(sid,studentId,status,note,session.user_id,now).run(); saved++;
    }
    await env.DB.prepare("INSERT INTO audit_events(id,actor_id,action,target_type,target_id,created_at) VALUES(?,?,?,?,?,?)")
      .bind(crypto.randomUUID(),session.user_id,"attendance.records.save","attendance_session",sid,now).run();
    return json({ok:true,saved});
  }
  if (path === "/v1/attendance" && method==="GET") {
    if (!session) return json({error:"UNAUTHENTICATED"},401);
    const rows=await env.DB.prepare(`
      SELECT s.id AS session_id,s.title,s.session_date,r.status,r.note,r.marked_at,c.title AS course_title
      FROM attendance_records r JOIN attendance_sessions s ON s.id=r.session_id
      LEFT JOIN courses c ON c.id=s.course_id
      WHERE r.student_id=? ORDER BY s.session_date DESC,s.created_at DESC LIMIT 300
    `).bind(session.user_id).all();
    const totals=await env.DB.prepare("SELECT COUNT(*) AS total,SUM(CASE WHEN status='present' THEN 1 ELSE 0 END) AS present,SUM(CASE WHEN status='late' THEN 1 ELSE 0 END) AS late FROM attendance_records WHERE student_id=?").bind(session.user_id).first();
    return json({records:rows.results,summary:{total:Number(totals.total)||0,present:Number(totals.present)||0,late:Number(totals.late)||0}});
  }

// Student test history and admin-wide result review.
  if (method === "GET" && path === "/v1/test-attempts") {
    if (!session) return json({ error: "UNAUTHENTICATED" }, 401);
    const rows = await env.DB.prepare(`
      SELECT a.id,a.test_id,a.status,a.score,a.total_marks,a.correct_count,a.incorrect_count,a.unanswered_count,a.started_at,a.submitted_at,t.title AS test_title
      FROM test_attempts a JOIN tests t ON t.id=a.test_id
      WHERE a.student_id=? AND a.status IN ('submitted','expired')
      ORDER BY COALESCE(a.submitted_at,a.started_at) DESC LIMIT 100
    `).bind(session.user_id).all();
    return json({ attempts: rows.results });
  }

  if (method === "GET" && path === "/v1/admin/test-attempts") {
    if (!adminOnly(session)) return json({ error: "FORBIDDEN" }, session ? 403 : 401);
    const testId=text(url.searchParams.get("testId"),64), studentId=text(url.searchParams.get("studentId"),64);
    const page=Math.max(1,Math.min(10000,Number(url.searchParams.get("page"))||1));
    const pageSize=Math.max(1,Math.min(100,Number(url.searchParams.get("pageSize"))||50));
    const where="(?='' OR a.test_id=?) AND (?='' OR a.student_id=?)";
    const total=await env.DB.prepare("SELECT COUNT(*) AS total FROM test_attempts a WHERE "+where).bind(testId,testId,studentId,studentId).first();
    const rows=await env.DB.prepare(`
      SELECT a.id,a.test_id,a.student_id,a.status,a.score,a.total_marks,a.correct_count,a.incorrect_count,a.unanswered_count,a.started_at,a.submitted_at,
      t.title AS test_title,u.display_name AS student_name,u.email AS student_email
      FROM test_attempts a JOIN tests t ON t.id=a.test_id JOIN users u ON u.id=a.student_id
      WHERE ${where} ORDER BY COALESCE(a.submitted_at,a.started_at) DESC LIMIT ? OFFSET ?
    `).bind(testId,testId,studentId,studentId,pageSize,(page-1)*pageSize).all();
    return json({attempts:rows.results,total:Number(total.total)||0,page,pageSize});
  }

  // Admin question bank across course -> subject -> chapter -> test hierarchy.
  if (method === "GET" && path === "/v1/admin/question-bank") {
    if (!adminOnly(session)) return json({ error: "FORBIDDEN" }, session ? 403 : 401);
    const courseId=text(url.searchParams.get("courseId"),64),subjectId=text(url.searchParams.get("subjectId"),64);
    const chapterId=text(url.searchParams.get("chapterId"),64),testId=text(url.searchParams.get("testId"),64);
    const q=text(url.searchParams.get("q"),160).replace(/[%_]/g,"");
    const page=Math.max(1,Math.min(10000,Number(url.searchParams.get("page"))||1));
    const pageSize=Math.max(1,Math.min(100,Number(url.searchParams.get("pageSize"))||50));
    const where="(?='' OR c.id=?) AND (?='' OR s.id=?) AND (?='' OR ch.id=?) AND (?='' OR t.id=?) AND (?='' OR q.question_text LIKE ?)";
    const pattern="%"+q+"%";
    const from=" FROM test_questions q JOIN tests t ON t.id=q.test_id JOIN chapters ch ON ch.id=t.chapter_id JOIN subjects s ON s.id=ch.subject_id JOIN courses c ON c.id=s.course_id WHERE "+where;
    const total=await env.DB.prepare("SELECT COUNT(*) AS total"+from).bind(courseId,courseId,subjectId,subjectId,chapterId,chapterId,testId,testId,q,pattern).first();
    const rows=await env.DB.prepare("SELECT q.id,q.test_id,q.question_text,q.options_json,q.correct_option,q.explanation,q.marks,q.sort_order,t.title AS test_title,ch.id AS chapter_id,ch.title AS chapter_title,s.id AS subject_id,s.title AS subject_title,c.id AS course_id,c.title AS course_title"+from+" ORDER BY c.title,s.sort_order,ch.sort_order,t.title,q.sort_order,q.id LIMIT ? OFFSET ?")
      .bind(courseId,courseId,subjectId,subjectId,chapterId,chapterId,testId,testId,q,pattern,pageSize,(page-1)*pageSize).all();
    return json({questions:rows.results,total:Number(total.total)||0,page,pageSize});
  }

  // Aggregated test analytics for administrators.
  if (method === "GET" && path === "/v1/admin/test-analytics") {
    if (!adminOnly(session)) return json({ error: "FORBIDDEN" }, session ? 403 : 401);
    const courseId=text(url.searchParams.get("courseId"),64);
    const courseFilter="(?='' OR c.id=?)";
    const summary=await env.DB.prepare(`
      SELECT COUNT(DISTINCT t.id) AS tests,
      COUNT(a.id) AS attempts,
      COUNT(DISTINCT a.student_id) AS students,
      ROUND(AVG(CASE WHEN a.status='submitted' AND a.total_marks>0 THEN a.score*100.0/a.total_marks END),2) AS average_percentage,
      SUM(CASE WHEN a.status='submitted' AND a.score>=t.pass_marks THEN 1 ELSE 0 END) AS passed,
      SUM(CASE WHEN a.status='submitted' AND a.score<t.pass_marks THEN 1 ELSE 0 END) AS failed
      FROM tests t JOIN chapters ch ON ch.id=t.chapter_id JOIN subjects s ON s.id=ch.subject_id JOIN courses c ON c.id=s.course_id
      LEFT JOIN test_attempts a ON a.test_id=t.id
      WHERE ${courseFilter} AND t.status='published'
    `).bind(courseId,courseId).first();
    const rows=await env.DB.prepare(`
      SELECT t.id,t.title,c.title AS course_title,s.title AS subject_title,ch.title AS chapter_title,
      COUNT(a.id) AS attempts,COUNT(DISTINCT a.student_id) AS students,
      ROUND(AVG(CASE WHEN a.status='submitted' AND a.total_marks>0 THEN a.score*100.0/a.total_marks END),2) AS average_percentage,
      SUM(CASE WHEN a.status='submitted' AND a.score>=t.pass_marks THEN 1 ELSE 0 END) AS passed,
      SUM(CASE WHEN a.status='submitted' AND a.score<t.pass_marks THEN 1 ELSE 0 END) AS failed
      FROM tests t JOIN chapters ch ON ch.id=t.chapter_id JOIN subjects s ON s.id=ch.subject_id JOIN courses c ON c.id=s.course_id
      LEFT JOIN test_attempts a ON a.test_id=t.id
      WHERE ${courseFilter} AND t.status='published'
      GROUP BY t.id ORDER BY attempts DESC,t.title LIMIT 100
    `).bind(courseId,courseId).all();
    return json({summary:{tests:Number(summary.tests)||0,attempts:Number(summary.attempts)||0,students:Number(summary.students)||0,averagePercentage:Number(summary.average_percentage)||0,passed:Number(summary.passed)||0,failed:Number(summary.failed)||0},tests:rows.results});
  }

  // Student test catalogue and server-graded exam attempts.
  if (method === "GET" && path === "/v1/tests") {
    if (!session) return json({ error: "UNAUTHENTICATED" }, 401);
    const rows = await env.DB.prepare(`
      SELECT t.id,t.title,t.description,t.duration_minutes,t.total_marks,t.is_free AS test_is_free,t.negative_marking,t.pass_marks,t.max_attempts,t.shuffle_questions,t.auto_submit,t.available_from,t.available_until,
      c.id AS course_id,c.title AS course_title,
      CASE WHEN (? IN ('admin','owner')) OR ((c.is_free=1 OR e.status='active') AND t.is_free=1) THEN 1 ELSE 0 END AS unlocked
      FROM tests t
      JOIN chapters ch ON ch.id=t.chapter_id AND ch.status='published'
      JOIN subjects s ON s.id=ch.subject_id AND s.status='published'
      JOIN courses c ON c.id=s.course_id AND c.status='published'
      LEFT JOIN course_enrollments e ON e.course_id=c.id AND e.student_id=? AND e.status='active'
      WHERE t.status='published'
      ORDER BY t.updated_at DESC
    `).bind(session.role,session.user_id).all();
    return json({ tests: rows.results });
  }

  const studentTest = path.match(/^\/v1\/tests\/([a-f0-9-]+)$/i);
  if (studentTest && method === "GET") {
    if (!session) return json({ error: "UNAUTHENTICATED" }, 401);
    const testId = studentTest[1];
    const test = await env.DB.prepare(`
      SELECT t.id,t.title,t.description,t.duration_minutes,t.total_marks,t.is_free AS test_is_free,t.negative_marking,t.pass_marks,t.max_attempts,t.shuffle_questions,t.auto_submit,t.available_from,t.available_until,
      c.is_free AS course_is_free
      FROM tests t JOIN chapters ch ON ch.id=t.chapter_id
      JOIN subjects s ON s.id=ch.subject_id JOIN courses c ON c.id=s.course_id
      WHERE t.id=? AND t.status='published' AND ch.status='published' AND s.status='published' AND c.status='published'
    `).bind(testId).first();
    if (!test) return json({ error: "TEST_NOT_FOUND" }, 404);
    const enrollment = Number(test.course_is_free)===1 || adminOnly(session) ? true :
      !!(await env.DB.prepare("SELECT e.id FROM course_enrollments e JOIN chapters ch ON ch.id=? JOIN subjects s ON s.id=ch.subject_id WHERE e.course_id=s.course_id AND e.student_id=? AND e.status='active'").bind((await env.DB.prepare("SELECT chapter_id FROM tests WHERE id=?").bind(testId).first()).chapter_id,session.user_id).first());
    if (!enrollment) return json({ error: "COURSE_LOCKED" }, 403);
    if (Number(test.test_is_free)===0 && !adminOnly(session)) return json({ error: "PAID_TEST_LOCKED" }, 403);
    const questions = await env.DB.prepare("SELECT id,question_text,options_json,marks,sort_order FROM test_questions WHERE test_id=? ORDER BY sort_order,id").bind(testId).all();
    return json({ test, questions: questions.results.map(q => ({...q, options: JSON.parse(q.options_json || "[]")})) });
  }

  const testAttemptStart = path.match(/^\/v1\/tests\/([a-f0-9-]+)\/attempts$/i);
  if (testAttemptStart && method === "POST") {
    if (!session) return json({ error: "UNAUTHENTICATED" }, 401);
    const testId = testAttemptStart[1], now = Math.floor(Date.now()/1000);
    const test = await env.DB.prepare(`
      SELECT t.id,t.max_attempts,t.available_from,t.available_until,t.is_free,c.is_free AS course_is_free
      FROM tests t JOIN chapters ch ON ch.id=t.chapter_id JOIN subjects s ON s.id=ch.subject_id
      JOIN courses c ON c.id=s.course_id
      WHERE t.id=? AND t.status='published' AND ch.status='published' AND s.status='published' AND c.status='published'
    `).bind(testId).first();
    if (!test) return json({ error: "TEST_NOT_FOUND" }, 404);
    if (Number(test.course_is_free)!==1 && !adminOnly(session)) {
      const enrolled = await env.DB.prepare("SELECT e.id FROM course_enrollments e JOIN subjects s ON s.course_id=e.course_id JOIN chapters ch ON ch.subject_id=s.id JOIN tests t ON t.chapter_id=ch.id WHERE t.id=? AND e.student_id=? AND e.status='active'").bind(testId,session.user_id).first();
      if (!enrolled) return json({ error: "COURSE_LOCKED" }, 403);
    }
    if (Number(test.is_free)===0 && !adminOnly(session)) return json({ error: "PAID_TEST_LOCKED" }, 403);
    if (test.available_from && now < test.available_from) return json({ error: "TEST_NOT_STARTED" }, 403);
    if (test.available_until && now > test.available_until) return json({ error: "TEST_CLOSED" }, 403);
    const count = await env.DB.prepare("SELECT COUNT(*) AS total FROM test_attempts WHERE test_id=? AND student_id=?").bind(testId,session.user_id).first();
    if (Number(count.total)>=Math.max(1,Number(test.max_attempts)||1)) return json({ error: "MAX_ATTEMPTS_REACHED" }, 409);
    const questionCount = await env.DB.prepare("SELECT COUNT(*) AS total FROM test_questions WHERE test_id=?").bind(testId).first();
    if (!Number(questionCount.total)) return json({ error: "TEST_HAS_NO_QUESTIONS" }, 409);
    const attemptId=crypto.randomUUID();
    await env.DB.prepare("INSERT INTO test_attempts(id,test_id,student_id,status,started_at) VALUES(?,?,?,'started',?)").bind(attemptId,testId,session.user_id,now).run();
    return json({ attemptId,startedAt:now,questionCount:Number(questionCount.total) },201);
  }

  const testAttemptSubmit = path.match(/^\/v1\/tests\/([a-f0-9-]+)\/attempts\/([a-f0-9-]+)\/submit$/i);
  if (testAttemptSubmit && method === "POST") {
    if (!session) return json({ error: "UNAUTHENTICATED" }, 401);
    const testId=testAttemptSubmit[1],attemptId=testAttemptSubmit[2],data=await body(request),now=Math.floor(Date.now()/1000);
    const attempt=await env.DB.prepare("SELECT id,status,started_at FROM test_attempts WHERE id=? AND test_id=? AND student_id=?").bind(attemptId,testId,session.user_id).first();
    if (!attempt) return json({ error: "ATTEMPT_NOT_FOUND" },404);
    if (attempt.status!=="started") return json({ error: "ATTEMPT_ALREADY_SUBMITTED" },409);
    const test=await env.DB.prepare("SELECT duration_minutes,negative_marking,pass_marks FROM tests WHERE id=? AND status='published'").bind(testId).first();
    if (!test) return json({ error:"TEST_NOT_FOUND" },404);
    const answers=data.answers && typeof data.answers==="object" && !Array.isArray(data.answers) ? data.answers : {};
    const rows=await env.DB.prepare("SELECT id,question_text,options_json,correct_option,explanation,marks FROM test_questions WHERE test_id=? ORDER BY sort_order,id").bind(testId).all();
    const known=new Set(rows.results.map(q=>q.id));
    for(const key of Object.keys(answers)) if(!known.has(key)) return json({error:"UNKNOWN_QUESTION",questionId:key},400);
    const durationSeconds=Math.max(0,Number(test.duration_minutes)||0)*60;
    if(durationSeconds>0 && now-attempt.started_at>durationSeconds+30) return json({error:"ATTEMPT_TIME_EXPIRED"},409);
    let score=0,correct=0,incorrect=0,unanswered=0,totalMarks=0;
    const review=[];
    for(const q of rows.results){
      const options=JSON.parse(q.options_json||"[]"),selected=answers[q.id];
      const hasAnswer=Number.isInteger(selected)&&selected>=0&&selected<options.length;
      totalMarks+=Number(q.marks)||1;
      let awarded=0;
      if(!hasAnswer) unanswered++;
      else if(selected===Number(q.correct_option)){correct++;awarded=Number(q.marks)||1;score+=awarded;}
      else {incorrect++;awarded=-(Number(test.negative_marking)||0);score+=awarded;}
      review.push({id:q.id,questionText:q.question_text,options,selectedOption:hasAnswer?selected:null,correctOption:Number(q.correct_option),explanation:q.explanation,marks:Number(q.marks)||1});
    }
    score=Math.max(0,Math.round(score*100)/100);
    const answersJson=JSON.stringify(answers);
    const changed=await env.DB.prepare("UPDATE test_attempts SET status='submitted',answers_json=?,score=?,total_marks=?,correct_count=?,incorrect_count=?,unanswered_count=?,submitted_at=? WHERE id=? AND status='started'").bind(answersJson,score,totalMarks,correct,incorrect,unanswered,now,attemptId).run();
    if(!changed.meta||changed.meta.changes!==1) return json({error:"ATTEMPT_ALREADY_SUBMITTED"},409);
    return json({result:{attemptId,testId,score,totalMarks,correctCount:correct,incorrectCount:incorrect,unansweredCount:unanswered,accuracy:rows.results.length?Math.round(correct/rows.results.length*10000)/100:0,passed:score>=Number(test.pass_marks||0),startedAt:attempt.started_at,submittedAt:now},review});
  }

  // Digital library: student catalogue and admin-managed external HTTPS resources.
  if (method === "GET" && path === "/v1/library/books") {
    if (!session) return json({ error: "UNAUTHENTICATED" },401);
    const rows=await env.DB.prepare(`
      SELECT b.id,b.title,b.author,b.description,b.category,b.cover_url,b.resource_url,b.is_free,b.course_id,
      CASE WHEN (? IN ('admin','owner')) OR b.is_free=1 OR (e.status='active') THEN 1 ELSE 0 END AS unlocked
      FROM library_books b LEFT JOIN course_enrollments e ON e.course_id=b.course_id AND e.student_id=? AND e.status='active'
      WHERE b.status='published' ORDER BY b.sort_order,b.updated_at DESC
    `).bind(session.role,session.user_id).all();
    return json({books:rows.results});
  }

  if (path === "/v1/admin/library/books" && (method === "GET" || method === "POST")) {
    if (!adminOnly(session)) return json({error:"FORBIDDEN"},session?403:401);
    if (method==="GET") {
      const rows=await env.DB.prepare("SELECT id,title,author,description,category,cover_url,resource_url,course_id,is_free,status,sort_order,created_at,updated_at FROM library_books ORDER BY sort_order,updated_at DESC").all();
      return json({books:rows.results});
    }
    const data=await body(request),title=text(data.title,160),resourceUrl=text(data.resourceUrl,2048),coverUrl=text(data.coverUrl,2048);
    if(title.length<2||!validHttpsUrl(resourceUrl)||(coverUrl&&!validHttpsUrl(coverUrl))) return json({error:"INVALID_BOOK",message:"Title and valid HTTPS resource URL are required; cover URL must also use HTTPS."},400);
    const courseId=text(data.courseId,64);
    if(courseId&&!await env.DB.prepare("SELECT id FROM courses WHERE id=?").bind(courseId).first()) return json({error:"COURSE_NOT_FOUND"},404);
    const id=crypto.randomUUID(),now=Math.floor(Date.now()/1000);
    await env.DB.prepare("INSERT INTO library_books(id,title,author,description,category,cover_url,resource_url,course_id,is_free,status,sort_order,created_by,created_at,updated_at) VALUES(?,?,?,?,?,?,?,?,?,'draft',?,?,?,?)")
      .bind(id,title,text(data.author,160),text(data.description,3000),text(data.category,80)||"General",coverUrl,resourceUrl,courseId||null,data.isFree===false?0:1,Math.max(0,Math.min(100000,Number(data.sortOrder)||0)),session.user_id,now,now).run();
    await env.DB.prepare("INSERT INTO audit_events(id,actor_id,action,target_type,target_id,created_at) VALUES(?,?,?,?,?,?)").bind(crypto.randomUUID(),session.user_id,"library.book.create","library_book",id,now).run();
    return json({id,status:"draft"},201);
  }
  const bookStatus=path.match(/^\/v1\/admin\/library\/books\/([a-f0-9-]+)$/i);
  if(bookStatus&&method==="PATCH"){
    if(!adminOnly(session)) return json({error:"FORBIDDEN"},session?403:401);
    const data=await body(request),id=bookStatus[1],status=text(data.status,20);
    if(!["draft","published","archived"].includes(status)) return json({error:"INVALID_STATUS"},400);
    const updated=await env.DB.prepare("UPDATE library_books SET status=?,updated_at=? WHERE id=?").bind(status,Math.floor(Date.now()/1000),id).run();
    if(!updated.meta||updated.meta.changes!==1) return json({error:"BOOK_NOT_FOUND"},404);
    return json({ok:true,status});
  }

  if (method === "GET" && path === "/v1/courses") {
    if (!session) return json({ error: "UNAUTHENTICATED" }, 401);
    const result = await env.DB.prepare(`
      SELECT c.id,c.title,c.description,c.thumbnail_url,c.price_rupees,c.discount_percent,c.is_free,c.duration_days,c.updated_at,
      CASE WHEN c.is_free=1 OR e.status='active' OR ? IN ('admin','owner') THEN 1 ELSE 0 END AS unlocked
      FROM courses c
      LEFT JOIN course_enrollments e ON e.course_id=c.id AND e.student_id=? AND e.status='active'
      WHERE c.status='published'
      ORDER BY c.updated_at DESC
    `).bind(session.role,session.user_id).all();
    return json({ courses: result.results });
  }

  const enrollmentRoute = path.match(/^\/v1\/admin\/courses\/([a-f0-9-]+)\/enrollments(?:\/([a-f0-9-]+))?$/i);
  if (enrollmentRoute) {
    if (!adminOnly(session)) return json({ error: "FORBIDDEN" }, session ? 403 : 401);
    const courseId=enrollmentRoute[1], studentId=enrollmentRoute[2] || "";
    const course=await env.DB.prepare("SELECT id FROM courses WHERE id=?").bind(courseId).first();
    if (!course) return json({error:"COURSE_NOT_FOUND"},404);
    if (method==="GET" && !studentId) {
      const rows=await env.DB.prepare("SELECT e.student_id,e.status,e.created_at,u.display_name,u.email FROM course_enrollments e JOIN users u ON u.id=e.student_id WHERE e.course_id=? ORDER BY e.created_at DESC").bind(courseId).all();
      return json({enrollments:rows.results});
    }
    if (method==="POST" && !studentId) {
      const data=await body(request), target=text(data.studentId,64);
      const student=await env.DB.prepare("SELECT id FROM users WHERE id=? AND role='student' AND active=1").bind(target).first();
      if (!student) return json({error:"ACTIVE_STUDENT_NOT_FOUND"},404);
      const now=Math.floor(Date.now()/1000);
      await env.DB.prepare("INSERT INTO course_enrollments(id,student_id,course_id,status,granted_by,created_at,updated_at) VALUES(?,?,?,'active',?,?,?) ON CONFLICT(student_id,course_id) DO UPDATE SET status='active',granted_by=excluded.granted_by,updated_at=excluded.updated_at")
        .bind(crypto.randomUUID(),target,courseId,session.user_id,now,now).run();
      await env.DB.prepare("INSERT INTO audit_events(id,actor_id,action,target_type,target_id,created_at) VALUES(?,?,'course.enroll','course_enrollment',?,?)").bind(crypto.randomUUID(),session.user_id,target+":"+courseId,now).run();
      return json({ok:true,studentId:target,courseId,status:"active"},201);
    }
    if (method==="DELETE" && studentId) {
      const now=Math.floor(Date.now()/1000);
      const changed=await env.DB.prepare("UPDATE course_enrollments SET status='revoked',updated_at=? WHERE student_id=? AND course_id=? AND status='active'").bind(now,studentId,courseId).run();
      if (!changed.meta || changed.meta.changes!==1) return json({error:"ENROLLMENT_NOT_FOUND"},404);
      await env.DB.prepare("INSERT INTO audit_events(id,actor_id,action,target_type,target_id,created_at) VALUES(?,?,'course.unenroll','course_enrollment',?,?)").bind(crypto.randomUUID(),session.user_id,studentId+":"+courseId,now).run();
      return json({ok:true,studentId,courseId,status:"revoked"});
    }
  }
  if (method === "GET" && path === "/v1/me") {
    if (!session) return json({ error: "UNAUTHENTICATED" }, 401);
    return json({ user: { id: session.user_id, displayName: session.display_name, email: session.email, roles: [session.role] } });
  }
  if (path === "/v1/admin/courses") {
    if (!adminOnly(session)) return json({ error: "FORBIDDEN" }, session ? 403 : 401);
    if (method === "GET") {
      const result = await env.DB.prepare("SELECT id,title,description,thumbnail_url,price_rupees,discount_percent,is_free,duration_days,status,created_at,updated_at FROM courses ORDER BY updated_at DESC").all();
      return json({ courses: result.results });
    }
    if (method === "POST") {
      const data = await body(request), title = text(data.title, 120), description = text(data.description, 2000);
      if (title.length < 2) return json({ error: "INVALID_TITLE" }, 400);
      const thumbnail = text(data.thumbnailUrl, 2048);
      if (thumbnail && !validHttpsUrl(thumbnail)) return json({ error: "HTTPS_IMAGE_URL_REQUIRED" }, 400);
      const isFree = data.isFree === false ? 0 : 1, price = Math.max(0, Math.min(10000000, Number(data.priceRupees)||0));
      const discount = Math.max(0, Math.min(100, Number(data.discountPercent)||0)), duration = Math.max(0, Math.min(3650, Number(data.durationDays)||0));
      if (!isFree && price < 1) return json({ error: "PAID_COURSE_PRICE_REQUIRED" }, 400);
      const id = crypto.randomUUID(), now = Math.floor(Date.now() / 1000);
      await env.DB.prepare("INSERT INTO courses(id,title,description,thumbnail_url,price_rupees,discount_percent,is_free,duration_days,status,created_by,created_at,updated_at) VALUES(?,?,?,?,?,?,?,?,'draft',?,?,?)").bind(id,title,description,thumbnail,price,discount,isFree,duration,session.user_id,now,now).run();
      await env.DB.prepare("INSERT INTO audit_events(id,actor_id,action,target_type,target_id,created_at) VALUES(?,?,'course.create','course',?,?)").bind(crypto.randomUUID(), session.user_id, id, now).run();
      return json({ course: { id, title, description, status: "draft", created_at: now, updated_at: now } }, 201);
    }
  }
  const match = path.match(/^\/v1\/admin\/courses\/([a-f0-9-]+)$/i);
  if (match && method === "PATCH") {
    if (!adminOnly(session)) return json({ error: "FORBIDDEN" }, session ? 403 : 401);
    const data = await body(request), id = match[1];
    const existing = await env.DB.prepare("SELECT id FROM courses WHERE id=?").bind(id).first();
    if (!existing) return json({ error: "NOT_FOUND" }, 404);
    const title = text(data.title, 120), description = text(data.description, 2000), status = text(data.status, 20);
    if (status && !["draft","published","archived"].includes(status)) return json({ error: "INVALID_STATUS" }, 400);
    if ("title" in data && title.length < 2) return json({ error: "INVALID_TITLE" }, 400);
    const thumbnail = text(data.thumbnailUrl, 2048);
    if (thumbnail && !/^https:\/\//i.test(thumbnail)) return json({ error: "HTTPS_IMAGE_URL_REQUIRED" }, 400);
    const isFree = data.isFree === undefined ? null : (data.isFree ? 1 : 0);
    const price = data.priceRupees === undefined ? null : Math.max(0, Math.min(10000000, Number(data.priceRupees)||0));
    if (isFree === 0 && price !== null && price < 1) return json({ error: "PAID_COURSE_PRICE_REQUIRED" }, 400);
    const discount = data.discountPercent === undefined ? null : Math.max(0, Math.min(100, Number(data.discountPercent)||0));
    const duration = data.durationDays === undefined ? null : Math.max(0, Math.min(3650, Number(data.durationDays)||0));
    const now = Math.floor(Date.now() / 1000);
    await env.DB.prepare("UPDATE courses SET title=COALESCE(?,title),description=COALESCE(?,description),thumbnail_url=COALESCE(?,thumbnail_url),price_rupees=COALESCE(?,price_rupees),discount_percent=COALESCE(?,discount_percent),is_free=COALESCE(?,is_free),duration_days=COALESCE(?,duration_days),status=COALESCE(?,status),updated_at=? WHERE id=?")
      .bind("title" in data ? title : null,"description" in data ? description : null,"thumbnailUrl" in data ? thumbnail : null,price,discount,isFree,duration,status||null,now,id).run();
    await env.DB.prepare("INSERT INTO audit_events(id,actor_id,action,target_type,target_id,created_at) VALUES(?,?,'course.update','course',?,?)").bind(crypto.randomUUID(), session.user_id, id, now).run();
    return json({ ok: true });
  }

  const learningAdmin = path.match(/^\/v1\/admin\/learning\/(subjects|chapters|lessons|resources|tests)$/);
 
  if (learningAdmin && method === "GET") {
    if (!adminOnly(session)) return json({ error: "FORBIDDEN" }, session ? 403 : 401);
    const kind = learningAdmin[1], parentKey = kind === "subjects" ? "courseId" : kind === "chapters" ? "subjectId" : "chapterId";
    const parentId = text(url.searchParams.get(parentKey), 64);
    if (!parentId) return json({ error: "PARENT_ID_REQUIRED", parentKey }, 400);
    const table = {subjects:"subjects",chapters:"chapters",lessons:"lessons",resources:"learning_resources",tests:"tests"}[kind];
    const column = kind === "subjects" ? "course_id" : kind === "chapters" ? "subject_id" : "chapter_id";
    const rows = await env.DB.prepare("SELECT * FROM "+table+" WHERE "+column+"=? ORDER BY sort_order,created_at").bind(parentId).all();
    return json({ items: rows.results });
  }
  if (learningAdmin && method === "POST") {
    if (!adminOnly(session)) return json({ error: "FORBIDDEN" }, session ? 403 : 401);
    const kind = learningAdmin[1], data = await body(request), title = text(data.title, 160), description = text(data.description, 3000);
    if (title.length < 2) return json({ error: "INVALID_TITLE" }, 400);
    const id = crypto.randomUUID(), now = Math.floor(Date.now() / 1000), order = Math.max(0, Math.min(100000, Number(data.sortOrder) || 0));
    if (kind === "subjects") {
      const parentId = text(data.courseId, 64);
      if (!await env.DB.prepare("SELECT id FROM courses WHERE id=?").bind(parentId).first()) return json({ error: "COURSE_NOT_FOUND" }, 404);
      await env.DB.prepare("INSERT INTO subjects(id,course_id,title,description,sort_order,status,created_at,updated_at) VALUES(?,?,?,?,?,'draft',?,?)").bind(id,parentId,title,description,order,now,now).run();
    } else if (kind === "chapters") {
      const parentId = text(data.subjectId, 64);
      if (!await env.DB.prepare("SELECT id FROM subjects WHERE id=?").bind(parentId).first()) return json({ error: "SUBJECT_NOT_FOUND" }, 404);
      await env.DB.prepare("INSERT INTO chapters(id,subject_id,title,description,sort_order,status,created_at,updated_at) VALUES(?,?,?,?,?,'draft',?,?)").bind(id,parentId,title,description,order,now,now).run();
    } else if (kind === "lessons") {
      const parentId = text(data.chapterId, 64), videoUrl = text(data.videoUrl, 2048);
      if (!await env.DB.prepare("SELECT id FROM chapters WHERE id=?").bind(parentId).first()) return json({ error: "CHAPTER_NOT_FOUND" }, 404);
      if (videoUrl && !validHttpsUrl(videoUrl)) return json({ error: "HTTPS_VIDEO_URL_REQUIRED" }, 400);
      await env.DB.prepare("INSERT INTO lessons(id,chapter_id,title,description,video_url,duration_seconds,sort_order,status,created_at,updated_at) VALUES(?,?,?,?,?,?,?,'draft',?,?)").bind(id,parentId,title,description,videoUrl,Math.max(0,Math.min(86400,Number(data.durationSeconds)||0)),order,now,now).run();
    } else if (kind === "resources") {
      const parentId = text(data.chapterId, 64), resourceType = text(data.resourceType, 10), resourceUrl = text(data.resourceUrl, 2048);
      if (!await env.DB.prepare("SELECT id FROM chapters WHERE id=?").bind(parentId).first()) return json({ error: "CHAPTER_NOT_FOUND" }, 404);
      if (!["note","pdf","link"].includes(resourceType) || !validHttpsUrl(resourceUrl)) return json({ error: "INVALID_RESOURCE" }, 400);
      await env.DB.prepare("INSERT INTO learning_resources(id,chapter_id,title,resource_type,resource_url,sort_order,status,created_at,updated_at) VALUES(?,?,?,?,?,?,'draft',?,?)").bind(id,parentId,title,resourceType,resourceUrl,order,now,now).run();
    } else {
      const parentId = text(data.chapterId, 64);
      if (!await env.DB.prepare("SELECT id FROM chapters WHERE id=?").bind(parentId).first()) return json({ error: "CHAPTER_NOT_FOUND" }, 404);
      const isFree = data.isFree === false ? 0 : 1, price = Math.max(0,Math.min(10000000,Number(data.priceRupees)||0));
      if (!isFree && price < 1) return json({error:"PAID_TEST_PRICE_REQUIRED"},400);
      await env.DB.prepare("INSERT INTO tests(id,chapter_id,title,description,duration_minutes,total_marks,is_free,price_rupees,negative_marking,pass_marks,max_attempts,shuffle_questions,auto_submit,available_from,available_until,status,created_at,updated_at) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,'draft',?,?)").bind(id,parentId,title,description,Math.max(0,Math.min(600,Number(data.durationMinutes)||0)),Math.max(0,Math.min(10000,Number(data.totalMarks)||0)),isFree,price,Math.max(0,Math.min(100,Number(data.negativeMarking)||0)),Math.max(0,Math.min(10000,Number(data.passMarks)||0)),Math.max(1,Math.min(100,Number(data.maxAttempts)||1)),data.shuffleQuestions?1:0,data.autoSubmit===false?0:1,data.availableFrom?Math.floor(new Date(data.availableFrom).getTime()/1000):null,data.availableUntil?Math.floor(new Date(data.availableUntil).getTime()/1000):null,now,now).run();
    }
    await env.DB.prepare("INSERT INTO audit_events(id,actor_id,action,target_type,target_id,created_at) VALUES(?,?,?,?,?,?)").bind(crypto.randomUUID(),session.user_id,"learning."+kind.slice(0,-1)+".create",kind,id,now).run();
    return json({ id, kind, status: "draft" }, 201);
  }

  const questionRoute = path.match(/^\/v1\/admin\/learning\/tests\/([a-f0-9-]+)\/questions$/i);
  if (questionRoute && (method === "GET" || method === "POST")) {
    if (!adminOnly(session)) return json({ error: "FORBIDDEN" }, session ? 403 : 401);
    const testId = questionRoute[1];
    const test = await env.DB.prepare("SELECT id FROM tests WHERE id=?").bind(testId).first();
    if (!test) return json({ error: "TEST_NOT_FOUND" }, 404);
    if (method === "GET") {
      const rows = await env.DB.prepare("SELECT id,question_text,options_json,correct_option,explanation,marks,sort_order FROM test_questions WHERE test_id=? ORDER BY sort_order,id").bind(testId).all();
      return json({ questions: rows.results });
    }
    const data = await body(request), questionText = text(data.questionText, 4000);
    const options = Array.isArray(data.options) ? data.options.map(x => text(x, 500)).filter(Boolean) : [];
    const correct = Number(data.correctOption), marks = Math.max(1, Math.min(1000, Number(data.marks)||1));
    if (questionText.length < 3 || options.length < 2 || options.length > 6 || !Number.isInteger(correct) || correct < 0 || correct >= options.length) return json({ error: "INVALID_QUESTION", message: "Question, 2-6 options and a valid correct option are required." }, 400);
    const id = crypto.randomUUID(), now = Math.floor(Date.now()/1000);
    await env.DB.prepare("INSERT INTO test_questions(id,test_id,question_text,options_json,correct_option,explanation,marks,sort_order) VALUES(?,?,?,?,?,?,?,?)").bind(id,testId,questionText,JSON.stringify(options),correct,text(data.explanation,3000),marks,Math.max(0,Math.min(100000,Number(data.sortOrder)||0))).run();
    await env.DB.prepare("UPDATE tests SET updated_at=? WHERE id=?").bind(now,testId).run();
    return json({ id, testId }, 201);
  }

  const questionItemRoute = path.match(/^\/v1\/admin\/learning\/tests\/([a-f0-9-]+)\/questions\/([a-f0-9-]+)$/i);
  if (questionItemRoute && (method === "PATCH" || method === "DELETE")) {
    if (!adminOnly(session)) return json({ error: "FORBIDDEN" }, session ? 403 : 401);
    const testId=questionItemRoute[1], questionId=questionItemRoute[2];
    const existing=await env.DB.prepare("SELECT id FROM test_questions WHERE id=? AND test_id=?").bind(questionId,testId).first();
    if (!existing) return json({error:"QUESTION_NOT_FOUND"},404);
    const now=Math.floor(Date.now()/1000);
    if (method==="DELETE") {
      await env.DB.prepare("DELETE FROM test_questions WHERE id=? AND test_id=?").bind(questionId,testId).run();
      await env.DB.prepare("UPDATE tests SET updated_at=? WHERE id=?").bind(now,testId).run();
      await env.DB.prepare("INSERT INTO audit_events(id,actor_id,action,target_type,target_id,created_at) VALUES(?,?,?,?,?,?)")
        .bind(crypto.randomUUID(),session.user_id,"test.question.delete","test_question",questionId,now).run();
      return json({ok:true,deleted:true});
    }
    const data=await body(request), questionText=text(data.questionText,4000);
    const options=Array.isArray(data.options)?data.options.map(x=>text(x,500)).filter(Boolean):[];
    const correct=Number(data.correctOption), marks=Math.max(1,Math.min(1000,Number(data.marks)||1));
    if(questionText.length<3||options.length<2||options.length>6||!Number.isInteger(correct)||correct<0||correct>=options.length) return json({error:"INVALID_QUESTION"},400);
    await env.DB.prepare("UPDATE test_questions SET question_text=?,options_json=?,correct_option=?,explanation=?,marks=?,sort_order=? WHERE id=? AND test_id=?")
      .bind(questionText,JSON.stringify(options),correct,text(data.explanation,3000),marks,Math.max(0,Math.min(100000,Number(data.sortOrder)||0)),questionId,testId).run();
    await env.DB.prepare("UPDATE tests SET updated_at=? WHERE id=?").bind(now,testId).run();
    await env.DB.prepare("INSERT INTO audit_events(id,actor_id,action,target_type,target_id,created_at) VALUES(?,?,?,?,?,?)")
      .bind(crypto.randomUUID(),session.user_id,"test.question.update","test_question",questionId,now).run();
    return json({ok:true,id:questionId,testId});
  }

  const bulkQuestionRoute = path.match(/^\/v1\/admin\/learning\/tests\/([a-f0-9-]+)\/questions\/bulk$/i);
  if (bulkQuestionRoute && method === "POST") {
    if (!adminOnly(session)) return json({ error: "FORBIDDEN" }, session ? 403 : 401);
    const testId = bulkQuestionRoute[1], data = await body(request);
    const test = await env.DB.prepare("SELECT id FROM tests WHERE id=?").bind(testId).first();
    if (!test) return json({ error: "TEST_NOT_FOUND" }, 404);
    if (!Array.isArray(data.questions) || data.questions.length < 1 || data.questions.length > 500) return json({ error: "INVALID_QUESTION_BATCH", message: "Import 1 to 500 questions per batch." }, 400);
    const rows = [];
    for (let i = 0; i < data.questions.length; i++) {
      const q = data.questions[i] || {}, questionText = text(q.questionText, 4000);
      const options = Array.isArray(q.options) ? q.options.map(x => text(x, 500)) : [];
      let correct = q.correctOption;
      if (typeof correct === "string") {
        const c = correct.trim().toUpperCase();
        if (/^[A-D]$/.test(c)) correct = c.charCodeAt(0) - 65;
        else if (/^[1-4]$/.test(c)) correct = Number(c) - 1;
        else correct = options.findIndex(x => x.toLowerCase() === c.toLowerCase());
      }
      correct = Number(correct);
      if (questionText.length < 3 || options.length !== 4 || options.some(x => !x) || !Number.isInteger(correct) || correct < 0 || correct > 3) {
        return json({ error: "INVALID_QUESTION_ROW", row: i + 1, message: "Every row needs a question, exactly four options and a valid answer A-D or 1-4." }, 400);
      }
      rows.push({ questionText, options, correct, explanation: text(q.explanation, 3000), marks: Math.max(1, Math.min(1000, Number(q.marks) || 1)), sortOrder: i + 1 });
    }
    const now = Math.floor(Date.now()/1000);
    for (const q of rows) {
      await env.DB.prepare("INSERT INTO test_questions(id,test_id,question_text,options_json,correct_option,explanation,marks,sort_order) VALUES(?,?,?,?,?,?,?,?)")
        .bind(crypto.randomUUID(),testId,q.questionText,JSON.stringify(q.options),q.correct,q.explanation,q.marks,q.sortOrder).run();
    }
    await env.DB.prepare("UPDATE tests SET updated_at=? WHERE id=?").bind(now,testId).run();
    return json({ imported: rows.length, testId }, 201);
  }

  const learningPublish = path.match(/^\/v1\/admin\/learning\/(subjects|chapters|lessons|resources|tests)\/([a-f0-9-]+)$/i);
  if (learningPublish && method === "PATCH") {
    if (!adminOnly(session)) return json({ error: "FORBIDDEN" }, session ? 403 : 401);
    const kind = learningPublish[1], id = learningPublish[2], data = await body(request), status = text(data.status, 20);
    if (!["draft","published","archived"].includes(status)) return json({ error: "INVALID_STATUS" }, 400);
    const table = {subjects:"subjects",chapters:"chapters",lessons:"lessons",resources:"learning_resources",tests:"tests"}[kind];
    const updated = await env.DB.prepare("UPDATE "+table+" SET status=?,updated_at=? WHERE id=?").bind(status,Math.floor(Date.now()/1000),id).run();
    if (!updated.meta || updated.meta.changes !== 1) return json({ error: "NOT_FOUND" }, 404);
    return json({ ok: true, status });
  }

  if (method === "GET" && /^\/v1\/learning\/courses\/[a-f0-9-]+$/i.test(path)) {
    if (!session) return json({ error: "UNAUTHENTICATED" }, 401);
    const courseId = path.split("/").pop();
    const course = await env.DB.prepare("SELECT id,title,description,thumbnail_url,price_rupees,discount_percent,is_free,duration_days FROM courses WHERE id=? AND status='published'").bind(courseId).first();
    if (!course) return json({ error: "NOT_FOUND" }, 404);
    const enrollment = Number(course.is_free)===1 || adminOnly(session) ? {status:"active"} : await env.DB.prepare("SELECT status FROM course_enrollments WHERE student_id=? AND course_id=? AND status='active'").bind(session.user_id,courseId).first();
    if (!enrollment) return json({ course, locked: true, subjects: [] });
    const subjects = await env.DB.prepare("SELECT id,title,description,sort_order FROM subjects WHERE course_id=? AND status='published' ORDER BY sort_order,title").bind(courseId).all();
    const output = [];
    for (const subject of subjects.results) {
      const chapters = await env.DB.prepare("SELECT id,title,description,sort_order FROM chapters WHERE subject_id=? AND status='published' ORDER BY sort_order,title").bind(subject.id).all();
      const chapterOutput = [];
      for (const chapter of chapters.results) {
        const [lessons,resources,tests] = await Promise.all([
          env.DB.prepare("SELECT id,title,description,video_url,duration_seconds,sort_order FROM lessons WHERE chapter_id=? AND status='published' ORDER BY sort_order,title").bind(chapter.id).all(),
          env.DB.prepare("SELECT id,title,resource_type,resource_url,sort_order FROM learning_resources WHERE chapter_id=? AND status='published' ORDER BY sort_order,title").bind(chapter.id).all(),
          env.DB.prepare("SELECT id,title,description,duration_minutes,total_marks,is_free,price_rupees,negative_marking,pass_marks,max_attempts,shuffle_questions,auto_submit,available_from,available_until FROM tests WHERE chapter_id=? AND status='published' ORDER BY updated_at DESC").bind(chapter.id).all()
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
  async fetch(request, env) {
    const headers = cors(request, env);
    try { return withCors(await handle(request, env), headers); }
    catch (error) {
      console.error(JSON.stringify({ level: "error", message: error instanceof Error ? error.message : "unknown" }));
      return withCors(json({ error: "INTERNAL_ERROR" }, 500), headers);
    }
  }
};