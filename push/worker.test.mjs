// node push/worker.test.mjs : Worker'ın denemesi (Google'a gitmez)
import assert from "node:assert/strict";
import { generateKeyPairSync, createVerify } from "node:crypto";
import w from "./worker.js";

const { privateKey, publicKey } = generateKeyPairSync("rsa", { modulusLength: 2048, privateKeyEncoding: { type: "pkcs8", format: "pem" }, publicKeyEncoding: { type: "spki", format: "pem" } });
const KEY = JSON.stringify({ project_id: "p", client_email: "a@p", private_key: privateKey });
const jwt = (uid) => ["{}", JSON.stringify({ user_id: uid }), "x"].map((x) => Buffer.from(x).toString("base64url")).join(".");
const A = "aliceAAAAA", B = "bobBBBBBBB", X = "xeveXXXXXX";
let cagri = [], fcm = 200, belge, oauth = 0;
const cihaz = (k, at = Date.now()) => ({ mapValue: { fields: { k: { stringValue: k }, at: { integerValue: String(at) } } } });
belge = { fields: { t: { mapValue: { fields: { d1: cihaz("tok1"), d2: cihaz("eski", Date.now() - 90 * 86_400_000) } } } } };
globalThis.fetch = async (u, o = {}) => {
  cagri.push([u, o]);
  if (u.includes("oauth2")) {
    oauth++; const [h, g, i] = new URLSearchParams(o.body).get("assertion").split(".");
    assert(createVerify("RSA-SHA256").update(`${h}.${g}`).verify(publicKey, Buffer.from(i, "base64url")), "imza");
    assert.equal(JSON.parse(Buffer.from(g, "base64url")).scope, "https://www.googleapis.com/auth/firebase.messaging");
    return Response.json({ access_token: "erisim", expires_in: 3600 });
  }
  if (u.includes("firestore")) {
    const j = o.headers.authorization.slice(7);
    if (j === "sahte." + jwt(A).split(".")[1] + ".x") return new Response("{}", { status: 401 });
    if (u.endsWith(`friends/${A}_${B}/live/fcm_${B}`) && j === jwt(A)) return belge ? Response.json(belge) : new Response("{}", { status: 404 });
    return new Response("{}", { status: 403 });
  }
  return new Response("{}", { status: fcm });
};
const iste = (jeton, to, env = {}) => w.fetch(new Request("https://w/", { method: "POST", headers: { authorization: `Bearer ${jeton}` }, body: JSON.stringify({ to }) }), { FCM_KEY: KEY, ...env });

assert.deepEqual(await (await w.fetch(new Request("https://w/"), {})).json(), { calisiyor: true, anahtar: false });
assert.deepEqual(await (await w.fetch(new Request("https://w/"), { FCM_KEY: KEY })).json(), { calisiyor: true, anahtar: true });
assert.equal((await iste(jwt(A), B, { FCM_KEY: "" })).status, 503);
let r = await iste(jwt(A), B); assert.equal(r.status, 200); assert.deepEqual(await r.json(), { gitti: 1 });
const g = JSON.parse(cagri.at(-1)[1].body).message;
assert.equal(g.token, "tok1"); assert.deepEqual(g.data, { k: "i", f: A }); assert.equal(g.android.priority, "HIGH"); assert(!("notification" in g));
await iste(jwt(A), B); assert.equal(oauth, 1, "erişim jetonu yeniden kullanılır");
cagri = [];
const hicbiri = () => { assert(!cagri.some(([u]) => u.includes("fcm.googleapis")), "FCM'ye gitmemeli"); cagri = []; };
assert.equal((await iste(jwt(X), B)).status, 403); hicbiri(); // arkadaş değil
assert.equal((await iste("sahte." + jwt(A).split(".")[1] + ".x", B)).status, 403); hicbiri(); // sahte jeton
assert.equal((await iste("", B)).status, 401); hicbiri();
assert.equal((await iste(jwt(A), A)).status, 400); hicbiri();
for (const kotu of ["../users/x", "a/b/c/d/e/f", 5, null, "bob_BBBBBBB"]) { assert.equal((await iste(jwt(A), kotu)).status, 400); hicbiri(); }
assert.equal((await iste(jwt(A), B, { CIFT: { limit: async () => ({ success: false }) } })).status, 429); hicbiri();
let bakildi = 0; await iste("sahte." + jwt(A).split(".")[1] + ".x", B, { GONDEREN: { limit: async () => { bakildi++; return { success: true }; } } }); assert.equal(bakildi, 0, "sahte istek hakkı yemez"); cagri = [];
fcm = 404; assert.equal((await iste(jwt(A), B)).status, 404);
fcm = 401; assert.equal((await iste(jwt(A), B)).status, 502); fcm = 200; await iste(jwt(A), B); assert.equal(oauth, 2, "401 sonrası yenilenir");
belge = null; cagri = []; assert.equal((await iste(jwt(A), B)).status, 404); hicbiri();
console.log("Worker denemesi temiz");
