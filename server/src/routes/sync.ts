/**
 * 原生安卓 APP 离线同步接口（契约 v1.0 冻结稿：C0 / C2 / C3）
 *
 * 设计红线（来自方案与契约，改动前先读 deliverables/同步接口契约_v1.0.md）：
 *  1. 结算权只在服务端。本文件逐条复刻现有路由的事务规则，客户端只发"意图"。
 *  2. 现有 /api/* 路由一个都不改——规则在本文件内重新实现并标注来源，
 *     两边若需调整必须同步（后续应抽出共享结算函数消除重复，但那会改动现有文件，
 *     本阶段为保证"零回归"刻意不动它们）。
 *  3. 幂等：push 先查 applied_ops，命中原样返回缓存结果；结算与写 applied_ops 同一事务。
 *  4. 409 业务冲突不写 applied_ops（没生效就不算已结算）。
 *  5. 敏感列（users.pin / password_hash / token_version）永不下发。
 */

import type { FastifyInstance, FastifyRequest, FastifyReply } from 'fastify';
import { z } from 'zod';
import { getDb } from '../db/index.js';
import { requireParent } from '../middleware.js';
import { localDateStr } from '../utils/date.js';
import { currentVersion } from '../about.js';

// ── 全局镜像版本 ────────────────────────────────────────────────
function getSyncVersion(db: ReturnType<typeof getDb>): number {
  const row = db.prepare("SELECT value FROM settings WHERE key = '_sync_version'").get() as
    | { value: string }
    | undefined;
  const n = row ? Number(row.value) : 0;
  return Number.isFinite(n) ? n : 0;
}

function bumpSyncVersion(db: ReturnType<typeof getDb>): number {
  const next = getSyncVersion(db) + 1;
  db.prepare(
    `INSERT INTO settings (key, value, updated_at) VALUES ('_sync_version', ?, unixepoch())
     ON CONFLICT(key) DO UPDATE SET value = excluded.value, updated_at = unixepoch()`
  ).run(String(next));
  return next;
}

/** 数字型设置读取，回退缺省（与 growth.ts getSetting 同口径） */
function getSetting(key: string, fallback: number): number {
  const db = getDb();
  const row = db.prepare('SELECT value FROM settings WHERE key = ?').get(key) as
    | { value: string }
    | undefined;
  const n = row ? Number(row.value) : NaN;
  return Number.isFinite(n) ? n : fallback;
}

// ── 结算结果 / 业务冲突 ─────────────────────────────────────────
type SettleResult = Record<string, unknown>;

/** 业务冲突（契约 C2 的 409），抛出后在 handler 统一转 409（不写 applied_ops） */
class SyncConflict extends Error {
  constructor(
    public code: string,
    message: string,
    public suggestion?: string
  ) {
    super(message);
  }
}

const CONFLICT_SUGGESTION: Record<string, string> = {
  daily_limit_reached: '今日已达上限，可改用临时加分（无每日限额）',
  balance_floor: '余额不足，已扣到 0 或无法再扣',
  insufficient_points: '积分不足，申请未提交',
  out_of_stock: '商品已兑完',
  already_reviewed: '该申请已处理',
  item_not_owned: '该项目不属于此小朋友',
  duplicate_pending: '已有相同申请在处理中',
};

// ── push 信封校验 ───────────────────────────────────────────────
const envelopeSchema = z.object({
  clientOpId: z.string().uuid(),
  deviceId: z.string().uuid(),
  createdAt: z.number().int().positive(),
  op: z.enum([
    'point_apply',
    'point_adjust',
    'growth_record',
    'task_submit',
    'exchange_submit',
    'task_approve',
    'task_reject',
    'exchange_approve',
    'exchange_reject',
  ]),
  payload: z.record(z.unknown()),
  baseVersion: z.number().int().optional(),
});

