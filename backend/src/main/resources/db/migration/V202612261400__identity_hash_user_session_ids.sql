-- Mã phiên trong user_sessions chính là mã mở được phiên: chỉ giữ SHA-256 (ENG-509, Đ-72).
-- Chưa có bản production nào nên đổi trong một bước.
update identity.user_sessions
set session_primary_id = encode(sha256(convert_to(session_primary_id, 'UTF8')), 'hex');

alter table identity.user_sessions rename column session_primary_id to session_hash;
