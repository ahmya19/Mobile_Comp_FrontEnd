#!/usr/bin/env python3
"""Guarded hosted check of the official status workflow, as ordinary clients (public key + fixture sessions only).

Creates TWO labelled reports as the fixture citizen (one inside the fixture official's authority, one in another city),
then proves through the real RPCs: illegal moves are refused; every legal status change is accepted and notifies the
reporter exactly once; a priority-only change is silent; a citizen cannot change status; an official cannot touch a report
in another city; the official cannot read the citizen's notifications. Finally removes ONLY the two ledgered reports with
their notifications and history in one guarded transaction and confirms the baseline. Fixture identities only (the status
change sends a push to registered devices, so the fixture identities must have none). Tokens and passwords are never printed.
Use a fresh --work directory outside the repository.
"""
import argparse, json, os, re, sys, time, uuid

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import hosted_safety as safety  # noqa: E402
from hosted_authz_probe import call, sign_in  # noqa: E402
from map_nav_hosted import sql  # noqa: E402

MARK = re.compile(r'CP59 [0-9a-f-]{36}: official lifecycle check\.')
COUNTS = ("select (select count(*) from public.reports) r,(select count(*) from public.notifications) n,"
          "(select count(*) from public.report_history) h,(select count(*) from private.push_outbox) o,"
          "(select count(*) from public.devices) d")
OUTBOX_WAIT, OUTBOX_POLL = 120, 4


def cleanup_sql(report_ids, owner, notice_expected, hist_expected):
    for value in (owner, *report_ids):
        if not safety.valid_uuid(value): raise ValueError('Invalid identifier in cleanup scope.')
    ids = ','.join(f"'{r}'" for r in report_ids)
    return (f"begin; do $$ begin "
            f"perform 1 from public.reports where id in ({ids}) for update; "
            f"if (select count(*) from public.reports where id in ({ids}) and owner_id='{owner}' and source='app' and vote_count=0 "
            f"and description ~ '^CP59 [0-9a-f-]{{36}}: official lifecycle check\\.$' and photo_path is null and original_path is null)<>{len(report_ids)} "
            f"then raise exception 'Fixture identity mismatch; cleanup refused'; end if; "
            f"if (select count(*) from public.notifications where report_id in ({ids}))<>{notice_expected} "
            f"or exists(select 1 from public.notifications where report_id in ({ids}) and user_id<>'{owner}') "
            f"then raise exception 'Unexpected notification references; cleanup refused'; end if; "
            f"if (select count(*) from public.report_history where report_id in ({ids}))<>{hist_expected} "
            f"then raise exception 'Unexpected history references; cleanup refused'; end if; "
            f"if exists(select 1 from public.report_votes where report_id in ({ids})) or exists(select 1 from private.sms_receipts where report_id in ({ids})) "
            f"then raise exception 'Unexpected vote or SMS references; cleanup refused'; end if; "
            f"delete from public.notifications where report_id in ({ids}); delete from public.report_history where report_id in ({ids}); "
            f"delete from public.reports where id in ({ids}); end $$; commit;")