// 各 op 的 payload 校验（严格对齐现有路由入参）
const payloadSchemas = {
  point_apply: z.object({ userId: z.number().int().positive(), itemId: z.number().int().positive() }),
  point_adjust: z.object({
    userId: z.number().int().positive(),
    delta: z.number().int().refine((n) => n !== 0),
    note: z.string().max(100).optional(),
  }),
  growth_record: z.object({
    user_id: z.number().int().positive(),
    record_date: z.string().regex(/^\d{4}-\d{2}-\d{2}$/),
    height_cm: z.number().min(30).max(250).nullable().optional(),
    weight_kg: z.number().min(2).max(200).nullable().optional(),
    note: z.string().max(100).nullable().optional(),
  }),
  task_submit: z.object({ taskId: z.number().int().positive(), userId: z.number().int().positive() }),
  exchange_submit: z.object({
    userId: z.number().int().positive(),
    type: z.enum(['product', 'cash']),
    productId: z.number().int().positive().optional(),
    points: z.number().int().positive(),
    amount: z.number().optional(),
  }),
  task_approve: z.object({
    completionId: z.number().int().positive(),
    approve: z.literal(true),
    reviewedBy: z.number().int().positive(),
  }),
  task_reject: z.object({
    completionId: z.number().int().positive(),
    approve: z.literal(false),
    reason: z.string().max(100).optional(),
    reviewedBy: z.number().int().positive(),
  }),
  exchange_approve: z.object({
    requestId: z.number().int().positive(),
    approve: z.literal(true),
    reviewedBy: z.number().int().positive(),
  }),
  exchange_reject: z.object({
    requestId: z.number().int().positive(),
    approve: z.literal(false),
    reason: z.string().max(100).optional(),
    reviewedBy: z.number().int().positive(),
  }),
};

type OpName = keyof typeof payloadSchemas;

// ── 结算函数：逐条复刻现有路由的事务规则 ───────────────────────
// 每个函数都应当在调用方已开启的 better-sqlite3 事务内执行（保证结算+幂等原子）。
// 校验失败一律 throw SyncConflict，由 handler 转 409。

/** point_apply ← point-items.ts POST /point-items/apply */
function settlePointApply(actorId: number, p: z.infer<typeof payloadSchemas.point_apply>): SettleResult {
  const db = getDb();
  const item = db.prepare('SELECT * FROM point_items WHERE id = ? AND enabled = 1').get(p.itemId) as any;
  if (!item) throw new SyncConflict('invalid_input', '积分项不存在或已停用');
  const user = db.prepare("SELECT * FROM users WHERE id = ? AND role = 'child'").get(p.userId) as any;
  if (!user) throw new SyncConflict('invalid_input', '孩子账号不存在');
  if (item.owner_id != null && item.owner_id !== p.userId) {
    throw new SyncConflict('item_not_owned', '该项目不属于此小朋友');
  }
  if (item.points < 0 && user.total_points + item.points < 0) {
    throw new SyncConflict('balance_floor', '余额已为 0，不能再扣');
  }
  if (item.daily_limit > 0) {
    const record = db.prepare(
      'SELECT count FROM daily_completions WHERE user_id = ? AND item_id = ? AND date = ?'
    ).get(p.userId, p.itemId, localDateStr()) as { count: number } | undefined;
    if (record && record.count >= item.daily_limit) {
      throw new SyncConflict('daily_limit_reached', `今日已达上限（${item.daily_limit} 次）`);
    }
  }
  db.prepare('UPDATE users SET total_points = total_points + ? WHERE id = ?').run(item.points, p.userId);
  db.prepare(
    `INSERT INTO point_logs (user_id, delta, source, ref_id, note, created_by)
     VALUES (?, ?, 'daily', ?, ?, ?)`
  ).run(p.userId, item.points, item.id, item.name, actorId);
  db.prepare(
    `INSERT INTO daily_completions (user_id, item_id, date, count) VALUES (?, ?, ?, 1)
     ON CONFLICT(user_id, item_id, date) DO UPDATE SET count = count + 1`
  ).run(p.userId, item.id, localDateStr());
  const newBalance = (db.prepare('SELECT total_points FROM users WHERE id = ?').get(p.userId) as any).total_points;
  return { newBalance, delta: item.points };
}

