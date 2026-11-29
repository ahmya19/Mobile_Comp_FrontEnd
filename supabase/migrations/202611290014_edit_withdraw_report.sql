-- CP-60: an owner may correct or withdraw a submitted report while it is untouched (Pending, no votes, no official priority).
-- Withdrawing is a soft delete: the row is kept for audit but hidden from every API read (RLS) and closed to votes, status
-- changes and original uploads. Officials never edit or delete citizen content. Direct table writes stay revoked.
begin;

alter table public.reports add column withdrawn_at timestamptz;

drop policy reports_community on public.reports;
create policy reports_community on public.reports for select to authenticated using (withdrawn_at is null);

-- Shared rule: untouched means nobody (official or community) has acted on it.
create function private.report_is_untouched(r public.reports) returns boolean
language sql immutable set search_path = '' as $$
  select r.status = 'Pending' and r.vote_count = 0 and r.official_priority = 'Low' and r.withdrawn_at is null;
$$;
revoke all on function private.report_is_untouched(public.reports) from public, anon, authenticated;

create function public.edit_report(p_id uuid,p_category text,p_description text,p_location text,p_barangay text,p_city text,
  p_latitude double precision default null,p_longitude double precision default null)
returns public.reports language plpgsql security definer set search_path = '' as $$
declare r public.reports; v_city text := coalesce(nullif(btrim(p_city),''),'Batangas City');
begin
  if auth.uid() is null then raise exception 'Sign in first' using errcode='28000'; end if;
  select * into r from public.reports where id=p_id for update;
  if not found or r.withdrawn_at is not null then raise exception 'Report not found' using errcode='P0002'; end if;
  if r.owner_id is distinct from auth.uid() then raise exception 'Only the owner can edit this report' using errcode='42501'; end if;
  if not private.report_is_untouched(r) then
    raise exception 'This report can no longer be changed because it has been reviewed or voted on' using errcode='55000'; end if;
  update public.reports set category=p_category,description=btrim(p_description),location=btrim(p_location),
    barangay=btrim(p_barangay),city=v_city,latitude=p_latitude,longitude=p_longitude,updated_at=now()
    where id=r.id returning * into r;
  return r;
end $$;

create function public.withdraw_report(p_id uuid) returns void
language plpgsql security definer set search_path = '' as $$
declare r public.reports;
begin
  if auth.uid() is null then raise exception 'Sign in first' using errcode='28000'; end if;
  select * into r from public.reports where id=p_id for update;
  if not found then raise exception 'Report not found' using errcode='P0002'; end if;
  if r.owner_id is distinct from auth.uid() then raise exception 'Only the owner can withdraw this report' using errcode='42501'; end if;
  if r.withdrawn_at is not null then return; end if;
  if not private.report_is_untouched(r) then
    raise exception 'This report can no longer be withdrawn because it has been reviewed or voted on' using errcode='55000'; end if;
  update public.reports set withdrawn_at=now(),updated_at=now() where id=r.id;
end $$;

revoke all on function public.edit_report(uuid,text,text,text,text,text,double precision,double precision),
  public.withdraw_report(uuid) from public, anon;
grant execute on function public.edit_report(uuid,text,text,text,text,text,double precision,double precision),
  public.withdraw_report(uuid) to authenticated;

-- A withdrawn report is closed to every other action. Bodies are unchanged except for the added filter.
create or replace function public.vote_report(p_report_id uuid,p_voted boolean) returns public.reports
language plpgsql security definer set search_path = '' as $$
declare r public.reports; total integer;
begin
  if auth.uid() is null then raise exception 'Sign in first' using errcode='28000'; end if;
  if p_voted is null then raise exception 'Choose vote or remove vote' using errcode='22023'; end if;
  select * into r from public.reports where id=p_report_id and withdrawn_at is null for update;
  if not found then raise exception 'Report not found' using errcode='P0002'; end if;
  if r.status in ('Resolved','Rejected') then raise exception 'Voting is closed for this report' using errcode='22023'; end if;
  if p_voted then insert into public.report_votes(report_id,user_id) values(r.id,auth.uid()) on conflict do nothing;
  else delete from public.report_votes where report_id=r.id and user_id=auth.uid(); end if;
  select count(*) into total from public.report_votes where report_id=r.id;
  update public.reports set vote_count=total,priority=case when total>=10 or official_priority='High' then 'High'
    when total>=3 or official_priority='Medium' then 'Medium' else 'Low' end,
    updated_at=now() where id=r.id returning * into r;
  return r;
end $$;

create or replace function public.attach_original(p_report_id uuid) returns void
language plpgsql security definer set search_path='' as $$
declare path text;
begin
  if auth.uid() is null then raise exception 'Sign in first' using errcode='28000'; end if;
  path=auth.uid()::text || '/' || p_report_id::text || '/original';
  perform 1 from public.reports where id=p_report_id and owner_id=auth.uid() and withdrawn_at is null for update;
  if not found then raise exception 'Report owner required' using errcode='42501'; end if;
  if not exists(select 1 from storage.objects where bucket_id='report-originals' and name=path)
    then raise exception 'Upload the original first' using errcode='22023'; end if;
  update public.reports set original_path=path,updated_at=now() where id=p_report_id;
end $$;

create or replace function public.can_read_original(p_name text) returns boolean
language sql stable security definer set search_path='' as $$
  select exists(select 1 from public.reports r join private.officials o
      on o.city=r.city and (o.barangay is null or o.barangay=r.barangay)
    where o.user_id=auth.uid() and r.original_path=p_name and r.withdrawn_at is null);
$$;

create or replace function public.update_report_status(p_report_id uuid,p_status text,p_priority text default null)
returns public.reports language plpgsql security definer set search_path = '' as $$
declare r public.reports; scope private.officials; notice uuid; status_changed boolean;
begin
  if auth.uid() is null then raise exception 'Sign in first' using errcode='28000'; end if;
  select * into scope from private.officials where user_id=auth.uid();
  if not found then raise exception 'Only an assigned official can update reports' using errcode='42501'; end if;
  select * into r from public.reports where id=p_report_id and withdrawn_at is null for update;
  if not found then raise exception 'Report not found' using errcode='P0002'; end if;
  if r.city <> scope.city or (scope.barangay is not null and r.barangay <> scope.barangay)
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

commit;
