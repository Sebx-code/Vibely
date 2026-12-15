create table private.activity_push_devices (
  platform text not null check (platform in ('android','ios')),
  token text not null check (length(token) between 1 and 2048),
  user_id uuid not null references private.profiles on delete cascade,
  renewed_at timestamptz not null default clock_timestamp(),
  checked_at timestamptz not null default statement_timestamp(),
  revision uuid not null default gen_random_uuid(),
  primary key(platform,token)
);

create index activity_push_devices_checked on private.activity_push_devices (checked_at);
create index activity_push_devices_renewed on private.activity_push_devices (renewed_at);
create index activity_push_devices_user on private.activity_push_devices (user_id);
revoke all on private.activity_push_devices from public,anon,authenticated,service_role;
alter table private.activity_push_devices enable row level security;
grant select,insert,update,delete on private.activity_push_devices to vibely_api;
create policy server_activity_push_devices on private.activity_push_devices
  for all to vibely_api using(true) with check(true);