/** point_adjust ← point-items.ts POST /point-items/adjust */
function settlePointAdjust(actorId: number, p: z.infer<typeof payloadSchemas.point_adjust>): SettleResult {
  const db = getDb();
  const user = db.prepare("SELECT * FROM users WHERE id = ? AND role = 'child'").get(p.userId) as any;
  if (!user) throw new SyncConflict('invalid_input', '孩子账号不存在');
  if (p.delta < 0 && user.total_points + p.delta < 0) {
    throw new SyncConflict('balance_floor', '余额已为 0，不能再扣');
  }
  db.prepare('UPDATE users SET total_points = total_points + ? WHERE id = ?').run(p.delta, p.userId);
  db.prepare(
    `INSERT INTO point_logs (user_id, delta, source, note, created_by) VALUES (?, ?, 'adjust', ?, ?)`
  ).run(p.userId, p.delta, p.note ?? null, actorId);
  const newBalance = (db.prepare('SELECT total_points FROM users WHERE id = ?').get(p.userId) as any).total_points;
  return { newBalance, delta: p.delta };
}

/** growth_record ← growth.ts POST /growth/records（同日覆盖差额 + 整段重刷，积分不追溯） */
function settleGrowthRecord(actorId: number, p: z.infer<typeof payloadSchemas.growth_record>): SettleResult {
  const db = getDb();
  const child = db.prepare("SELECT id, name FROM users WHERE id = ? AND role = 'child'").get(p.user_id) as any;
  if (!child) throw new SyncConflict('invalid_input', '孩子账号不存在');
  if (p.height_cm == null && p.weight_kg == null) {
    throw new SyncConflict('invalid_input', '身高和体重至少填一项');
  }

  const existing = db.prepare(
    'SELECT id, awarded, height_cm FROM growth_records WHERE user_id = ? AND record_date = ?'
  ).get(p.user_id, p.record_date) as { id: number; awarded: number | null; height_cm: number | null } | undefined;
  const prev = db.prepare(
    `SELECT height_cm FROM growth_records
     WHERE user_id = ? AND record_date < ? AND height_cm IS NOT NULL
     ORDER BY record_date DESC LIMIT 1`
  ).get(p.user_id, p.record_date) as { height_cm: number } | undefined;
  let baseline: number | null = prev?.height_cm ?? null;
  if (!prev && existing?.height_cm != null) baseline = null;

  const growCm = p.height_cm != null && baseline !== null ? p.height_cm - baseline : 0;
  const recordReward = Math.max(0, getSetting('growth_record_reward', 2));
  const perCm = getSetting('growth_reward_per_cm', 10);
  const calcAward = () => recordReward + (growCm !== 0 ? Math.round(growCm * perCm) : 0);

  let recordId = 0;
  let awarded = 0;
  if (existing) {
    const newAward = calcAward();
    awarded = newAward - (existing.awarded ?? 0);
    db.prepare(
      `UPDATE growth_records SET height_cm = ?, weight_kg = ?, note = ?, created_by = ?, grow_cm = ?, awarded = ? WHERE id = ?`
    ).run(
      p.height_cm ?? null, p.weight_kg ?? null, p.note ?? null, actorId,
      p.height_cm != null && baseline !== null ? Number(growCm.toFixed(1)) : null,
      newAward, existing.id
    );
    recordId = existing.id;
  } else {
    awarded = calcAward();
    const res = db.prepare(
      `INSERT INTO growth_records (user_id, record_date, height_cm, weight_kg, grow_cm, awarded, note, created_by)
       VALUES (?, ?, ?, ?, ?, ?, ?, ?)`
    ).run(
      p.user_id, p.record_date, p.height_cm ?? null, p.weight_kg ?? null,
      p.height_cm != null && baseline !== null ? Number(growCm.toFixed(1)) : null,
      awarded, p.note ?? null, actorId
    );
    recordId = Number(res.lastInsertRowid);
  }
  // 发/扣成长奖励（source='adjust' 复用现有口径，note 区分）
  if (awarded !== 0) {
    const parts: string[] = ['测量记录'];
    if (growCm !== 0) parts.push(growCm > 0 ? `长高 ${growCm.toFixed(1)}cm` : `身高回落 ${Math.abs(growCm).toFixed(1)}cm`);
    db.prepare(
      `INSERT INTO point_logs (user_id, delta, source, ref_id, note, created_by) VALUES (?, ?, 'adjust', ?, ?, ?)`
    ).run(p.user_id, awarded, recordId, parts.join(' · '), actorId);
    db.prepare('UPDATE users SET total_points = total_points + ? WHERE id = ?').run(awarded, p.user_id);
  }
  // 整段重刷 grow_cm（积分 awarded 不追溯）
  const rows = db.prepare(
    `SELECT id, height_cm FROM growth_records WHERE user_id = ? ORDER BY record_date ASC, id ASC`
  ).all(p.user_id) as Array<{ id: number; height_cm: number | null }>;
  const upd = db.prepare('UPDATE growth_records SET grow_cm = ? WHERE id = ?');
  let prevH: number | null = null;
  for (const r of rows) {
    if (r.height_cm == null) { upd.run(null, r.id); continue; }
    upd.run(prevH === null ? null : Number((r.height_cm - prevH).toFixed(1)), r.id);
    prevH = r.height_cm;
  }
  return { affectedId: recordId, growCm: Number(growCm.toFixed(1)), awarded, updated: Boolean(existing) };
}

