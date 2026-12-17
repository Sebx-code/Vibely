alter table public.messages drop constraint messages_type_check;
alter table public.messages add column audio_duration_millis int;
alter table public.messages add constraint messages_type_check check(
  (message_type in ('TEXT','IMAGE') and audio_duration_millis is null) or
  (message_type='AUDIO' and audio_duration_millis is not null and audio_duration_millis between 250 and 60000)
);
alter table private.message_attachments drop constraint message_attachments_size_check;
alter table private.message_attachments add constraint message_attachments_size_check
  check(octet_length(payload) between 1 and 1920044);
