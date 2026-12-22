/**
 * Hoshi no Capsule 云更新服务端（Cloudflare Worker v37）
 *
 * 部署说明：
 *   1. 绑定 KV 命名空间到变量 `STATS`
 *   2. 在 Worker Settings -> Variables and Secrets 中配置密钥 `ADMIN_KEY`
 *   3. 客户端仅访问只读接口 `GET /update`（JSON 清单）与 `GET /dl`（二进制 APK 下载）
 */

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const adminKey = (env && env.ADMIN_KEY) ? String(env.ADMIN_KEY).trim() : '';

    // ───── 直链下载：GET /dl 或 /apk 返回最新 APK 二进制 ─────
    if (url.pathname === '/dl' || url.pathname === '/apk') {
      if (!env.STATS) return json({ ok: false, error: '尚未绑定 KV 命名空间 STATS' }, 500);

      let bin = await env.STATS.get('apk:latest:bin', 'arrayBuffer');
      if (!bin) {
        const b64 = await env.STATS.get('apk:latest');
        if (!b64) return json({ ok: false, error: '还没有上传 APK（先运行 publish.py）' }, 404);
        const arr = Uint8Array.from(atob(b64), (c) => c.charCodeAt(0));
        bin = arr.buffer;
      }

      return new Response(bin, {
        status: 200,
        headers: {
          'content-type': 'application/vnd.android.package-archive',
          'content-disposition': 'attachment; filename="HoshiNoCapsule.apk"',
          'content-length': String(bin.byteLength),
          'cache-control': 'no-cache',
        },
      });
    }

    // ───── 上传 APK：POST /admin/upload（使用 X-Admin-Key 请求头鉴权） ─────
    if (url.pathname === '/admin/upload') {
      if (!adminKey) return json({ ok: false, error: '服务端尚未配置 ADMIN_KEY 环境变量' }, 503);
      if (!checkAuth(request, url, adminKey)) return json({ ok: false, error: '口令不对' }, 403);
      if (request.method !== 'POST') return json({ ok: false, error: '只支持 POST' }, 405);
      if (!env.STATS) return json({ ok: false, error: '尚未绑定 KV 命名空间 STATS' }, 500);

      const buf = await request.arrayBuffer();
      if (buf.byteLength === 0) return json({ ok: false, error: '没有内容' }, 400);
      if (buf.byteLength > 24 * 1024 * 1024) return json({ ok: false, error: '超过 24MB 限制' }, 413);

      const head = new Uint8Array(buf, 0, Math.min(4, buf.byteLength));
      if (head.length < 2 || head[0] !== 0x50 || head[1] !== 0x4b) {
        return json({ ok: false, error: '上传文件不是合法的 APK (ZIP)' }, 400);
      }

      const sha256 = await sha256Hex(buf);
      await env.STATS.put('apk:latest:bin', buf, {
        metadata: { bytes: buf.byteLength, sha256, uploadedAt: Date.now() },
      });
      await env.STATS.delete('apk:latest');
      return json({ ok: true, bytes: buf.byteLength, sha256 }, 200);
    }

    // ───── 写更新清单：POST /admin/update ─────
    if (url.pathname === '/admin/update') {
      if (!adminKey) return json({ ok: false, error: '服务端尚未配置 ADMIN_KEY 环境变量' }, 503);
      if (!checkAuth(request, url, adminKey)) return json({ ok: false, error: '口令不对' }, 403);
      if (request.method !== 'POST') return json({ ok: false, error: '只支持 POST' }, 405);
      if (!env.STATS) return json({ ok: false, error: '尚未绑定 KV 命名空间 STATS' }, 500);

      let body;
      try {
        body = await request.json();
      } catch (e) {
        return json({ ok: false, error: '不是合法的 JSON' }, 400);
      }
      const versionCode = Number(body && body.versionCode);
      if (!Number.isInteger(versionCode) || versionCode <= 0) {
        return json({ ok: false, error: '缺少正整数 versionCode' }, 400);
      }
      const record = {
        versionCode,
        versionName: str(body.versionName || String(versionCode), 32),
        url: str(body.url || `${url.origin}/dl`, 512),
        notes: str(body.notes || '', 1000),
        sha256: str(body.sha256 || '', 64).toLowerCase(),
        publishedAt: Date.now(),
      };
      await env.STATS.put('update:json', JSON.stringify(record));
      return json({ ok: true, saved: record }, 200);
    }

    // ───── 云更新查询：GET /update ─────
    if (url.pathname === '/update') {
      if (request.method !== 'GET') return json({ ok: false, error: '只支持 GET' }, 405);
      const raw = env.STATS ? await env.STATS.get('update:json') : null;
      if (!raw) return json({ ok: false, error: '尚未配置更新信息' }, 404);
      return new Response(raw, {
        status: 200,
        headers: {
          'content-type': 'application/json; charset=utf-8',
          'cache-control': 'no-cache',
        },
      });
    }

    return json({ ok: false, error: '未找到路由' }, 404);
  },
};

function checkAuth(request, url, expected) {
  const supplied = request.headers.get('x-admin-key') || url.searchParams.get('key') || '';
  if (!expected || supplied.length !== expected.length) return false;
  let diff = 0;
  for (let i = 0; i < expected.length; i++) {
    diff |= supplied.charCodeAt(i) ^ expected.charCodeAt(i);
  }
  return diff === 0;
}

async function sha256Hex(buffer) {
  const hash = await crypto.subtle.digest('SHA-256', buffer);
  return Array.from(new Uint8Array(hash))
    .map((b) => b.toString(16).padStart(2, '0'))
    .join('');
}

function str(v, max) {
  return typeof v === 'string' ? v.slice(0, max) : '';
}

function json(obj, status) {
  return new Response(JSON.stringify(obj, null, 2), {
    status,
    headers: { 'content-type': 'application/json; charset=utf-8' },
  });
}