/** task_submit ← adhoc-tasks.ts POST /adhoc-tasks/:id/submit-completion */
function settleTaskSubmit(p: z.infer<typeof payloadSchemas.task_submit>): SettleResult {
  const db = getDb();
  const task = db.prepare('SELECT * FROM adhoc_tasks WHERE id = ? AND user_id = ?').get(p.taskId, p.userId) as any;
  if (!task) throw new SyncConflict('invalid_input', '任务不存在或不属于该孩子');
  if (task.status !== 'active') throw new SyncConflict('invalid_input', '任务未在进行中');
  const existing = db.prepare(
    'SELECT status FROM task_completions WHERE task_id = ? AND user_id = ? ORDER BY created_at DESC LIMIT 1'
  ).get(p.taskId, p.userId) as { status: string } | undefined;
  if (existing) {
    if (existing.status === 'pending') throw new SyncConflict('duplicate_pending', '已有完成申请在处理中');
    if (existing.status === 'approved') throw new SyncConflict('duplicate_pending', '该任务已完成');
    db.prepare("DELETE FROM task_completions WHERE task_id = ? AND user_id = ? AND status = 'rejected'")
      .run(p.taskId, p.userId);
  }
  const r = db.prepare('INSERT INTO task_completions (task_id, user_id) VALUES (?, ?)').run(p.taskId, p.userId);
  return { affectedId: Number(r.lastInsertRowid) };
}

/** exchange_submit ← exchange-requests.ts POST /exchange-requests（不结算，只入库 pending） */
function settleExchangeSubmit(p: z.infer<typeof payloadSchemas.exchange_submit>): SettleResult {
  const db = getDb();
  if (p.type === 'product') {
    if (!p.productId) throw new SyncConflict('invalid_input', '缺少商品 ID');
    const product = db.prepare("SELECT * FROM products WHERE id = ? AND status = 'active'").get(p.productId) as any;
    if (!product) throw new SyncConflict('invalid_input', '商品不存在或已下架');
    if (product.stock !== -1 && product.stock <= 0) throw new SyncConflict('out_of_stock', '商品已兑完');
    const dup = db.prepare(
      "SELECT id FROM exchange_requests WHERE user_id = ? AND product_id = ? AND status = 'pending'"
    ).get(p.userId, p.productId);
    if (dup) throw new SyncConflict('duplicate_pending', '该商品已有待审核申请');
    const user = db.prepare('SELECT * FROM users WHERE id = ?').get(p.userId) as any;
    if (!user || user.total_points < product.cost) throw new SyncConflict('insufficient_points', '积分不足');
    const r = db.prepare(
      `INSERT INTO exchange_requests (user_id, type, product_id, points, amount, status)
       VALUES (?, 'product', ?, ?, 0, 'pending')`
    ).run(p.userId, p.productId, product.cost);
    return { affectedId: Number(r.lastInsertRowid), points: product.cost };
  }
  // cash
  const cashRate = getSetting('cash_rate', 10);
  if (cashRate <= 0 || p.points % cashRate !== 0) throw new SyncConflict('invalid_input', `积分必须是 ${cashRate} 的倍数`);
  const dup = db.prepare(
    "SELECT id FROM exchange_requests WHERE user_id = ? AND type = 'cash' AND status = 'pending'"
  ).get(p.userId);
  if (dup) throw new SyncConflict('duplicate_pending', '已有待审核的现金兑换申请');
  const user = db.prepare('SELECT * FROM users WHERE id = ?').get(p.userId) as any;
  if (!user || user.total_points < p.points) throw new SyncConflict('insufficient_points', '积分不足');
  const amount = p.points / cashRate;
  const r = db.prepare(
    `INSERT INTO exchange_requests (user_id, type, points, amount, status) VALUES (?, 'cash', ?, ?, 'pending')`
  ).run(p.userId, p.points, amount);
  return { affectedId: Number(r.lastInsertRowid), points: p.points, amount };
}

