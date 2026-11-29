import { test } from 'node:test';
import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import { alice, bob, official, createReplayDb, roleRunner } from './support/replay.mjs';

/* CP-60: an owner may edit or withdraw a submitted report only while it is untouched (Pending, no votes, no official priority). */
async function fixture() {
  const db = await createReplayDb();
  const as = roleRunner(db);
  const q = (uid, sql, params = [], role = 'authenticated') => as(role, uid, async () => (await db.query(sql, params)).rows);
  const submit = async () => {
    const id = randomUUID();
    await q(alice, 'select * from public.submit_report($1,$2,$3,$4,$5)', [id, 'Road Damage', 'A large pothole near the school.', 'Main Road', 'Alangilan']);
    return id;
  };
  const edit = (uid, id, over = {}) => q(uid, 'select * from public.edit_report($1,$2,$3,$4,$5,$6)',
    [id, over.category ?? 'Garbage', over.description ?? 'Corrected: garbage pile by the corner store.', over.location ?? 'Corner store', over.barangay ?? 'Alangilan', over.city ?? 'Batangas City']);
  const withdraw = (uid, id) => q(uid, 'select public.withdraw_report($1)', [id]);
  const rowAsAdmin = async (id) => (await db.query('select * from public.reports where id=$1', [id])).rows[0];
  return { db, q, submit, edit, withdraw, rowAsAdmin };
}

test('the owner can correct an untouched report and nothing else changes', async () => {
  const { db, submit, edit, rowAsAdmin } = await fixture();
  try {
    const id = await submit();
    const [row] = await edit(alice, id);
    assert.equal(row.category, 'Garbage'); assert.equal(row.description, 'Corrected: garbage pile by the corner store.');
    assert.equal(row.location, 'Corner store'); assert.equal(row.status, 'Pending'); assert.equal(row.owner_id, alice);
    assert.equal((await rowAsAdmin(id)).vote_count, 0);
  } finally { await db.close(); }
});

test('edit validates like submit and never lets another account or an official change it', async () => {
  const { db, submit, edit, withdraw } = await fixture();
  try {
    const id = await submit();
    await assert.rejects(edit(alice, id, { description: 'short' }), /check/i);
    await assert.rejects(edit(alice, id, { category: 'Nonsense' }), /check/i);
    await assert.rejects(edit(alice, id, { city: 'Atlantis' }), /check/i);
    await assert.rejects(edit(bob, id), /Only the owner/);
    await assert.rejects(edit(official, id), /Only the owner/);
    await assert.rejects(withdraw(bob, id), /Only the owner/);
    await assert.rejects(withdraw(official, id), /Only the owner/);
    await assert.rejects(edit(null, id), /Sign in first|permission denied/i);
  } finally { await db.close(); }
});

test('a vote locks the report against edit and withdraw', async () => {
  const { db, q, submit, edit, withdraw } = await fixture();
  try {
    const id = await submit();
    await q(bob, 'select * from public.vote_report($1,true)', [id]);
    await assert.rejects(edit(alice, id), /can no longer be changed/);
    await assert.rejects(withdraw(alice, id), /can no longer be withdrawn/);
  } finally { await db.close(); }
});

test('an official status change or a priority-only change locks the report', async () => {
  const { db, q, submit, edit, withdraw } = await fixture();
  try {
    const a = await submit(); const b = await submit();
    await q(official, "select * from public.update_report_status($1,'Under Review','Low')", [a]);
    await assert.rejects(edit(alice, a), /can no longer be changed/);
    await assert.rejects(withdraw(alice, a), /can no longer be withdrawn/);
    await q(official, "select * from public.update_report_status($1,'Pending','High')", [b]);
    await assert.rejects(edit(alice, b), /can no longer be changed/);
    await assert.rejects(withdraw(alice, b), /can no longer be withdrawn/);
  } finally { await db.close(); }
});

test('a withdrawn report disappears for everyone, is kept for audit and is closed to every action', async () => {
  const { db, q, submit, edit, withdraw, rowAsAdmin } = await fixture();
  try {
    const id = await submit();
    assert.equal((await q(bob, 'select id from public.reports where id=$1', [id])).length, 1);
    await withdraw(alice, id);
    await withdraw(alice, id);   // idempotent
    for (const uid of [alice, bob, official]) assert.equal((await q(uid, 'select id from public.reports where id=$1', [id])).length, 0, uid);
    assert.ok((await rowAsAdmin(id)).withdrawn_at, 'row kept with a withdrawn_at timestamp');
    await assert.rejects(q(bob, 'select * from public.vote_report($1,true)', [id]), /Report not found/);
    await assert.rejects(q(official, "select * from public.update_report_status($1,'Under Review','Low')", [id]), /Report not found/);
    await assert.rejects(edit(alice, id), /Report not found/);
    assert.equal((await db.query('select count(*)::int n from public.notifications')).rows[0].n, 0);
  } finally { await db.close(); }
});

test('anonymous callers cannot use the new functions', async () => {
  const { db, q, submit } = await fixture();
  try {
    const id = await submit();
    await assert.rejects(q(null, 'select public.withdraw_report($1)', [id], 'anon'), /permission denied/i);
    await assert.rejects(q(null, "select * from public.edit_report($1,'Garbage','Long enough description','Place','Alangilan','Batangas City')", [id], 'anon'), /permission denied/i);
  } finally { await db.close(); }
});
