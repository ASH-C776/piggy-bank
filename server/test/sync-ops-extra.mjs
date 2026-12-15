/** 补测复杂 op：point_apply 每日限额 / growth_record 同日覆盖差额（契约 C2 红线规则） */
const BASE = 'http://127.0.0.1:3123';
let pass = 0, fail = 0;
function ok(n, c, e = '') { if (c) { pass++; console.log(`  PASS  ${n}`); } else { fail++; console.log(`  FAIL  ${n} ${e}`); } }
async function req(m, p, b, t) {
  const h = { 'Content-Type': 'application/json' }; if (t) h.Authorization = `Bearer ${t}`;
  const r = await fetch(BASE + p, { method: m, headers: h, body: b === undefined ? undefined : JSON.stringify(b) });
  let d; try { d = await r.json(); } catch { d = null; } return { status: r.status, data: d };
}
const uuid = () => 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, c => {
  const r = Math.random() * 16 | 0, v = c === 'x' ? r : (r & 0x3 | 0x8); return v.toString(16);
});
const login = await req('POST', '/api/auth/parent-login', { username: 'admin', password: 'testpass' });
const token = login.data.token;
const kids = await req('GET', '/api/children', undefined, token);
const childId = kids.data.children[0].id;

console.log('\n=== point_apply 每日限额（默认"完成作业"限额1次）===');
const items = await req('GET', '/api/point-items', undefined, token);
const hw = items.data.items.find(i => i.name === '完成作业' && i.daily_limit === 1);
ok('找到限额1次的默认项', !!hw, JSON.stringify(items.data.items).slice(0,200));
if (hw) {
  const a1 = await req('POST', '/api/sync/push', {
    clientOpId: uuid(), deviceId: uuid(), createdAt: Math.floor(Date.now()/1000),
    op: 'point_apply', payload: { userId: childId, itemId: hw.id },
  }, token);
  ok('首次 apply 成功', a1.status === 200 && a1.data.status === 'applied', JSON.stringify(a1));
  const a2 = await req('POST', '/api/sync/push', {
    clientOpId: uuid(), deviceId: uuid(), createdAt: Math.floor(Date.now()/1000),
    op: 'point_apply', payload: { userId: childId, itemId: hw.id },
  }, token);
  ok('第二次 apply 触发 409 daily_limit_reached', a2.status === 409 && a2.data.error === 'daily_limit_reached', JSON.stringify(a2));
}

console.log('\n=== growth_record 同日覆盖差额 ===');
const today = new Date().toISOString().slice(0,10);
const g1 = await req('POST', '/api/sync/push', {
  clientOpId: uuid(), deviceId: uuid(), createdAt: Math.floor(Date.now()/1000),
  op: 'growth_record', payload: { user_id: childId, record_date: today, height_cm: 120, weight_kg: 22 },
}, token);
ok('首次成长记录成功', g1.status === 200 && g1.data.status === 'applied', JSON.stringify(g1));
const awarded1 = g1.data.result?.awarded;
const bal1 = g1.data.result ? null : null;
// 同日覆盖：改身高 120→121，awarded 应为差额（不是再发全额）
const g2 = await req('POST', '/api/sync/push', {
  clientOpId: uuid(), deviceId: uuid(), createdAt: Math.floor(Date.now()/1000),
  op: 'growth_record', payload: { user_id: childId, record_date: today, height_cm: 121, weight_kg: 22 },
}, token);
ok('同日覆盖成功', g2.status === 200 && g2.data.status === 'applied', JSON.stringify(g2));
ok('标记 updated=true', g2.data.result?.updated === true, JSON.stringify(g2.data?.result));
const awardedDelta = g2.data.result?.awarded;
ok('覆盖只补差额（awarded 远小于首次）', typeof awardedDelta === 'number' && Math.abs(awardedDelta) < Math.abs(awarded1), `first=${awarded1} delta=${awardedDelta}`);
// 反复改回原值不应白拿分：再改回 120
const g3 = await req('POST', '/api/sync/push', {
  clientOpId: uuid(), deviceId: uuid(), createdAt: Math.floor(Date.now()/1000),
  op: 'growth_record', payload: { user_id: childId, record_date: today, height_cm: 120, weight_kg: 22 },
}, token);
ok('改回原值成功', g3.status === 200, JSON.stringify(g3));
const recs = await req('GET', `/api/growth/children/${childId}/records`, undefined, token);
ok('同日只有一条记录', (recs.data?.records ?? []).filter(r => r.record_date === today).length === 1, JSON.stringify(recs.data?.records).slice(0,200));

console.log(`\n========== 补测结果：PASS ${pass} / FAIL ${fail} ==========`);
process.exit(fail > 0 ? 1 : 0);