/** task_approve ← adhoc-tasks.ts POST /adhoc-tasks/completions/:id/approve */
function settleTaskApprove(actorId: number, p: z.infer<typeof payloadSchemas.task_approve>): SettleResult {
  const db = getDb();
  const tc = db.prepare(
    `SELECT tc.*, t.name as task_name, t.points as task_points FROM task_completions tc
     JOIN adhoc_tasks t ON t.id = tc.task_id WHERE tc.id = ?`
  ).get(p.completionId) as any;
  if (!tc) throw new SyncConflict('invalid_input', '完成申请不存在');
  if (tc.status !== 'pending') throw new SyncConflict('already_reviewed', '该申请已处理');
  const now = Math.floor(Date.now() / 1000);
  db.prepare('UPDATE users SET total_points = total_points + ? WHERE id = ?').run(tc.task_points, tc.user_id);
  db.prepare(
    `INSERT INTO point_logs (user_id, delta, source, ref_id, note, created_by) VALUES (?, ?, 'adhoc', ?, ?, ?)`
  ).run(tc.user_id, tc.task_points, tc.task_id, `任务：${tc.task_name}`, actorId);
  db.prepare("UPDATE task_completions SET status = 'approved', reviewed_by = ?, reviewed_at = ? WHERE id = ?")
    .run(actorId, now, p.completionId);
  db.prepare("UPDATE adhoc_tasks SET status = 'completed', completed_at = ? WHERE id = ?").run(now, tc.task_id);
  const newBalance = (db.prepare('SELECT total_points FROM users WHERE id = ?').get(tc.user_id) as any).total_points;
  return { newBalance, delta: tc.task_points, affectedId: p.completionId };
}

/** task_reject ← adhoc-tasks.ts POST /adhoc-tasks/completions/:id/reject */
function settleTaskReject(actorId: number, p: z.infer<typeof payloadSchemas.task_reject>): SettleResult {
  const db = getDb();
  const tc = db.prepare('SELECT * FROM task_completions WHERE id = ?').get(p.completionId) as any;
  if (!tc) throw new SyncConflict('invalid_input', '完成申请不存在');
  if (tc.status !== 'pending') throw new SyncConflict('already_reviewed', '该申请已处理');
  db.prepare("UPDATE task_completions SET status = 'rejected', reason = ?, reviewed_by = ?, reviewed_at = ? WHERE id = ?")
    .run(p.reason ?? null, actorId, Math.floor(Date.now() / 1000), p.completionId);
  return { affectedId: p.completionId };
}

