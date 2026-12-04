-- Danh mục quy tắc hạng GPLX toàn hệ thống (Đ-13, Đ-14, BR-08): dùng upsert ghi đè vì do hệ thống sở hữu.
-- TODO-pháp-lý: trước khi phát hành chính thức, đối chiếu nguyên văn Điều 57 và Điều 89 Luật 36/2024/QH15
-- và các văn bản sửa đổi có hiệu lực từ 01/07/2026.

insert into fleet.license_class_rules (
  license_class, scheme, vehicle_kind, weight_basis,
  min_weight_kg, max_weight_kg, max_trailer_gross_kg, allows_semi_trailer,
  legal_ref, effective_from, effective_to
) values
  -- Luật 36/2024/QH15 (cấp từ 01/01/2025): phân hạng theo khối lượng toàn bộ theo thiết kế (GROSS)
  ('B',   'LAW_2024', 'TRUCK',   'GROSS', null, 3500,   null,   false, 'Luật 36/2024/QH15, Điều 57', date '2025-01-01', null),
  ('C1',  'LAW_2024', 'TRUCK',   'GROSS', null, 7500,   null,   false, 'Luật 36/2024/QH15, Điều 57', date '2025-01-01', null),
  ('C',   'LAW_2024', 'TRUCK',   'GROSS', null, null,   null,   false, 'Luật 36/2024/QH15, Điều 57', date '2025-01-01', null),
  ('BE',  'LAW_2024', 'TRUCK',   'GROSS', null, 3500,   3500,   false, 'Luật 36/2024/QH15, Điều 57', date '2025-01-01', null),
  ('C1E', 'LAW_2024', 'TRUCK',   'GROSS', null, 7500,   100000, false, 'Luật 36/2024/QH15, Điều 57', date '2025-01-01', null),
  ('CE',  'LAW_2024', 'TRUCK',   'GROSS', null, null,   100000, true,  'Luật 36/2024/QH15, Điều 57', date '2025-01-01', null),
  ('CE',  'LAW_2024', 'TRACTOR', 'GROSS', null, null,   100000, true,  'Luật 36/2024/QH15, Điều 57', date '2025-01-01', null),

  -- GPLX cấp trước 01/01/2025 (Điều 89 Luật 36/2024/QH15): phân hạng theo trọng tải thiết kế (PAYLOAD)
  ('B2',  'LEGACY_2017', 'TRUCK',   'PAYLOAD', null, 3500, null,   false, 'Luật 36/2024/QH15, Điều 89 (Thông tư 12/2017/TT-BGTVT)', date '2017-01-01', null),
  ('C',   'LEGACY_2017', 'TRUCK',   'PAYLOAD', null, null, null,   false, 'Luật 36/2024/QH15, Điều 89 (Thông tư 12/2017/TT-BGTVT)', date '2017-01-01', null),
  ('FB2', 'LEGACY_2017', 'TRUCK',   'PAYLOAD', null, 3500, 100000, false, 'Luật 36/2024/QH15, Điều 89 (Thông tư 12/2017/TT-BGTVT)', date '2017-01-01', null),
  ('FC',  'LEGACY_2017', 'TRUCK',   'PAYLOAD', null, null, 100000, true,  'Luật 36/2024/QH15, Điều 89 (Thông tư 12/2017/TT-BGTVT)', date '2017-01-01', null),
  ('FC',  'LEGACY_2017', 'TRACTOR', 'PAYLOAD', null, null, 100000, true,  'Luật 36/2024/QH15, Điều 89 (Thông tư 12/2017/TT-BGTVT)', date '2017-01-01', null)
on conflict (license_class, scheme, vehicle_kind, effective_from) do update set
  weight_basis = excluded.weight_basis,
  min_weight_kg = excluded.min_weight_kg,
  max_weight_kg = excluded.max_weight_kg,
  max_trailer_gross_kg = excluded.max_trailer_gross_kg,
  allows_semi_trailer = excluded.allows_semi_trailer,
  legal_ref = excluded.legal_ref,
  effective_to = excluded.effective_to;
