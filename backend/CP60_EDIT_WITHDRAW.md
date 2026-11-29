# CP-60 Edit and withdraw a submitted report

Owner request (November 29, 2026): a citizen could not fix a typo or take back a report once it was submitted. This reverses the earlier "no citizen overwrite/delete" rule (APPROVED_DECISIONS #7) in a narrow way, approved by the owner ("proceed with your recommendation").

## Rule
- **Owner only**, and only while the report is **untouched**: status Pending, 0 votes, official priority still Low. After an official acts or the first vote arrives it locks (so officials and voters never work on a moving target).
- **Edit**: category, description, location, barangay, city. Photo and coordinates are kept. Same validation as submit (database CHECKs).
- **Withdraw** = soft delete: `reports.withdrawn_at` is set; the row stays for audit but the RLS read policy hides it from every API read (feed, map, details, counts, photo read). Votes, status changes and original attach/read refuse a withdrawn report. Withdrawing twice is a no-op.
- **Officials** are unchanged: status and priority only. They never edit or delete citizen content; spam goes through Reject.
- Unsent offline reports keep the existing local edit/delete path.

## Files
- `supabase/migrations/202611290014_edit_withdraw_report.sql` (column, policy, `private.report_is_untouched`, `edit_report`, `withdraw_report`, filters added to `vote_report`, `attach_original`, `can_read_original`, `update_report_status`).
- App: Report Details "Your report" card (Edit report / Withdraw report with confirmation), `Report.canBeChangedBy`, repository/ViewModel calls, `ReportQueue.forgetWithdrawn` (drops the local synced row and any pending original so the worker never attaches to a closed report).

## Evidence
- Backend: 6 new SQL tests (`edit-withdraw.test.mjs`: owner edit, validation, non-owner/official refused, vote lock, status and priority-only lock, withdrawn hidden for everyone and closed to every action, anon refused); migration inventory and final catalog snapshot updated.
- Unit: 4 new (`OwnerEditRuleTest`). Emulator UI: 4 new (`OwnerEditUiTest`): locked report shows no card, edit sends corrected fields and keeps coordinates, short description rejected locally, withdraw needs confirmation.
- Hosted dry run (COMMIT replaced by ROLLBACK) ran clean and persisted nothing.

## Hosted apply (owner step, pending)
An automatic safety check blocks Claude from writing to production, so the owner applies it:
`npx supabase db query --remote --yes -f supabase/migrations/202611290014_edit_withdraw_report.sql` then `python backend/scripts/catalog_drift.py` (expect 0 differences).
**Do not share the new APK before that**: the buttons call functions that do not exist on the hosted project yet.

## Rollback
```sql
begin;
create or replace function public.can_read_original(p_name text) returns boolean language sql stable security definer set search_path='' as $$
  select exists(select 1 from public.reports r join private.officials o on o.city=r.city and (o.barangay is null or o.barangay=r.barangay)
    where o.user_id=auth.uid() and r.original_path=p_name); $$;
drop function public.edit_report(uuid,text,text,text,text,text,double precision,double precision);
drop function public.withdraw_report(uuid);
drop policy reports_community on public.reports;
create policy reports_community on public.reports for select to authenticated using (true);
-- then restore vote_report (001), attach_original (004) and update_report_status (013) without the withdrawn_at filter,
-- drop function private.report_is_untouched(public.reports), and only then: alter table public.reports drop column withdrawn_at;
commit;
```

## Not covered / notes
- Not run on the phone. Not run against the hosted project (blocked until the owner applies the migration).
- An original already uploaded for a report that is later withdrawn stays in private Storage as an orphan until the abandoned-upload cleanup job exists.