/** exchange_approve ← exchange-requests.ts POST /exchange-requests/:id/approve */
function settleExchangeApprove(actorId: number, p: z.infer<typeof payloadSchemas.exchange_approve>): SettleResult {
  const db = getDb();
  const req0 = db.prepare('SELECT * FROM exchange_requests WHERE id = ?').get(p.requestId) as any;
  if (!req0) throw new SyncConflict('invalid_input', '兑换申请不存在');
  if (req0.status !== 'pending') throw new SyncConflict('already_reviewed', '该申请已处理');
  const user = db.prepare('SELECT * FROM users WHERE id = ?').get(req0.user_id) as any;
  if (user.total_points < req0.points) throw new SyncConflict('insufficient_points', '积分不足');
  if (req0.type === 'product' && req0.product_id) {
    const prod = db.prepare('SELECT * FROM products WHERE id = ?').get(req0.product_id) as any;
    if (!prod || prod.status !== 'active') throw new SyncConflict('invalid_input', '商品已下架');
    if (prod.stock !== -1 && prod.stock <= 0) throw new SyncConflict('out_of_stock', '商品已售罄');
  }
  db.prepare('UPDATE users SET total_points = total_points - ? WHERE id = ?').run(req0.points, req0.user_id);
  const prodName = req0.type === 'product'
    ? (db.prepare('SELECT name FROM products WHERE id = ?').get(req0.product_id) as any)?.name ?? '已删除'
    : `兑换现金 ${req0.amount}元`;
  db.prepare(
    `INSERT INTO point_logs (user_id, delta, source, ref_id, note, created_by) VALUES (?, ?, 'exchange', ?, ?, ?)`
  ).run(req0.user_id, -req0.points, req0.id, prodName, actorId);
  db.prepare("UPDATE exchange_requests SET status = 'approved', reviewed_by = ?, reviewed_at = ? WHERE id = ?")
    .run(actorId, Math.floor(Date.now() / 1000), p.requestId);
  if (req0.type === 'product' && req0.product_id) {
    db.prepare('UPDATE products SET stock = stock - 1 WHERE id = ? AND stock > 0').run(req0.product_id);
  }
  const newBalance = (db.prepare('SELECT total_points FROM users WHERE id = ?').get(req0.user_id) as any).total_points;
  return { newBalance, delta: -req0.points, affectedId: p.requestId };
}

/** exchange_reject ← exchange-requests.ts POST /exchange-requests/:id/reject */
function settleExchangeReject(actorId: number, p: z.infer<typeof payloadSchemas.exchange_reject>): SettleResult {
  const db = getDb();
  const r = db.prepare(
    `UPDATE exchange_requests SET status = 'rejected', reason = ?, reviewed_by = ?, reviewed_at = ?
     WHERE id = ? AND status = 'pending'`
  ).run(p.reason ?? null, actorId, Math.floor(Date.now() / 1000), p.requestId);
  if (r.changes === 0) throw new SyncConflict('already_reviewed', '该申请已处理');
  return { affectedId: p.requestId };
}

/** 检查操作者权限：家长类操作必须是家长；孩子提交类操作者只能是孩子本人 */
function assertPermission(req: FastifyRequest, op: OpName, payload: Record<string, unknown>): void {
  const actor = req.user!;
  const parentOps: OpName[] = [
    'point_apply', 'point_adjust', 'growth_record',
    'task_approve', 'task_reject', 'exchange_approve', 'exchange_reject',
  ];
  if (parentOps.includes(op)) {
    if (actor.role !== 'parent') throw new SyncConflict('invalid_input', '该操作仅家长可执行');
    return;
  }
  // task_submit / exchange_submit：孩子本人
  const target = payload.userId;
  if (actor.sub !== target) throw new SyncConflict('invalid_input', '只能提交自己的申请');
}

/** 按 op 分派结算（在调用方事务内执行） */
function executeOp(actorId: number, op: OpName, payload: Record<string, unknown>): SettleResult {
  switch (op) {
    case 'point_apply': return settlePointApply(actorId, payloadSchemas.point_apply.parse(payload));
    case 'point_adjust': return settlePointAdjust(actorId, payloadSchemas.point_adjust.parse(payload));
    case 'growth_record': return settleGrowthRecord(actorId, payloadSchemas.growth_record.parse(payload));
    case 'task_submit': return settleTaskSubmit(payloadSchemas.task_submit.parse(payload));
    case 'exchange_submit': return settleExchangeSubmit(payloadSchemas.exchange_submit.parse(payload));
    case 'task_approve': return settleTaskApprove(actorId, payloadSchemas.task_approve.parse(payload));
    case 'task_reject': return settleTaskReject(actorId, payloadSchemas.task_reject.parse(payload));
    case 'exchange_approve': return settleExchangeApprove(actorId, payloadSchemas.exchange_approve.parse(payload));
    case 'exchange_reject': return settleExchangeReject(actorId, payloadSchemas.exchange_reject.parse(payload));
  }
}

