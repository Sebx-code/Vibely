-- Only for an empty, ephemeral PostgreSQL cluster. Mimic Supabase interfaces, never real users.
create role anon;
create role authenticated;
create role service_role;
create schema auth;
create table auth.users(
 id uuid primary key,
 email text,
 created_at timestamptz default now(),
 email_confirmed_at timestamptz
);
create function auth.uid() returns uuid language sql stable as $$
 select nullif(current_setting('request.jwt.claim.sub',true),'')::uuid
$$;
create schema storage;
create table storage.buckets(id text primary key,name text,public boolean,file_size_limit bigint,allowed_mime_types text[]);
create publication supabase_realtime;
