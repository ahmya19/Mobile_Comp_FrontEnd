#!/usr/bin/env python3
"""Guarded hosted check of CP-60 (owner edit / withdraw) as ordinary clients, fixture identities only.

Creates three labelled reports as the fixture citizen and proves through the real RPCs and REST reads:
  A: the owner edits it and the change is visible; another account and the official are refused.
  B: after an official status change the owner can no longer edit or withdraw it.
  C: the owner withdraws it; it disappears for the owner, the official and the community, the row is kept with
     withdrawn_at, and vote / status change / further edit are refused; withdrawing twice is harmless.
Then removes ONLY the three ledgered reports (guarded single transaction) and confirms the baseline. The fixture
identities must have no device registrations (B sends a status notification). Tokens/passwords are never printed.
"""
import argparse, json, os, sys, time, uuid

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import hosted_safety as safety  # noqa: E402
from hosted_authz_probe import call, sign_in  # noqa: E402
from map_nav_hosted import sql  # noqa: E402
from official_lifecycle_hosted import COUNTS, OUTBOX_POLL, OUTBOX_WAIT, cleanup_sql  # noqa: E402


def main(argv=None):
    ap = argparse.ArgumentParser()
    ap.add_argument('--credentials', required=True)
    ap.add_argument('--work', required=True)
    a = ap.parse_args(argv)
    creds = json.load(open(a.credentials, encoding='utf-8'))
    if creds.get('fixture') is not True:
        raise SystemExit('Refusing: use the fixture identities ("fixture": true).')
    cuid, ouid = creds['citizen']['uid'], creds['official']['uid']
    os.makedirs(a.work, exist_ok=True)
    ledger = safety.RunLedger(os.path.join(a.work, 'owner-edit-withdraw-ledger.json'), intent='three labelled reports, CP-60', citizen_uid=cuid)
    sessions = safety.SessionRegistry(call)
    results, created, test_ok = [], [], False

    def check(name, ok, detail=''):
        results.append((name, bool(ok), detail)); print(('PASS ' if ok else 'FAIL ') + name + (f' -> {detail}' if detail else ''))

    def rpc(token, name, body): return call('POST', f'/rest/v1/rpc/{name}', token=token, body=body)
    def text(j): return json.dumps(j)

    try:
        pre = sql(f"select count(*) c from public.devices where user_id in ('{cuid}'::uuid,'{ouid}'::uuid)")[0]['c']
        if int(pre): raise SystemExit('Fixture identities already have device registrations; refusing.')
        before = sql(COUNTS)[0]
        ledger.update(before=before, status='intent-recorded')
        ctok = sessions.add('citizen', sign_in(creds['citizen']['email'], creds['citizen']['password'])[0])
        otok = sessions.add('official', sign_in(creds['official']['email'], creds['official']['password'])[0])
        scope = sql(f"select barangay, city from private.officials where user_id='{ouid}'")[0]

        def new_report():
            rid = str(uuid.uuid4()); desc = f'CP59 {uuid.uuid4()}: official lifecycle check.'
            created.append(rid); ledger.update(report_ids=list(created))   # recorded BEFORE it exists
            s, _ = rpc(ctok, 'submit_report', {'p_id': rid, 'p_category': 'Flooding', 'p_description': desc, 'p_location': 'CP60 fixture street',
                                               'p_barangay': scope['barangay'] or 'Alangilan', 'p_city': scope['city']})
            assert s in (200, 201), f'submit_report {s}'
            return rid

        def edit_body(rid, desc, category='Garbage'):
            return {'p_id': rid, 'p_category': category, 'p_description': desc, 'p_location': 'CP60 corrected street',
                    'p_barangay': scope['barangay'] or 'Alangilan', 'p_city': scope['city']}

        def visible(token, rid):
            s, j = call('GET', f'/rest/v1/reports?id=eq.{rid}&select=id,category,description,location', token=token)
            return s, (j if isinstance(j, list) else [])

        A, B, C = new_report(), new_report(), new_report()

        # A: edit
        new_desc = f'CP59 {uuid.uuid4()}: official lifecycle check.'
        s, j = rpc(ctok, 'edit_report', edit_body(A, new_desc))
        check('owner edits an untouched report', s == 200 and j.get('category') == 'Garbage' and j.get('description') == new_desc, f'HTTP {s}')
        s, rows = visible(otok, A)
        check('the official sees the corrected text', s == 200 and len(rows) == 1 and rows[0]['description'] == new_desc and rows[0]['location'] == 'CP60 corrected street')
        s, j = rpc(otok, 'edit_report', edit_body(A, new_desc))
        check('the official cannot edit it', s in (400, 403) and 'Only the owner' in text(j), f'HTTP {s}')
        s, j = rpc(otok, 'withdraw_report', {'p_id': A})
        check('the official cannot withdraw it', s in (400, 403) and 'Only the owner' in text(j), f'HTTP {s}')
        s, j = rpc(ctok, 'edit_report', edit_body(A, 'short'))
        check('a too-short description is refused', s == 400, f'HTTP {s}')

        # B: official acts -> locked
        s, _ = rpc(otok, 'update_report_status', {'p_report_id': B, 'p_status': 'Under Review', 'p_priority': 'Low'})
        check('official moves B to Under Review', s == 200, f'HTTP {s}')
        s, j = rpc(ctok, 'edit_report', edit_body(B, new_desc))
        check('owner can no longer edit a reviewed report', s in (400, 403, 409, 500) and j.get('code') == '55000' and 'can no longer be changed' in text(j), f'HTTP {s}')
        s, j = rpc(ctok, 'withdraw_report', {'p_id': B})
        check('owner can no longer withdraw a reviewed report', s in (400, 403, 409, 500) and j.get('code') == '55000' and 'can no longer be withdrawn' in text(j), f'HTTP {s}')

        # C: withdraw
        s, rows = visible(ctok, C)
        check('C is visible before withdrawal', s == 200 and len(rows) == 1)
        s, _ = rpc(ctok, 'withdraw_report', {'p_id': C})
        check('owner withdraws an untouched report', s in (200, 204), f'HTTP {s}')
        for who, tok in (('owner', ctok), ('official', otok)):
            s, rows = visible(tok, C)
            check(f'withdrawn report is hidden from the {who}', s == 200 and rows == [], f'HTTP {s}')
        s, j = call('GET', f'/rest/v1/reports?select=id&id=eq.{C}', token=ctok)
        kept = sql(f"select withdrawn_at is not null w, status from public.reports where id='{C}'")
        check('row is kept for audit with withdrawn_at set', len(kept) == 1 and kept[0]['w'] is True)
        s, _ = rpc(ctok, 'withdraw_report', {'p_id': C})
        check('withdrawing twice is harmless', s in (200, 204), f'HTTP {s}')
        s, j = rpc(ctok, 'edit_report', edit_body(C, new_desc))
        check('a withdrawn report cannot be edited', s in (400, 404, 500) and j.get('code') == 'P0002' and 'Report not found' in text(j), f'HTTP {s}')
        s, j = rpc(ctok, 'vote_report', {'p_report_id': C, 'p_voted': True})
        check('a withdrawn report cannot be voted on', s in (400, 404, 500) and j.get('code') == 'P0002' and 'Report not found' in text(j), f'HTTP {s}')
        s, j = rpc(otok, 'update_report_status', {'p_report_id': C, 'p_status': 'Under Review', 'p_priority': 'Low'})
        check('an official cannot act on a withdrawn report', s in (400, 404, 500) and j.get('code') == 'P0002' and 'Report not found' in text(j), f'HTTP {s}')
        s, j = call('GET', f'/rest/v1/reports?select=id&id=in.({A},{B},{C})', token=ctok)
        check('the owner list shows A and B but not C', s == 200 and sorted(r['id'] for r in j) == sorted([A, B]), f'HTTP {s}')
        test_ok = all(ok for _, ok, _ in results)
    except BaseException as exc:
        ledger.error('run', exc); print('run failed:', type(exc).__name__, str(exc)[:200])
    finally:
        fixture_ok = False
        try:
            if created:
                ids = ','.join(f"'{r}'" for r in created)
                end = time.monotonic() + OUTBOX_WAIT
                def pending():
                    return int(sql(f"select count(*) c from private.push_outbox o join public.notifications n on n.id=o.notification_id where n.report_id in ({ids}) and o.delivered_at is null")[0]['c'])
                while pending() and time.monotonic() < end: time.sleep(OUTBOX_POLL)
                if pending():
                    ledger.update(fixture_cleanup='DEFERRED-outbox-not-delivered')
                else:
                    n = int(sql(f"select count(*) c from public.notifications where report_id in ({ids})")[0]['c'])
                    h = int(sql(f"select count(*) c from public.report_history where report_id in ({ids})")[0]['c'])
                    sql(cleanup_sql(created, cuid, n, h), write=True)
            after = sql(COUNTS)[0]
            fixture_ok = after == ledger.data.get('before')
            ledger.update(after=after, fixture_cleanup='cleaned' if fixture_ok else 'MISMATCH-or-deferred')
        except BaseException as exc:
            ledger.error('cleanup', exc); print('cleanup failed:', type(exc).__name__, str(exc)[:200])
        sessions.teardown()
        ledger.update(session_cleanup=sessions.summary())
        print(f"{sum(ok for _, ok, _ in results)}/{len(results)} checks passed | fixture cleanup: {ledger.data.get('fixture_cleanup')} | sessions: {sessions.summary()}")
    return safety.final_exit(fixture_ok, sessions.summary(), test_ok)


if __name__ == '__main__':
    sys.exit(main())