// ── 路由注册 ────────────────────────────────────────────────────
export function registerSyncRoutes(app: FastifyInstance) {
  // C0 · GET /api/health —— 无鉴权、不查库、不写日志（探测风暴友好）
  // 注意：middleware.ts PUBLIC_PATHS 已放行 /api/health
  app.get('/health', async () => ({
    ok: true,
    serverTime: Math.floor(Date.now() / 1000),
    version: currentVersion(),
  }));

  // C2 · POST /api/sync/push —— 单条草稿回放（幂等）
  app.post('/sync/push', async (req, reply) => {
    const parsed = envelopeSchema.safeParse(req.body);
    if (!parsed.success) {
      return reply.code(400).send({ error: 'invalid_input', details: parsed.error.flatten() });
    }
    const env = parsed.data;
    const db = getDb();

    // 1) 幂等命中：原样返回首次结果，不重复结算
    const cached = db.prepare('SELECT result_json, server_version FROM applied_ops WHERE op_id = ?')
      .get(env.clientOpId) as { result_json: string; server_version: number } | undefined;
    if (cached) {
      const result = JSON.parse(cached.result_json) as SettleResult;
      return {
        clientOpId: env.clientOpId,
        status: 'applied',
        result,
        serverVersion: cached.server_version,
        idempotentReplay: true,
      };
    }

    // 2) payload 形状校验（逐 op）
    const schema = payloadSchemas[env.op];
    const payloadCheck = schema.safeParse(env.payload);
    if (!payloadCheck.success) {
      return reply.code(400).send({ error: 'invalid_input', details: payloadCheck.error.flatten() });
    }

    // 3) 权限校验
    try {
      assertPermission(req, env.op, env.payload);
    } catch (e) {
      if (e instanceof SyncConflict) {
        return reply.code(400).send({ error: e.code, message: e.message });
      }
      throw e;
    }

    // 4) 结算 + 写幂等 + 递增版本，同一事务
    const actorId = req.user!.sub;
    let serverVersion = 0;
    let result: SettleResult = {};
    try {
      const txn = db.transaction(() => {
        result = executeOp(actorId, env.op, env.payload);
        serverVersion = bumpSyncVersion(db);
        db.prepare(
          `INSERT INTO applied_ops (op_id, device_id, op, result_json, server_version)
           VALUES (?, ?, ?, ?, ?)`
        ).run(env.clientOpId, env.deviceId, env.op, JSON.stringify(result), serverVersion);
      });
      txn.immediate();
    } catch (e) {
      if (e instanceof SyncConflict) {
        // 409 冲突不写 applied_ops（没生效）
        return reply.code(409).send({
          clientOpId: env.clientOpId,
          status: 'conflict',
          error: e.code,
          message: e.message,
          suggestion: e.suggestion ?? CONFLICT_SUGGESTION[e.code] ?? '',
        });
      }
      // zod 解析异常等 → 400
      if ((e as any)?.issues) {
        return reply.code(400).send({ error: 'invalid_input' });
      }
      throw e;
    }

    return { clientOpId: env.clientOpId, status: 'applied', result, serverVersion };
  });

  // C3 · GET /api/sync/pull?since= —— 拉镜像（当前为全量过渡方案，契约允许）
  // 家庭数据量几百行，full=true 整体替换最稳；since 仅作诊断回显，不据此裁剪。
  app.get('/sync/pull', async (req) => {
    const db = getDb();
    const query = req.query as Record<string, string | undefined> | undefined;
    const since = query?.since ? Number(query.since) : 0;

    // 白名单：每张表的下发列。users 只发业务字段，敏感列永不进白名单。
    const TABLES: Record<string, string> = {
      users: 'id, name, role, avatar, birthday, sex, total_points, created_at',
      point_items: '*',
      daily_completions: '*',
      adhoc_tasks: '*',
      task_completions: '*',
      point_logs: '*',
      products: '*',
      exchange_requests: '*',
      growth_records: '*',
      settings: '*',
    };
    const changes: Record<string, unknown[]> = {};
    for (const [table, cols] of Object.entries(TABLES)) {
      changes[table] = db.prepare(`SELECT ${cols} FROM ${table}`).all() as unknown[];
    }

    return {
      serverTime: Math.floor(Date.now() / 1000),
      serverVersion: getSyncVersion(db),
      full: true,
      since: Number.isFinite(since) ? since : 0,
      changes,
      deleted: {},
    };
  });
}
