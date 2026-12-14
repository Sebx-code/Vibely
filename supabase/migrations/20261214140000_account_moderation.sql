-- An age reviewer does not automatically receive account enforcement powers.
alter table private.reviewers add column can_moderate boolean not null default false;
alter table private.audit_logs add column report_id uuid;
create table private.account_sanctions (
  id uuid primary key default gen_random_uuid(),
  user_id uuid unique not null references private.profiles on delete cascade,
  report_id uuid not null,
  imposed_at timestamptz not null default now(),
  expires_at timestamptz check (expires_at > imposed_at)
);
alter table private.account_sanctions enable row level security;
revoke all on private.account_sanctions from public, anon, authenticated, service_role;
grant select,insert,delete on private.account_sanctions to vibely_api;
create policy manage_sanctions on private.account_sanctions for all to vibely_api using(true) with check(true);

-- Overlay the effective state. Expiry or revocation always rechecks actual age and proof.
create or replace function private.age_state(who uuid) returns text
language sql stable set search_path='' as $$
 select case
   when not exists (select 1 from private.profiles where id=who and private.age_eligible(birth_date))
     then 'OUT_OF_RANGE'
   when exists (select 1 from private.account_sanctions where user_id=who
                and (expires_at is null or expires_at>now())) then 'SUSPENDED'
   else coalesce((select case
      when status='SUSPENDED' then 'SUSPENDED'
      when kind<>'AGE' then 'UNVERIFIED'
      when status='VERIFIED' and expires_at<=now() then 'EXPIRED'
      else status end
     from private.verifications where user_id=who order by submitted_at desc,id desc limit 1),'UNVERIFIED')
   end
$$;
