// ADT Music: anında bildirim aracısı (Cloudflare Worker, ücretsiz plan).
//
// Uygulama "şu arkadaşımı uyandır" der, burası Google'ın bildirim servisine (FCM) iletir.
// - Gönderenin kimliğini ve arkadaşlığı Firestore doğrular: alıcının cihaz belgesi gönderenin kendi oturum
//   jetonuyla okunur. Sahte jetonu Google, arkadaş olmayanı firestore.rules geri çevirir.
// - Bildirimin içinde ad, mesaj ya da şarkı yoktur; telefon uyanır, ne geldiğini kendisi okur.
// - Servis anahtarı yalnızca buradaki FCM_KEY gizli değişkenindedir ve yalnızca bildirim göndermeye yetkilidir.
// - Hiçbir şey saklanmaz, jeton ve kimlik günlüğe yazılmaz.

const UID = /^[A-Za-z0-9-]{6,128}$/;
const EN_ESKI = 60 * 86_400_000; // 60 gündür yenilenmeyen cihaz atlanır
const EN_COK = 5;

const cevap = (o, status = 200) => new Response(JSON.stringify(o), { status, headers: { "content-type": "application/json", "cache-control": "no-store" } });
const b64 = (x) => btoa(typeof x === "string" ? x : String.fromCharCode(...new Uint8Array(x))).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");

/** Jetonun içindeki kimlik. İmzaya burada bakılmaz: aynı jetonla yapılan Firestore okuması doğrular. */
function kimlik(jwt) {
  try {
    const o = JSON.parse(new TextDecoder().decode(Uint8Array.from(atob(jwt.split(".")[1].replace(/-/g, "+").replace(/_/g, "/")), (c) => c.charCodeAt(0))));
    const uid = o.user_id || o.sub;
    return UID.test(uid || "") ? uid : null;
  } catch { return null; }
}

let erisim = null; // { deger, biter, kim }

/** Servis anahtarıyla FCM erişim jetonu alır (yaklaşık bir saat yeniden kullanılır). */
async function erisimJetonu(a, env) {
  if (erisim && erisim.kim === a.client_email && Date.now() < erisim.biter) return erisim.deger;
  const url = env.TOKEN_URL || "https://oauth2.googleapis.com/token";
  const s = Math.floor(Date.now() / 1000);
  const govde = b64(JSON.stringify({ alg: "RS256", typ: "JWT" })) + "." + b64(JSON.stringify({
    iss: a.client_email, scope: "https://www.googleapis.com/auth/firebase.messaging", aud: "https://oauth2.googleapis.com/token", iat: s, exp: s + 3600,
  }));
  const der = Uint8Array.from(atob(a.private_key.replace(/-----[^-]+-----|\s/g, "")), (c) => c.charCodeAt(0));
  const k = await crypto.subtle.importKey("pkcs8", der, { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["sign"]);
  const imza = await crypto.subtle.sign("RSASSA-PKCS1-v1_5", k, new TextEncoder().encode(govde));
  const r = await fetch(url, {
    method: "POST", headers: { "content-type": "application/x-www-form-urlencoded" },
    body: "grant_type=urn%3Aietf%3Aparams%3Aoauth%3Agrant-type%3Ajwt-bearer&assertion=" + govde + "." + b64(imza),
  });
  if (!r.ok) throw new Error("anahtar");
  const o = await r.json();
  erisim = { deger: o.access_token, biter: Date.now() + (Math.min(o.expires_in || 3600, 3600) - 300) * 1000, kim: a.client_email };
  return erisim.deger;
}

function anahtar(env) {
  try { const a = JSON.parse(env.FCM_KEY); return a.project_id && a.client_email && a.private_key ? a : null; } catch { return null; }
}

/** Alıcının cihaz belgesindeki, yakın zamanda yenilenmiş jetonlar. */
function cihazlar(belge) {
  const t = belge?.fields?.t?.mapValue?.fields || {};
  return Object.values(t).map((x) => ({ k: x.mapValue?.fields?.k?.stringValue, at: Number(x.mapValue?.fields?.at?.integerValue || 0) }))
    .filter((x) => x.k && x.k.length < 1000 && Date.now() - x.at < EN_ESKI)
    .sort((x, y) => y.at - x.at).slice(0, EN_COK).map((x) => x.k);
}

export default {
  async fetch(istek, env) {
    const a = anahtar(env);
    // Tarayıcıda açınca kurulumun tamam olup olmadığını söyler
    if (istek.method === "GET") return cevap({ calisiyor: true, anahtar: !!a });
    if (istek.method !== "POST") return cevap({ hata: "yontem" }, 405);
    if (!a) return cevap({ hata: "anahtar yok" }, 503);

    const jeton = (istek.headers.get("authorization") || "").replace(/^Bearer /, "");
    const ben = jeton.length < 4096 ? kimlik(jeton) : null;
    if (!ben) return cevap({ hata: "oturum" }, 401);
    if (Number(istek.headers.get("content-length") || 0) > 500) return cevap({ hata: "istek" }, 413);
    const { to } = await istek.json().catch(() => ({}));
    if (typeof to !== "string" || !UID.test(to) || to === ben) return cevap({ hata: "istek" }, 400);

    const cift = ben < to ? `${ben}_${to}` : `${to}_${ben}`;
    const db = env.FIRESTORE_URL || "https://firestore.googleapis.com/v1";
    const r = await fetch(`${db}/projects/${a.project_id}/databases/(default)/documents/friends/${cift}/live/fcm_${to}`, { headers: { authorization: `Bearer ${jeton}` } });
    if (r.status === 404) return cevap({ hata: "cihaz yok" }, 404);
    if (r.status === 401 || r.status === 403) return cevap({ hata: "izin yok" }, 403);
    if (!r.ok) return cevap({ hata: "firestore" }, 502);
    const jetonlar = cihazlar(await r.json());

    // Sınır kimlik doğrulandıktan sonra: sahte istek başkasının hakkını bitiremesin
    for (const [s, key] of [[env.GONDEREN, ben], [env.CIFT, `${ben}>${to}`]]) {
      if (s && !(await s.limit({ key })).success) return cevap({ hata: "cok sik" }, 429);
    }
    if (!jetonlar.length) return cevap({ hata: "cihaz yok" }, 404);

    let erisimi;
    try { erisimi = await erisimJetonu(a, env); } catch { return cevap({ hata: "anahtar gecersiz" }, 502); }
    const fcm = env.FCM_URL || "https://fcm.googleapis.com/v1";
    const sonuc = await Promise.all(jetonlar.map((token) => fetch(`${fcm}/projects/${a.project_id}/messages:send`, {
      method: "POST", headers: { authorization: `Bearer ${erisimi}`, "content-type": "application/json" },
      body: JSON.stringify({ message: { token, data: { k: "i", f: ben }, android: { priority: "HIGH", ttl: "86400s", collapse_key: ben.slice(0, 60) } } }),
    }).then((x) => x.status).catch(() => 0)));
    if (sonuc.includes(401)) erisim = null;
    const gitti = sonuc.filter((x) => x === 200).length;
    if (gitti) return cevap({ gitti });
    // 404: uygulama silinmiş ya da jeton yenilenmiş. Gönderen eski yola döner.
    return sonuc.every((x) => x === 404) ? cevap({ hata: "cihaz yok" }, 404) : cevap({ hata: "fcm", kod: sonuc }, 502);
  },
};
