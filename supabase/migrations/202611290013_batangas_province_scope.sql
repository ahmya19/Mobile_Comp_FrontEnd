begin;
-- CP-57 (owner decision, November 29, 2026): PinPoint serves the whole province of Batangas, not only Alangilan.
-- Every report now carries a city or municipality (the 34 local governments of Batangas province: 4 cities and 30
-- municipalities); the barangay stays free text. Additive and backward compatible: a report from an older app version
-- (no city sent) is stored under Batangas City, exactly where all earlier reports already belong.
--
-- Official authority is now (city, barangay). A NULL barangay means a city-wide official who handles every barangay of
-- that city; a named barangay keeps the previous behaviour, but only inside its own city (barangay names such as
-- "Poblacion" repeat across towns, so the barangay alone is no longer a safe scope).
-- SMS: private.barangays is the approved SMS service-area table. It now also lists the centre of each of the 34 local
-- governments (APPROXIMATE, OpenStreetMap place centres, labelled "Barangay center (SMS location)" on the report).
alter table public.reports add column city text not null default 'Batangas City'
  check (city in ('Batangas City','Lipa City','Tanauan City','Santo Tomas City','Agoncillo','Alitagtag','Balayan','Balete','Bauan','Calaca','Calatagan','Cuenca','Ibaan','Laurel','Lemery','Lian','Lobo','Mabini','Malvar','Mataasnakahoy','Nasugbu','Padre Garcia','Rosario','San Jose','San Juan','San Luis','San Nicolas','San Pascual','Santa Teresita','Taal','Talisay','Taysan','Tingloy','Tuy'));
create index reports_city_recent on public.reports(city, created_at desc, id desc);

alter table private.officials add column city text not null default 'Batangas City'
  check (city in ('Batangas City','Lipa City','Tanauan City','Santo Tomas City','Agoncillo','Alitagtag','Balayan','Balete','Bauan','Calaca','Calatagan','Cuenca','Ibaan','Laurel','Lemery','Lian','Lobo','Mabini','Malvar','Mataasnakahoy','Nasugbu','Padre Garcia','Rosario','San Jose','San Juan','San Luis','San Nicolas','San Pascual','Santa Teresita','Taal','Talisay','Taysan','Tingloy','Tuy'));
alter table private.officials alter column barangay drop not null;

alter table private.barangays add column city text not null default 'Batangas City'
  check (city in ('Batangas City','Lipa City','Tanauan City','Santo Tomas City','Agoncillo','Alitagtag','Balayan','Balete','Bauan','Calaca','Calatagan','Cuenca','Ibaan','Laurel','Lemery','Lian','Lobo','Mabini','Malvar','Mataasnakahoy','Nasugbu','Padre Garcia','Rosario','San Jose','San Juan','San Luis','San Nicolas','San Pascual','Santa Teresita','Taal','Talisay','Taysan','Tingloy','Tuy'));
insert into private.barangays(name,city,latitude,longitude) values
  ('Batangas City','Batangas City',13.7553,121.0591),
  ('Lipa City','Lipa City',13.9414,121.1643),
  ('Tanauan City','Tanauan City',14.0852,121.1528),
  ('Santo Tomas City','Santo Tomas City',14.1078,121.1453),
  ('Agoncillo','Agoncillo',13.9345,120.9286),
  ('Alitagtag','Alitagtag',13.8649,121.006),
  ('Balayan','Balayan',13.9382,120.7295),
  ('Balete','Balete',14.018,121.0947),
  ('Bauan','Bauan',13.7899,121.0078),
  ('Calaca','Calaca',13.9338,120.814),
  ('Calatagan','Calatagan',13.833,120.6326),
  ('Cuenca','Cuenca',13.9007,121.0501),
  ('Ibaan','Ibaan',13.8185,121.1332),
  ('Laurel','Laurel',14.0505,120.9333),
  ('Lemery','Lemery',13.8834,120.9138),
  ('Lian','Lian',14.037,120.6527),
  ('Lobo','Lobo',13.6475,121.2102),
  ('Mabini','Mabini',13.7481,120.9408),
  ('Malvar','Malvar',14.0473,121.1576),
  ('Mataasnakahoy','Mataasnakahoy',13.958,121.1139),
  ('Nasugbu','Nasugbu',14.0733,120.6327),
  ('Padre Garcia','Padre Garcia',13.8799,121.2139),
  ('Rosario','Rosario',13.8454,121.2064),
  ('San Jose','San Jose',13.8786,121.1041),
  ('San Juan','San Juan',13.826,121.3964),
  ('San Luis','San Luis',13.8549,120.9162),
  ('San Nicolas','San Nicolas',13.9299,120.9521),
  ('San Pascual','San Pascual',13.7879,121.0211),
  ('Santa Teresita','Santa Teresita',13.8695,120.9765),
  ('Taal','Taal',13.8801,120.9239),
  ('Talisay','Talisay',14.0937,121.0206),
  ('Taysan','Taysan',13.7977,121.189),
  ('Tingloy','Tingloy',13.6608,120.8713),
  ('Tuy','Tuy',14.0195,120.7305)
  on conflict(name) do update set city=excluded.city,latitude=excluded.latitude,longitude=excluded.longitude;

-- The old 8-argument function is dropped so a call that omits p_city cannot be ambiguous between two overloads.
drop function public.submit_report(uuid,text,text,text,text,double precision,double precision,text);
create function public.submit_report(p_id uuid,p_category text,p_description text,p_location text,p_barangay text,
  p_latitude double precision default null,p_longitude double precision default null,p_photo_path text default null,
  p_city text default 'Batangas City')
