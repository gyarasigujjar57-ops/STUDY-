import test from "node:test";
import assert from "node:assert/strict";

const baseUrl = (process.env.STUDY_API_BASE_URL || "https://drs-study-world-api.gyarasigujjar57.workers.dev").replace(/\/$/, "");

async function request(path, init = {}) {
  return fetch(baseUrl + path, {
    ...init,
    headers: { accept: "application/json", ...(init.headers || {}) },
    redirect: "manual",
  });
}

test("health endpoint is live and identifies the Study World API", async () => {
  const response = await request("/health");
  assert.equal(response.status, 200);
  const body = await response.json();
  assert.equal(body.ok, true);
  assert.equal(body.service, "drs-study-world-api");
});

test("test catalogue rejects anonymous requests", async () => {
  const response = await request("/v1/tests");
  assert.equal(response.status, 401);
  const body = await response.json();
  assert.ok(body.error);
});

test("student profile rejects anonymous requests", async () => {
  const response = await request("/v1/me");
  assert.equal(response.status, 401);
});

test("attempt creation rejects anonymous requests", async () => {
  const response = await request("/v1/tests/00000000-0000-4000-8000-000000000001/attempts", {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ mode: "exam" }),
  });
  assert.equal(response.status, 401);
});

test("attempt autosave rejects anonymous requests", async () => {
  const response = await request("/v1/tests/00000000-0000-4000-8000-000000000001/attempts/00000000-0000-4000-8000-000000000002", {
    method: "PUT",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ answers: {}, markedForReview: [], currentQuestionIndex: 0 }),
  });
  assert.equal(response.status, 401);
});

test("attempt submission rejects anonymous requests", async () => {
  const response = await request("/v1/tests/00000000-0000-4000-8000-000000000001/attempts/00000000-0000-4000-8000-000000000002/submit", {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ answers: {} }),
  });
  assert.equal(response.status, 401);
});

test("CORS preflight responds without requiring a student session", async () => {
  const response = await request("/v1/tests", {
    method: "OPTIONS",
    headers: {
      origin: "https://drs-study-world-admin.pages.dev",
      "access-control-request-method": "GET",
      "access-control-request-headers": "authorization,content-type",
    },
  });
  assert.equal(response.status, 204);
});
