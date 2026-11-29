begin;
-- CP-61 (owner decision, November 30, 2026): an official account is limited to its own place. It can already only CHANGE reports
-- in its (city, barangay); it must now also only SEE them. Residents are unchanged: they still see every community report.
-- An official with a NULL barangay is a city-wide official and sees every barangay of that city.
-- The barangay is typed by hand, so the match ignores case and surrounding spaces everywhere (the app already did).

-- True for every signed-in non-official; for an official, true only inside their own scope. The lookup of the private
-- officials table stays inside this narrow read-only helper, because a policy cannot read a private table directly.
create function public.report_in_my_scope(p_city text,p_barangay text) returns boolean
language sql stable security definer set search_path='' as $$
  select not exists(select 1 from private.officials o where o.user_id=(select auth.uid()))
      or exists(select 1 from private.officials o where o.user_id=(select auth.uid()) and o.city=p_city
                and (o.barangay is null or lower(btrim(o.barangay))=lower(btrim(p_barangay))));
$$;
create function public.report_id_in_my_scope(p_report_id uuid) returns boolean
language sql stable security definer set search_path='' as $$
  select not exists(select 1 from private.officials o where o.user_id=(select auth.uid()))
      or exists(select 1 from public.reports r join private.officials o
                  on o.city=r.city and (o.barangay is null or lower(btrim(o.barangay))=lower(btrim(r.barangay)))
                where r.id=p_report_id and o.user_id=(select auth.uid()));
$$;
revoke all on function public.report_in_my_scope(text,text),public.report_id_in_my_scope(uuid) from public,anon;
grant execute on function public.report_in_my_scope(text,text),public.report_id_in_my_scope(uuid) to authenticated;

drop policy reports_community on public.reports;
create policy reports_community on public.reports for select to authenticated
  using (withdrawn_at is null and public.report_in_my_scope(city,barangay));
drop policy history_community on public.report_history;
create policy history_community on public.report_history for select to authenticated
  using (public.report_id_in_my_scope(report_id));

-- Status changes: same rules and history as before; only the barangay comparison ignores case.
create or replace function public.update_report_status(p_report_id uuid,p_status text,p_priority text default null)
returns public.reports language plpgsql security definer set search_path = '' as $$
declare r public.reports; scope private.officials; notice uuid; status_changed boolean;
begin
  if auth.uid() is null then raise exception 'Sign in first' using errcode='28000'; end if;
  select * into scope from private.officials where user_id=auth.uid();
  if not found then raise exception 'Only an assigned official can update reports' using errcode='42501'; end if;
  select * into r from public.reports where id=p_report_id and withdrawn_at is null for update;
  if not found then raise exception 'Report not found' using errcode='P0002'; end if;
  if r.city <> scope.city or (scope.barangay is not null and lower(btrim(r.barangay)) <> lower(btrim(scope.barangay)))
    then raise exception 'This report belongs to another barangay' using errcode='42501'; end if;
  if p_status is null or p_status not in ('Pending','Under Review','In Progress','Resolved','Rejected')
    or (p_priority is not null and p_priority not in ('Low','Medium','High'))
    then raise exception 'Invalid status or priority' using errcode='22023'; end if;
  if r.status=p_status and (p_priority is null or r.official_priority=p_priority) then return r; end if;
  status_changed := r.status<>p_status;
  if status_changed and not (
    (r.status='Pending' and p_status in ('Under Review','Rejected')) or
    (r.status='Under Review' and p_status in ('In Progress','Resolved','Rejected')) or
    (r.status='In Progress' and p_status in ('Under Review','Resolved')) or
    (r.status in ('Resolved','Rejected') and p_status='Under Review'))
    then raise exception 'Illegal status transition' using errcode='22023'; end if;
  if status_changed then
    insert into public.report_history(report_id,previous_status,status,changed_by) values(r.id,r.status,p_status,auth.uid());
  end if;
  update public.reports set status=p_status,official_priority=coalesce(p_priority,official_priority),
    priority=case when coalesce(p_priority,official_priority)='High' or vote_count>=10 then 'High'
      when coalesce(p_priority,official_priority)='Medium' or vote_count>=3 then 'Medium' else 'Low' end,
    updated_at=now() where id=r.id returning * into r;
  if status_changed and r.owner_id is not null then
    insert into public.notifications(user_id,report_id,message)
      values(r.owner_id,r.id,'Your ' || r.category || ' report is ' || lower(r.status) || '.') returning id into notice;
    insert into private.push_outbox(notification_id) values(notice);
  end if;
  return r;
end $$;

create or replace function public.can_read_original(p_name text) returns boolean
language sql stable security definer set search_path='' as $$
  select exists(select 1 from public.reports r join private.officials o
      on o.city=r.city and (o.barangay is null or lower(btrim(o.barangay))=lower(btrim(r.barangay)))
    where o.user_id=auth.uid() and r.original_path=p_name and r.withdrawn_at is null);
$$;

create or replace function public.pending_push_reports() returns setof uuid
language sql stable security definer set search_path='' as $$
  select distinct n.report_id from private.push_outbox q
  join public.notifications n on n.id=q.notification_id
  join public.reports r on r.id=n.report_id
  join private.officials o on o.city=r.city and (o.barangay is null or lower(btrim(o.barangay))=lower(btrim(r.barangay))) and o.user_id=auth.uid()
  where q.delivered_at is null limit 20;
$$;
commit;
