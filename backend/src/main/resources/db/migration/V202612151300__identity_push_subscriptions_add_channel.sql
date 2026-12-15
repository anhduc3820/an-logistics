-- PLT-03, P23-T03: đăng ký đẩy có thêm kênh APNs cho vỏ iOS (Đ-55). Cộng thêm, không đổi cột đang dùng.
alter table identity.push_subscriptions
  add column channel text not null default 'WEB_PUSH' check (channel in ('WEB_PUSH', 'APNS')),
  add column apns_token text;

alter table identity.push_subscriptions
  alter column endpoint drop not null,
  alter column p256dh drop not null,
  alter column auth drop not null;

alter table identity.push_subscriptions
  add constraint ck_push_subscriptions_channel_fields check (
    (channel = 'WEB_PUSH' and endpoint is not null and p256dh is not null and auth is not null and apns_token is null)
    or (channel = 'APNS' and apns_token is not null and endpoint is null and p256dh is null and auth is null));

create unique index ux_push_subscriptions_apns_token on identity.push_subscriptions (apns_token)
  where apns_token is not null;
