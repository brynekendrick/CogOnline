-- Run this in Supabase > SQL Editor
-- ===========================================================================
-- CogOnline schema. Safe to re-run: every statement is idempotent and no
-- existing table, column or row is ever dropped (only stale indexes are
-- dropped and recreated, which never touches table data).
-- ===========================================================================

-- ---------------------------------------------------------------------------
-- Repair helper. Renaming a table does NOT rename its indexes, so a leftover
-- table from the previous ("ServiLine") design can leave an index carrying one of
-- our names bound to the wrong table. The "create ... index if not exists"
-- statements below would then silently skip and leave the real table without the
-- index (the certificate seed then fails on "no unique constraint matching the
-- ON CONFLICT"). Dropping any stale copy first guarantees the indexes below are
-- always created correctly; dropping an index never deletes table rows.
-- ---------------------------------------------------------------------------
drop index if exists public.users_username_uq;
drop index if exists public.users_email_uq;
drop index if exists public.users_phone_uq;
drop index if exists public.idx_prt_user_id;
drop index if exists public.idx_prt_expires_at;
drop index if exists public.document_types_code_uq;
drop index if exists public.requests_reference_uq;
drop index if exists public.idx_requests_user;
drop index if exists public.idx_requests_type;
drop index if exists public.idx_requests_status;
drop index if exists public.idx_requests_created;
drop index if exists public.requests_open_dup_uq;
drop index if exists public.idx_rsh_request;
drop index if exists public.idx_revoked_expires;

-- ---------------------------------------------------------------------------
-- Increment 1 + 2: users and password reset tokens
-- ---------------------------------------------------------------------------
create table if not exists public.users (
    id            bigserial primary key,
    first_name    varchar(100) not null,
    middle_name   varchar(100),
    last_name     varchar(100) not null,
    username      varchar(50)  not null,
    email         varchar(255) not null,
    phone         varchar(20)  not null,
    dob           date         not null,
    civil_status  varchar(20)  not null default 'Single',
    street        varchar(255) not null,
    purok         varchar(100) not null,
    barangay      varchar(100) not null,
    city          varchar(100) not null,
    province      varchar(100) not null,
    postal_code   varchar(20)  not null,
    password_hash varchar(100) not null,
    role          varchar(20)  not null default 'RESIDENT',  -- RESIDENT | ADMIN
    active        boolean      not null default false,       -- false = pending verification
    created_at    timestamptz  not null default now(),
    updated_at    timestamptz  not null default now()
);

-- Safe migrations for existing databases.
-- Repair an older/incompatible users table (e.g. from the earlier "ServiLine"
-- schema). Columns are added as nullable so the statement still succeeds when the
-- table already contains rows; a freshly created table keeps the NOT NULL rules
-- from the create-table statement above. Existing rows are never touched.
alter table public.users add column if not exists first_name    varchar(100);
alter table public.users add column if not exists middle_name   varchar(100);
alter table public.users add column if not exists last_name     varchar(100);
alter table public.users add column if not exists username      varchar(50);
alter table public.users add column if not exists email         varchar(255);
alter table public.users add column if not exists phone         varchar(20);
alter table public.users add column if not exists dob           date;
alter table public.users add column if not exists civil_status  varchar(20) default 'Single';
alter table public.users add column if not exists street        varchar(255);
alter table public.users add column if not exists purok         varchar(100);
alter table public.users add column if not exists barangay      varchar(100);
alter table public.users add column if not exists city          varchar(100);
alter table public.users add column if not exists province      varchar(100);
alter table public.users add column if not exists postal_code   varchar(20);
alter table public.users add column if not exists password_hash varchar(100);
alter table public.users add column if not exists role          varchar(20) default 'RESIDENT';
alter table public.users add column if not exists active        boolean default false;
alter table public.users add column if not exists created_at    timestamptz default now();
alter table public.users add column if not exists updated_at    timestamptz default now();

create unique index if not exists users_username_uq on public.users (lower(username));
create unique index if not exists users_email_uq    on public.users (lower(email));
create unique index if not exists users_phone_uq    on public.users (phone);

-- Block Supabase's public REST API from reading this table.
-- The Java backend connects as the postgres role, which bypasses RLS.
alter table public.users enable row level security;

-- Password reset tokens (Increment 2)
create table if not exists public.password_reset_tokens (
    id          bigserial    primary key,
    user_id     bigint       not null references public.users(id) on delete cascade,
    token_hash  varchar(64)  not null unique,
    expires_at  timestamptz  not null,
    used        boolean      not null default false,
    used_at     timestamptz,
    created_at  timestamptz  not null default now()
);

-- Repair an older/incompatible table that may already exist under this name.
alter table public.password_reset_tokens add column if not exists user_id    bigint;
alter table public.password_reset_tokens add column if not exists token_hash varchar(64);
alter table public.password_reset_tokens add column if not exists expires_at timestamptz;
alter table public.password_reset_tokens add column if not exists used       boolean default false;
alter table public.password_reset_tokens add column if not exists used_at    timestamptz;
alter table public.password_reset_tokens add column if not exists created_at timestamptz default now();

create index if not exists idx_prt_user_id    on public.password_reset_tokens (user_id);
create index if not exists idx_prt_expires_at on public.password_reset_tokens (expires_at);

alter table public.password_reset_tokens enable row level security;

-- ---------------------------------------------------------------------------
-- Increment 3: profile photos, certificate requests, workflow and sessions
-- ---------------------------------------------------------------------------

-- Profile photo metadata. The image bytes live in Supabase Storage; PostgreSQL
-- only stores the object path + mime type.
alter table public.users add column if not exists photo_path varchar(255);
alter table public.users add column if not exists photo_mime varchar(60);
alter table public.users add column if not exists photo_updated_at timestamptz;

-- Any JWT issued before this instant is rejected (used by password change/reset).
alter table public.users add column if not exists token_valid_after timestamptz not null default '1970-01-01T00:00:00Z';

-- Certificate catalog (fees are editable by administrators).
create table if not exists public.document_types (
    id           bigserial primary key,
    code         varchar(40)  not null,
    name         varchar(120) not null,
    description  text,
    requirements text,
    fee          numeric(10,2) not null default 0,
    active       boolean      not null default true,
    created_at   timestamptz  not null default now(),
    updated_at   timestamptz  not null default now(),
    constraint document_types_fee_chk check (fee >= 0)
);

-- Repair an older/incompatible document_types table that may already exist
-- (e.g. from the earlier "ServiLine" schema). Existing rows are preserved.
alter table public.document_types add column if not exists code         varchar(40);
alter table public.document_types add column if not exists name         varchar(120);
alter table public.document_types add column if not exists description  text;
alter table public.document_types add column if not exists requirements text;
alter table public.document_types add column if not exists fee          numeric(10,2) not null default 0;
alter table public.document_types add column if not exists active       boolean      not null default true;
alter table public.document_types add column if not exists created_at   timestamptz  not null default now();
alter table public.document_types add column if not exists updated_at   timestamptz  not null default now();

create unique index if not exists document_types_code_uq on public.document_types (code);
alter table public.document_types enable row level security;

-- Human-readable request reference numbers: COG-2026-0001
create sequence if not exists public.request_reference_seq start with 1;

create table if not exists public.requests (
    id                   bigserial primary key,
    reference_no         varchar(30)  not null
                            default ('COG-' || to_char(now(), 'YYYY') || '-' ||
                                     lpad(nextval('public.request_reference_seq')::text, 4, '0')),
    user_id              bigint       not null references public.users(id) on delete restrict,
    document_type_id     bigint       not null references public.document_types(id) on delete restrict,
    purpose              varchar(255) not null,
    status               varchar(30)  not null default 'SUBMITTED',
    payment_status       varchar(20)  not null default 'UNPAID',
    payment_method       varchar(30),
    payment_reference_no varchar(60),
    payment_submitted_at timestamptz,
    payment_confirmed_by bigint references public.users(id) on delete set null,
    payment_confirmed_at timestamptz,
    fee_amount           numeric(10,2) not null default 0,
    admin_remarks        text,
    processed_by         bigint references public.users(id) on delete set null,
    created_at           timestamptz  not null default now(),
    updated_at           timestamptz  not null default now(),
    constraint requests_status_chk check (status in ('SUBMITTED','UNDER_REVIEW','APPROVED','READY_FOR_PICKUP','REJECTED')),
    constraint requests_payment_status_chk check (payment_status in ('NOT_REQUIRED','UNPAID','PAID')),
    constraint requests_fee_chk check (fee_amount >= 0)
);

-- Repair an older/incompatible requests table that may already exist.
alter table public.requests add column if not exists reference_no         varchar(30)
    default ('COG-' || to_char(now(), 'YYYY') || '-' || lpad(nextval('public.request_reference_seq')::text, 4, '0'));
alter table public.requests add column if not exists user_id              bigint;
alter table public.requests add column if not exists document_type_id     bigint;
alter table public.requests add column if not exists purpose             varchar(255);
alter table public.requests add column if not exists status              varchar(30) not null default 'SUBMITTED';
alter table public.requests add column if not exists payment_status      varchar(20) not null default 'UNPAID';
alter table public.requests add column if not exists payment_method      varchar(30);
alter table public.requests add column if not exists payment_reference_no varchar(60);
alter table public.requests add column if not exists payment_submitted_at timestamptz;
alter table public.requests add column if not exists payment_confirmed_by bigint;
alter table public.requests add column if not exists payment_confirmed_at timestamptz;
alter table public.requests add column if not exists fee_amount          numeric(10,2) not null default 0;
alter table public.requests add column if not exists admin_remarks       text;
alter table public.requests add column if not exists processed_by        bigint;
alter table public.requests add column if not exists created_at          timestamptz not null default now();
alter table public.requests add column if not exists updated_at          timestamptz not null default now();

-- External payment provider (PayMongo) checkout tracking: the hosted checkout
-- session id and its last observed status (e.g. active / paid). Additive only.
alter table public.requests add column if not exists paymongo_checkout_id varchar(120);
alter table public.requests add column if not exists paymongo_status      varchar(40);

create unique index if not exists requests_reference_uq on public.requests (reference_no);
create index if not exists idx_requests_user    on public.requests (user_id);
create index if not exists idx_requests_type    on public.requests (document_type_id);
create index if not exists idx_requests_status  on public.requests (status);
create index if not exists idx_requests_created on public.requests (created_at desc);

-- A resident cannot open a second request for the same certificate while one
-- is still in progress (SUBMITTED / UNDER_REVIEW / APPROVED).
create unique index if not exists requests_open_dup_uq
    on public.requests (user_id, document_type_id)
    where status in ('SUBMITTED','UNDER_REVIEW','APPROVED');

alter table public.requests enable row level security;

-- Full status history: who changed what, when, and why.
create table if not exists public.request_status_history (
    id          bigserial primary key,
    request_id  bigint      not null references public.requests(id) on delete cascade,
    from_status varchar(30),
    to_status   varchar(30) not null,
    remarks     text,
    changed_by  bigint references public.users(id) on delete set null,
    changed_at  timestamptz not null default now()
);
alter table public.request_status_history add column if not exists request_id  bigint;
alter table public.request_status_history add column if not exists from_status varchar(30);
alter table public.request_status_history add column if not exists to_status   varchar(30);
alter table public.request_status_history add column if not exists remarks     text;
alter table public.request_status_history add column if not exists changed_by  bigint;
alter table public.request_status_history add column if not exists changed_at  timestamptz not null default now();
create index if not exists idx_rsh_request on public.request_status_history (request_id, changed_at);
alter table public.request_status_history enable row level security;

-- Revoked JWTs (logout invalidates the token before it expires).
create table if not exists public.revoked_tokens (
    jti        varchar(64) primary key,
    user_id    bigint references public.users(id) on delete cascade,
    expires_at timestamptz not null,
    revoked_at timestamptz not null default now()
);
alter table public.revoked_tokens add column if not exists jti        varchar(64);
alter table public.revoked_tokens add column if not exists user_id    bigint;
alter table public.revoked_tokens add column if not exists expires_at timestamptz;
alter table public.revoked_tokens add column if not exists revoked_at timestamptz not null default now();
create index if not exists idx_revoked_expires on public.revoked_tokens (expires_at);
alter table public.revoked_tokens enable row level security;

-- Seed the certificate catalog (fees editable later by an administrator).
insert into public.document_types (code, name, description, requirements, fee) values
    ('BARANGAY_CLEARANCE',   'Barangay Clearance',            'General purpose clearance issued by the barangay.',        'Valid ID, accomplished request form', 50.00),
    ('CERTIFICATE_OF_RESIDENCY', 'Certificate of Residency',   'Proof that the resident lives in the barangay.',           'Valid ID, proof of address',          30.00),
    ('CERTIFICATE_OF_INDIGENCY', 'Certificate of Indigency',   'For medical, educational, or financial assistance.',       'Valid ID, supporting documents',       0.00),
    ('BUSINESS_CLEARANCE',   'Business Clearance',             'Clearance to operate a business inside the barangay.',     'DTI/SEC registration, valid ID',     100.00),
    ('FIRST_TIME_JOB_SEEKER','First-Time Job Seeker Certificate','RA 11261 certificate for first-time job seekers.',       'Valid ID, barangay clearance',         0.00),
    ('GOOD_MORAL',           'Certificate of Good Moral Character', 'Character reference issued to residents.',            'Valid ID, purpose letter',            30.00)
on conflict (code) do nothing;

-- After registering, activate an account / make an admin manually:
-- update public.users set active = true where username = 'juandelacruz';
-- update public.users set active = true, role = 'ADMIN' where username = 'youradmin';
