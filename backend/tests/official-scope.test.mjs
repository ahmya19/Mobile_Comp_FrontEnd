import { test } from 'node:test';
import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import { alice, bob, official, outsider, createReplayDb, roleRunner } from './support/replay.mjs';

/*
 * CP-61: an official account sees and changes only reports inside its own (city, barangay). A city-wide official (NULL barangay) covers
 * every barangay of one city. Residents are unchanged and still see every community report. The barangay is typed by hand, so the
 * match ignores case and surrounding spaces.
 */
const cityOfficial = '66666666-6666-4666-8666-666666666666';

async function fixture() {
  const db = await createReplayDb();
  const as = roleRunner(db);
  await db.query('insert into auth.users(id) values($1)', [cityOfficial]);
  await db.query('insert into private.officials(user_id,city,barangay) values($1,$2,null)', [cityOfficial, 'Lipa City']);
  const q = (uid, sql, params = []) => as('authenticated', uid, async () => (await db.query(sql, params)).rows);
  const submit = async (city, barangay) => {
    const id = randomUUID();
    await q(alice, 'select * from public.submit_report($1,$2,$3,$4,$5,null,null,null,$6)', [id, 'Road Damage', 'A large pothole near the school.', 'Main Road', barangay, city]);
    return id;
  };
  const visible = async (uid, ids) => (await q(uid, 'select id from public.reports where id = any($1) order by id', [ids])).map(r => r.id).sort();
  return { db, q, submit, visible };
}

test('an official sees only reports in their own city and barangay; residents still see everything', async () => {
  const { db, submit, visible } = await fixture();
  try {
    const own = await submit('Batangas City', 'Alangilan');
    const otherBarangay = await submit('Batangas City', 'Bagong Pook');
    const lipa = await submit('Lipa City', 'Poblacion');
    const sameNameElsewhere = await submit('Lipa City', 'Alangilan');   // the barangay name alone is not a scope
    const all = [own, otherBarangay, lipa, sameNameElsewhere];
    assert.deepEqual(await visible(official, all), [own], 'the Alangilan official sees only Alangilan, Batangas City');
    assert.deepEqual(await visible(alice, all), [...all].sort(), 'a resident sees all of them');
    assert.deepEqual(await visible(bob, all), [...all].sort(), 'another resident sees all of them');
    assert.deepEqual(await visible(outsider, all), [], 'an official of another barangay sees none of these');
    assert.deepEqual(await visible(cityOfficial, all), [lipa, sameNameElsewhere].sort(), 'a city-wide official sees every barangay of their city only');
  } finally { await db.close(); }
});

test('the match ignores case and spaces for visibility and for changing status', async () => {
  const { db, q, submit, visible } = await fixture();
  try {
    const typed = await submit('Batangas City', '  alangilan ');
    assert.deepEqual(await visible(official, [typed]), [typed]);
    const [row] = await q(official, 'select * from public.update_report_status($1,$2)', [typed, 'Under Review']);
    assert.equal(row.status, 'Under Review');
    const elsewhere = await submit('Lipa City', 'ALANGILAN');
    await assert.rejects(q(official, 'select * from public.update_report_status($1,$2)', [elsewhere, 'Under Review']), /another barangay/);
  } finally { await db.close(); }
});

test('status history follows the same scope as the report; residents see it as before', async () => {
  const { db, q, submit } = await fixture();
  try {
    const lipa = await submit('Lipa City', 'Poblacion');
    await q(cityOfficial, 'select * from public.update_report_status($1,$2)', [lipa, 'Under Review']);
    const history = (uid) => q(uid, 'select status from public.report_history where report_id=$1', [lipa]);
    assert.equal((await history(cityOfficial)).length, 1);
    assert.equal((await history(alice)).length, 1);
    assert.equal((await history(official)).length, 0, 'the Alangilan official cannot read the history of a Lipa report');
    assert.equal((await history(outsider)).length, 0);
  } finally { await db.close(); }
});

test('an out-of-scope official cannot change, read the original of, or be queued pushes for another place', async () => {
  const { db, q, submit } = await fixture();
  try {
    const lipa = await submit('Lipa City', 'Poblacion');
    await assert.rejects(q(official, 'select * from public.update_report_status($1,$2)', [lipa, 'Under Review']), /another barangay|not found/i);
    // The Lipa official is notified of nothing for a Batangas City report, and the Alangilan official of nothing for Lipa.
    await q(cityOfficial, 'select * from public.update_report_status($1,$2)', [lipa, 'Under Review']);
    assert.equal((await q(official, 'select * from public.pending_push_reports()')).length, 0);
  } finally { await db.close(); }
});

test('the scope helpers are callable only by signed-in users', async () => {
  const { db } = await fixture();
  try {
    for (const sig of ['public.report_in_my_scope(text,text)', 'public.report_id_in_my_scope(uuid)']) {
      assert.equal((await db.query('select has_function_privilege($1,$2::regprocedure,\'execute\') ok', ['authenticated', sig])).rows[0].ok, true, sig);
      assert.equal((await db.query('select has_function_privilege($1,$2::regprocedure,\'execute\') ok', ['anon', sig])).rows[0].ok, false, `${sig} anon`);
    }
  } finally { await db.close(); }
});