returns public.reports language plpgsql security definer set search_path = '' as $$
declare existing public.reports; result public.reports; v_city text := coalesce(nullif(btrim(p_city),''),'Batangas City');
begin
  if auth.uid() is null then raise exception 'Sign in first' using errcode='28000'; end if;
  if p_photo_path is not null and p_photo_path <> auth.uid()::text || '/' || p_id::text || '/photo.jpg'
    then raise exception 'Invalid photo owner or report path' using errcode='22023'; end if;
  perform pg_advisory_xact_lock(hashtextextended(p_id::text,0));
  select * into existing from public.reports where id=p_id;
  if found then
    if existing.owner_id is distinct from auth.uid() then raise exception 'Report belongs to another account' using errcode='42501'; end if;
    if (existing.category,existing.description,existing.location,existing.barangay,existing.city,existing.latitude,existing.longitude,existing.photo_path)
      is distinct from (p_category,btrim(p_description),btrim(p_location),btrim(p_barangay),v_city,p_latitude,p_longitude,p_photo_path)
      then raise exception 'This report ID already has different content' using errcode='23505'; end if;
    return existing;
  end if;
  if p_photo_path is not null and not exists(select 1 from storage.objects where bucket_id='report-images' and name=p_photo_path)
    then raise exception 'Upload the photo before submitting the report' using errcode='22023'; end if;
  insert into public.reports(id,owner_id,category,description,location,barangay,city,latitude,longitude,photo_path)
    values(p_id,auth.uid(),p_category,btrim(p_description),btrim(p_location),btrim(p_barangay),v_city,p_latitude,p_longitude,p_photo_path)
    returning * into result;
  return result;
end $$;
revoke all on function public.submit_report(uuid,text,text,text,text,double precision,double precision,text,text) from public,anon;
grant execute on function public.submit_report(uuid,text,text,text,text,double precision,double precision,text,text) to authenticated;

-- Same signature as before; it now also reports the official's city.
create or replace function public.my_profile() returns jsonb
language sql stable security definer set search_path = '' as $$
  select jsonb_build_object('id',u.id,'display_name',coalesce(p.display_name,u.raw_user_meta_data->>'display_name','Citizen'),
    'official',o.user_id is not null,'barangay',o.barangay,'city',o.city,
    'contact_number',p.contact_number,'home_location',p.home_location)
  from auth.users u left join public.profiles p on p.id=u.id
  left join private.officials o on o.user_id=u.id where u.id=auth.uid();
$$;

-- Authority is (city, barangay); a NULL official barangay covers the whole city. Statuses, transitions, notifications and
-- the priority-only policy (BG-005) are unchanged from migration 010.
create or replace function public.update_report_status(p_report_id uuid,p_status text,p_priority text default null)
returns public.reports language plpgsql security definer set search_path = '' as $$
declare r public.reports; scope private.officials; notice uuid; status_changed boolean;
begin
  if auth.uid() is null then raise exception 'Sign in first' using errcode='28000'; end if;
  select * into scope from private.officials where user_id=auth.uid();
  if not found then raise exception 'Only an assigned official can update reports' using errcode='42501'; end if;
  select * into r from public.reports where id=p_report_id for update;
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

create or replace function public.can_read_original(p_name text) returns boolean
language sql stable security definer set search_path='' as $$
  select exists(select 1 from public.reports r join private.officials o
      on o.city=r.city and (o.barangay is null or o.barangay=r.barangay)
    where o.user_id=auth.uid() and r.original_path=p_name);
$$;

create or replace function public.pending_push_reports() returns setof uuid
language sql stable security definer set search_path='' as $$
  select distinct n.report_id from private.push_outbox q
  join public.notifications n on n.id=q.notification_id
  join public.reports r on r.id=n.report_id
  join private.officials o on o.city=r.city and (o.barangay is null or o.barangay=r.barangay) and o.user_id=auth.uid()
  where q.delivered_at is null limit 20;
$$;

-- SMS: the report takes the area's city as well as its name and centre point.
create or replace function public.ingest_sms_report(p_gateway_id text,p_message_id text,p_payload_hash text,p_category text,
  p_description text,p_barangay text) returns uuid language plpgsql security definer set search_path='' as $$
declare receipt private.sms_receipts; area private.barangays; report_id uuid;
begin
  if p_gateway_id is null or p_gateway_id !~ '^[A-Za-z0-9_-]{1,64}$' or
    p_message_id is null or char_length(p_message_id) not between 1 and 128 or
    p_payload_hash is null or p_payload_hash !~ '^[0-9a-f]{64}$'
    then raise exception 'Invalid SMS envelope' using errcode='22023'; end if;
  perform pg_advisory_xact_lock(hashtextextended(p_gateway_id || ':' || p_message_id,0));
  select * into receipt from private.sms_receipts where gateway_id=p_gateway_id and message_id=p_message_id;
  if found then
    if receipt.payload_hash<>p_payload_hash then raise exception 'Message ID already has different content' using errcode='23505'; end if;
    return receipt.report_id;
  end if;
  select * into area from private.barangays where lower(name)=lower(btrim(p_barangay));
  if not found then raise exception 'Configure an approved barangay centroid before accepting SMS' using errcode='22023'; end if;
  insert into public.reports(id,owner_id,category,description,location,barangay,city,latitude,longitude,source)
    values(gen_random_uuid(),null,p_category,btrim(p_description),'Barangay center (SMS location)',area.name,area.city,area.latitude,area.longitude,'sms')
    returning id into report_id;
  insert into private.sms_receipts(gateway_id,message_id,payload_hash,report_id) values(p_gateway_id,p_message_id,p_payload_hash,report_id);
  return report_id;
end $$;
commit;
