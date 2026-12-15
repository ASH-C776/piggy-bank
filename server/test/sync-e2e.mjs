/**
 * 同步接口端到端自测（契约 v1.0 验收点）
 * 前置：测试服务已在 http://127.0.0.1:3123 启动，DATA_DIR 为独立目录。
 * 运行：node server/test/sync-e2e.mjs
 */
const BASE = 'http://127.0.0.1:3123';
let pass = 0, fail = 0;
function ok(name, cond, extra = '') {
  if (cond) { pass++; console.log(`  PASS  ${name}`); }
  else { fail++; console.log(`  FAIL  ${name} ${extra}`); }
}
async function req(method, path, body, token) {
  const headers = { 'Content-Type': 'application/json' };
  if (token) headers.Authorization = `Bearer ${token}`;
  const r = await fetch(BASE + path, {
    method, headers, body: body === undefined ? undefined : JSON.stringify(body),
  });
  let data; try { data = await r.json(); } catch { data = null; }
  return { status: r.status, data };
}
const uuid = () => 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, c => {
  const r = Math.random() * 16 | 0, v = c === 'x' ? r : (r & 0x3 | 0x8); return v.toString(16);
});

console.log('\n=== C0 连接探测 ===');
const h = await req('GET', '/api/health');
ok('health 200 + ok=true', h.status === 200 && h.data?.ok === true, JSON.stringify(h));
ok('health 带 version', typeof h.data?.version === 'string');

console.log('\n=== 家长登录 ===');
const login = await req('POST', '/api/auth/parent-login', { username: 'admin', password: 'testpass' });
ok('登录 200', login.status === 200, JSON.stringify(login).slice(0, 200));
ok('返回 JWT token', typeof login.data?.token === 'string');
ok('返回 refreshToken', typeof login.data?.refreshToken === 'string');
ok('expiresIn=604800', login.data?.expiresIn === 604800);
const token = login.data.token;
const refresh1 = login.data.refreshToken;
const parentId = login.data.user.id;

console.log('\n=== 准备：建一个孩子 ===');
const child = await req('POST', '/api/children', { name: '测试娃', pin: '1234', avatar: 'rat', birthday: '2018-03-01', sex: 'male' }, token);
ok('建孩子成功', child.status === 200 || child.status === 201, JSON.stringify(child).slice(0, 200));
const childId = child.data?.id;

console.log('\n=== C2 push point_adjust +10 ===');
const opId = uuid(), deviceId = uuid();
const pushBody = {
  clientOpId: opId, deviceId, createdAt: Math.floor(Date.now() / 1000),
  op: 'point_adjust', payload: { userId: childId, delta: 10, note: 'e2e test' }, baseVersion: 0,
};
const p1 = await req('POST', '/api/sync/push', pushBody, token);
ok('push 200 applied', p1.status === 200 && p1.data?.status === 'applied', JSON.stringify(p1));
ok('result.newBalance=10', p1.data?.result?.newBalance === 10, JSON.stringify(p1.data?.result));
const v1 = p1.data?.serverVersion;

console.log('\n=== 幂等：同 clientOpId 重放 3 次只结算 1 次 ===');
const p2 = await req('POST', '/api/sync/push', pushBody, token);
const p3 = await req('POST', '/api/sync/push', pushBody, token);
ok('重放返回 200 applied', p2.status === 200 && p2.data?.status === 'applied');
ok('标记 idempotentReplay', p2.data?.idempotentReplay === true);
ok('重放结果一致(newBalance 仍 10)', p2.data?.result?.newBalance === 10, JSON.stringify(p2.data?.result));
ok('重放版本不变', p2.data?.serverVersion === v1);
// 余额再查一次确认没被加到 30/40
const kids = await req('GET', '/api/children', undefined, token);
const kid = (kids.data?.children ?? []).find(c => c.id === childId);
ok('实际余额仍为 10（未重复计分）', kid?.total_points === 10, `children=${JSON.stringify(kids.data).slice(0,200)}`);

console.log('\n=== 业务冲突：余额地板不写幂等 ===');
const conflictBody = {
  clientOpId: uuid(), deviceId, createdAt: Math.floor(Date.now() / 1000),
  op: 'point_adjust', payload: { userId: childId, delta: -999 },
};
const c1 = await req('POST', '/api/sync/push', conflictBody, token);
ok('冲突返回 409', c1.status === 409, JSON.stringify(c1));
ok('error=balance_floor', c1.data?.error === 'balance_floor');
ok('status=conflict', c1.data?.status === 'conflict');
const c2 = await req('POST', '/api/sync/push', conflictBody, token);
ok('冲突重放仍是 409（未写幂等表）', c2.status === 409 && c2.data?.error === 'balance_floor');

console.log('\n=== C3 pull 敏感列剔除 ===');
const pull = await req('GET', '/api/sync/pull?since=0', undefined, token);
ok('pull 200', pull.status === 200, JSON.stringify(pull).slice(0, 200));
ok('full=true', pull.data?.full === true);
const users = pull.data?.changes?.users ?? [];
ok('users 有数据', users.length > 0);
const allUserKeys = users.flatMap(u => Object.keys(u));
ok('无 pin 字段', !allUserKeys.includes('pin'));
ok('无 password_hash 字段', !allUserKeys.includes('password_hash'));
ok('无 token_version 字段', !allUserKeys.includes('token_version'));
ok('含业务字段 name/total_points', allUserKeys.includes('name') && allUserKeys.includes('total_points'));
const tableNames = Object.keys(pull.data?.changes ?? {});
ok('changes 含 10 张表', tableNames.length === 10, tableNames.join(','));
ok('不含 applied_ops/refresh_tokens 内部表', !tableNames.includes('applied_ops') && !tableNames.includes('refresh_tokens'));

console.log('\n=== C1 refresh 轮换 ===');
const rf = await req('POST', '/api/auth/refresh', { refreshToken: refresh1 });
ok('refresh 200', rf.status === 200, JSON.stringify(rf).slice(0, 200));
ok('返回新 token', typeof rf.data?.token === 'string' && rf.data?.token !== token);
ok('返回新 refreshToken', typeof rf.data?.refreshToken === 'string' && rf.data?.refreshToken !== refresh1);
ok('新 token 可用', (await req('GET', '/api/auth/me', undefined, rf.data.token)).status === 200);
const rf2 = await req('POST', '/api/auth/refresh', { refreshToken: refresh1 });
ok('旧 refresh 作废（401）', rf2.status === 401 && rf2.data?.error === 'invalid_refresh_token', JSON.stringify(rf2));
const rf3 = await req('POST', '/api/auth/refresh', { refreshToken: 'garbage' });
ok('非法 refresh 401', rf3.status === 401);

console.log('\n=== 安全：孩子不能执行家长操作 ===');
const childLogin = await req('POST', '/api/auth/child-login', { userId: childId, pin: '1234' });
ok('孩子登录成功', childLogin.status === 200, JSON.stringify(childLogin).slice(0, 150));
const badPush = await req('POST', '/api/sync/push', {
  clientOpId: uuid(), deviceId, createdAt: Math.floor(Date.now()/1000),
  op: 'point_adjust', payload: { userId: childId, delta: 100 },
}, childLogin.data?.token);
ok('孩子调 point_adjust 被拒 400', badPush.status === 400, JSON.stringify(badPush));

console.log(`\n========== 结果：PASS ${pass} / FAIL ${fail} ==========`);
process.exit(fail > 0 ? 1 : 0);
