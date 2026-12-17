alter table public.messages add column message_type text not null default 'TEXT'
  constraint messages_type_check check(message_type in ('TEXT','IMAGE'));

-- Attachment bytes are excluded from PostgREST and the Realtime publication.
-- They are written with their message and are removed with it on account deletion or disconnection.
create table private.message_attachments (
  message_id uuid primary key references public.messages(id) on delete cascade,
  payload bytea not null constraint message_attachments_size_check check(octet_length(payload) between 1 and 950000)
);
revoke all on private.message_attachments from public, anon, authenticated, service_role;
grant select,insert on private.message_attachments to vibely_api;
