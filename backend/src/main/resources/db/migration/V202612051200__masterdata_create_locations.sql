-- Địa điểm thường dùng với PostGIS geography(Point,4326) và chỉ mục GiST theo Đ-14 (MDM-06).

create table masterdata.locations (
  id uuid primary key default uuidv7(),
  company_id uuid not null,
  created_at timestamptz not null default now(), created_by uuid,
  updated_at timestamptz not null default now(), updated_by uuid,
  version bigint not null default 0,
  party_id uuid references masterdata.parties (id),
  name text not null,
  address_text text not null,
  geo geography(Point, 4326) not null,
  geofence_radius_m int check (geofence_radius_m between 20 and 2000),
  receiving_hours jsonb,
  contact_name text,
  contact_phone text,
  access_note text,
  geocode_provider text,
  geocoded_at timestamptz,
  archived_at timestamptz
);
create index ix_locations_geo on masterdata.locations using gist (geo);
create index ix_locations_company_party on masterdata.locations (company_id, party_id);
create index ix_locations_name_trgm on masterdata.locations using gin (name gin_trgm_ops);
