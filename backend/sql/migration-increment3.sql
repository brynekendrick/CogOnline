-- ===========================================================================
-- CogOnline – Increment 3 migration (additive only, never destructive).
-- Run this in Supabase > SQL Editor if you already created the Increment 1/2
-- schema. It is identical to the "Increment 3" section of sql/schema.sql and
-- is safe to re-run. It also repairs tables left over from the earlier
-- "ServiLine" schema by adding any missing columns.
-- ===========================================================================

alter table public.users add column if not exists photo_path varchar(255);
alter table public.users add column if not exists photo_mime varchar(60);
alter table public.users add column if not exists photo_updated_at timestamptz;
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
create unique index if not exists requests_reference_uq on public.requests (reference_no);
create index if not exists idx_requests_user    on public.requests (user_id);
create index if not exists idx_requests_type    on public.requests (document_type_id);
create index if not exists idx_requests_status  on public.requests (status);
create index if not exists idx_requests_created on public.requests (created_at desc);
create unique index if not exists requests_open_dup_uq
    on public.requests (user_id, document_type_id)
    where status in ('SUBMITTED','UNDER_REVIEW','APPROVED');
alter table public.requests enable row level security;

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

insert into public.document_types (code, name, description, requirements, fee) values
    ('BARANGAY_CLEARANCE',   'Barangay Clearance',            'General purpose clearance issued by the barangay.',        'Valid ID, accomplished request form', 50.00),
    ('CERTIFICATE_OF_RESIDENCY', 'Certificate of Residency',   'Proof that the resident lives in the barangay.',           'Valid ID, proof of address',          30.00),
    ('CERTIFICATE_OF_INDIGENCY', 'Certificate of Indigency',   'For medical, educational, or financial assistance.',       'Valid ID, supporting documents',       0.00),
    ('BUSINESS_CLEARANCE',   'Business Clearance',             'Clearance to operate a business inside the barangay.',     'DTI/SEC registration, valid ID',     100.00),
    ('FIRST_TIME_JOB_SEEKER','First-Time Job Seeker Certificate','RA 11261 certificate for first-time job seekers.',       'Valid ID, barangay clearance',         0.00),
    ('GOOD_MORAL',           'Certificate of Good Moral Character', 'Character reference issued to residents.',            'Valid ID, purpose letter',            30.00)
on conflict (code) do nothing;