def main(argv=None):
    ap = argparse.ArgumentParser()
    ap.add_argument('--credentials', required=True)
    ap.add_argument('--work', required=True)
    a = ap.parse_args(argv)
    creds = json.load(open(a.credentials, encoding='utf-8'))
    if creds.get('fixture') is not True:
        raise SystemExit('Refusing: status changes send pushes; use the fixture identities ("fixture": true).')
    cuid, ouid = creds['citizen']['uid'], creds['official']['uid']
    os.makedirs(a.work, exist_ok=True)
    ledger = safety.RunLedger(os.path.join(a.work, 'official-lifecycle-ledger.json'), intent='two labelled reports, official lifecycle', citizen_uid=cuid)
    sessions = safety.SessionRegistry(call)
    results, created, test_ok = [], [], False

    def check(name, ok, detail=''):
        results.append((name, bool(ok), detail)); print(('PASS ' if ok else 'FAIL ') + name + (f' -> {detail}' if detail else ''))

    def rpc(token, name, body):
        return call('POST', f'/rest/v1/rpc/{name}', token=token, body=body)

    try:
        pre = sql(f"select count(*) c from public.devices where user_id in ('{cuid}'::uuid,'{ouid}'::uuid)")[0]['c']
        if int(pre): raise SystemExit('Fixture identities already have device registrations; refusing so no other device receives a push.')
        before = sql(COUNTS)[0]
        ledger.update(before=before, status='intent-recorded')
        ctok = sessions.add('citizen', sign_in(creds['citizen']['email'], creds['citizen']['password'])[0])
        otok = sessions.add('official', sign_in(creds['official']['email'], creds['official']['password'])[0])
        scope = sql(f"select barangay, city from private.officials where user_id='{ouid}'")[0]
        ledger.update(official_scope=scope)

        def new_report(city):
            rid = str(uuid.uuid4()); desc = f'CP59 {uuid.uuid4()}: official lifecycle check.'
            created.append(rid); ledger.update(report_ids=list(created))   # recorded BEFORE it exists
            s, j = rpc(ctok, 'submit_report', {'p_id': rid, 'p_category': 'Flooding', 'p_description': desc, 'p_location': 'CP59 fixture street',
                                               'p_barangay': scope['barangay'] or 'Alangilan', 'p_city': city})
            assert s in (200, 201), f'submit_report {s}'
            return rid

        home = new_report(scope['city'])
        away = new_report('Lipa City' if scope['city'] != 'Lipa City' else 'Batangas City')

        def status(rid): return sql(f"select status, official_priority, priority from public.reports where id='{rid}'")[0]
        def notes(): return sql(f"select message, read from public.notifications where report_id='{home}' order by created_at")

        s, j = call('GET', f'/rest/v1/reports?id=eq.{home}&select=id,status', token=otok)
        check('official can read the in-scope report', s == 200 and len(j) == 1 and j[0]['status'] == 'Pending', f'HTTP {s}')

        s, j = rpc(otok, 'update_report_status', {'p_report_id': home, 'p_status': 'Resolved', 'p_priority': 'Low'})
        check('Pending -> Resolved is refused (illegal)', s == 400 and 'Illegal status transition' in json.dumps(j), f'HTTP {s}')
        check('refused move changed nothing and notified nobody', status(home)['status'] == 'Pending' and not notes())

        chain = [('Under Review', 'under review'), ('In Progress', 'in progress'), ('Resolved', 'resolved'), ('Under Review', 'under review'), ('Rejected', 'rejected')]
        for i, (to, word) in enumerate(chain, 1):
            s, j = rpc(otok, 'update_report_status', {'p_report_id': home, 'p_status': to, 'p_priority': 'Low'})
            got = notes()
            check(f'-> {to} accepted, {i} notification(s)', s == 200 and status(home)['status'] == to and len(got) == i and got[-1]['message'] == f'Your Flooding report is {word}.',
                  f'HTTP {s}, message={got[-1]["message"] if got else None}')
            if i == 2:   # priority-only change while In Progress: silent
                s, j = rpc(otok, 'update_report_status', {'p_report_id': home, 'p_status': 'In Progress', 'p_priority': 'High'})
                check('priority-only change accepted but silent', s == 200 and status(home)['official_priority'] == 'High' and len(notes()) == 2, f'HTTP {s}')

        hist = sql(f"select count(*) c from public.report_history where report_id='{home}'")[0]['c']
        check('history has exactly the 5 status changes (not the priority-only one)', int(hist) == 5, str(hist))

        s, j = rpc(ctok, 'update_report_status', {'p_report_id': home, 'p_status': 'Under Review', 'p_priority': 'Low'})
        check('citizen cannot change status', s in (400, 403) and 'Only an assigned official' in json.dumps(j), f'HTTP {s}')
        s, j = rpc(otok, 'update_report_status', {'p_report_id': away, 'p_status': 'Under Review', 'p_priority': 'Low'})
        check('official cannot change a report in another city', s in (400, 403) and 'another barangay' in json.dumps(j), f'HTTP {s}')
        check('out-of-scope report unchanged, no notification', status(away)['status'] == 'Pending' and
              int(sql(f"select count(*) c from public.notifications where report_id='{away}'")[0]['c']) == 0)
        s, j = call('GET', f'/rest/v1/notifications?report_id=eq.{home}&select=id', token=otok)
        check("official cannot read the citizen's notifications", s == 200 and j == [], f'HTTP {s}')
        s, j = call('GET', f'/rest/v1/notifications?report_id=eq.{home}&select=id,read', token=ctok)
        check('citizen reads their own 5 notifications', s == 200 and len(j) == 5, f'HTTP {s}, rows={len(j) if isinstance(j, list) else j}')
        test_ok = all(ok for _, ok, _ in results)
    except BaseException as exc:
        ledger.error('run', exc); print('run failed:', type(exc).__name__, str(exc)[:200])
    finally:
        fixture_ok = False
        try:
            if created:
                def pending():
                    ids = ','.join(f"'{r}'" for r in created)
                    return int(sql(f"select count(*) c from private.push_outbox o join public.notifications n on n.id=o.notification_id where n.report_id in ({ids}) and o.delivered_at is null")[0]['c'])
                end = time.monotonic() + OUTBOX_WAIT
                while pending() and time.monotonic() < end: time.sleep(OUTBOX_POLL)
                if pending():
                    ledger.update(fixture_cleanup='DEFERRED-outbox-not-delivered')
                else:
                    ids = ','.join(f"'{r}'" for r in created)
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
